#!/usr/bin/env python3
"""Triagem reproduzível de FIIs com crédito imobiliário direto (não é recomendação).

Lê ZIP oficial da CVM fornecido localmente. Não baixa nada, não infere ticker
pelo ISIN e não transforma campos ausentes em posições de valor zero.
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import io
import json
import re
import unicodedata
import zipfile
from collections import Counter
from decimal import Decimal, InvalidOperation
from pathlib import Path

CAMPOS = {
    "geral": ("Tipo_Fundo_Classe", "Nome_Fundo_Classe", "Codigo_ISIN", "Publico_Alvo", "Mercado_Negociacao_Bolsa", "Data_Entrega"),
    "complemento": ("Patrimonio_Liquido", "Valor_Ativo", "Total_Numero_Cotistas", "Data_Informacao_Numero_Cotistas"),
    "ativo_passivo": ("CRI", "CRI_CRA"),
}
CHAVE = ("CNPJ_Fundo_Classe", "Data_Referencia", "Versao")
LIMITE_ZIP = 16 * 1024 * 1024
LIMITE_EXPANDIDO = 96 * 1024 * 1024
LIMIAR = Decimal("0.5")


def normalizar(s: str) -> str:
    return " ".join(unicodedata.normalize("NFKD", s).encode("ascii", "ignore").decode().upper().split())


def ler_tabela(z: zipfile.ZipFile, parte: str, ano: str, mes: str) -> dict[tuple[str, int], dict[str, str]]:
    nome = f"inf_mensal_fii_{parte}_{ano}.csv"
    try:
        raw = z.read(nome)
    except KeyError as exc:
        raise ValueError(f"Arquivo ausente: {nome}") from exc
    try:
        txt = raw.decode("utf-8-sig")
    except UnicodeDecodeError:
        txt = raw.decode("cp1252")
    reader = csv.DictReader(io.StringIO(txt), delimiter=";")
    obrigatorios = set(CHAVE + CAMPOS[parte])
    if not reader.fieldnames or not obrigatorios.issubset(reader.fieldnames) or len(set(reader.fieldnames)) != len(reader.fieldnames):
        raise ValueError(f"Cabeçalho incompatível: {nome}")
    encontrados = {}
    for row in reader:
        if None in row or any(v is None for v in row.values()):
            raise ValueError(f"Linha incompatível em {nome}:{reader.line_num}")
        if row["Data_Referencia"] != f"{mes}-01":
            continue
        cnpj = re.sub(r"[./-]", "", row["CNPJ_Fundo_Classe"]).strip()
        if not re.fullmatch(r"\d{14}", cnpj) or not row["Versao"].isdigit() or int(row["Versao"]) < 1:
            raise ValueError(f"Chave inválida em {nome}:{reader.line_num}")
        key = (cnpj, int(row["Versao"]))
        if key in encontrados:
            raise ValueError(f"Chave duplicada em {nome}: {key}")
        encontrados[key] = {**row, "linha_csv": str(reader.line_num)}
    return encontrados


def numero(s: str) -> Decimal | None:
    if not s.strip():
        return None
    x = Decimal(s)
    if not x.is_finite():
        raise InvalidOperation("Valor não finito")
    return x


def gerar(zip_bytes: bytes, mes: str) -> dict:
    if not re.fullmatch(r"\d{4}-(0[1-9]|1[0-2])", mes):
        raise ValueError("Competência deve ser AAAA-MM")
    ano = mes[:4]
    if len(zip_bytes) > LIMITE_ZIP:
        raise ValueError("ZIP acima do limite")
    with zipfile.ZipFile(io.BytesIO(zip_bytes)) as z:
        infos = z.infolist()
        if sum(i.file_size for i in infos) > LIMITE_EXPANDIDO:
            raise ValueError("ZIP expandido acima do limite")
        if len({i.filename for i in infos}) != len(infos):
            raise ValueError("Entrada duplicada no ZIP")
        t = {parte: ler_tabela(z, parte, ano, mes) for parte in CAMPOS}
    chaves = set().union(*(set(tab) for tab in t.values()))
    if not chaves:
        raise ValueError("Nenhum informe encontrado na competência")
    vigentes: dict[str, int] = {}
    for cnpj, versao in chaves:
        vigentes[cnpj] = max(versao, vigentes.get(cnpj, 0))
    motivos = Counter()
    pendencias = []
    candidatos = []
    for cnpj, versao in sorted(vigentes.items()):
        chave = (cnpj, versao)
        if any(chave not in tab for tab in t.values()):
            motivos["versao_incompleta"] += 1
            pendencias.append({"cnpj": cnpj, "versao": versao, "motivo": "versao_incompleta"})
            continue
        g, c, a = (t[p][chave] for p in ("geral", "complemento", "ativo_passivo"))
        if g["Mercado_Negociacao_Bolsa"].strip().upper() != "S":
            motivos["bolsa_nao_informada"] += 1
            continue
        if normalizar(g["Publico_Alvo"]) not in {"INVESTIDORES EM GERAL", "INVESTIDOR EM GERAL"}:
            motivos["fora_publico_geral"] += 1
            continue
        try:
            pl, ativo = numero(c["Patrimonio_Liquido"]), numero(c["Valor_Ativo"])
            cotistas = numero(c["Total_Numero_Cotistas"])
            cri_antigo, cri_novo = numero(a["CRI"]), numero(a["CRI_CRA"])
            if pl is None or ativo is None or pl <= 0 or ativo <= 0 or any(x is not None and x < 0 for x in (cri_antigo, cri_novo)):
                raise InvalidOperation("Denominadores/CRI inválidos")
            if cotistas is not None and (cotistas < 0 or cotistas != cotistas.to_integral_value()):
                raise InvalidOperation("Cotistas inválidos")
        except (InvalidOperation, ValueError):
            motivos["valores_invalidos"] += 1
            pendencias.append({"cnpj": cnpj, "versao": versao, "motivo": "valores_invalidos"})
            continue
        if cri_antigo is None and cri_novo is None:
            motivos["cri_nao_informado"] += 1
            continue
        # Campos de gerações diferentes do formulário: ambos positivos são uma
        # sobreposição possível, não autorização para somar duas vezes.
        if cri_antigo and cri_novo:
            motivos["campos_cri_conflitantes"] += 1
            pendencias.append({"cnpj": cnpj, "versao": versao, "motivo": "campos_cri_conflitantes"})
            continue
        cri = (cri_antigo or Decimal(0)) + (cri_novo or Decimal(0))
        if cri / ativo < LIMIAR:
            motivos["cri_abaixo_metade_ativo"] += 1
            continue
        candidatos.append({
            "cnpj": cnpj, "versao": versao, "competencia": mes, "nome": g["Nome_Fundo_Classe"],
            "isin_informado": g["Codigo_ISIN"] or None, "ticker": None,
            "publico_alvo": g["Publico_Alvo"], "data_entrega": g["Data_Entrega"],
            "patrimonio_liquido": str(pl), "valor_ativo": str(ativo), "cri_direto_informado": str(cri),
            "cri_percentual_ativo": str((cri / ativo * 100).quantize(Decimal("0.01"))),
            "cri_percentual_pl": str((cri / pl * 100).quantize(Decimal("0.01"))),
            "cotistas": int(cotistas) if cotistas is not None else None,
            "data_cotistas": c["Data_Informacao_Numero_Cotistas"] or None,
            "linhas_csv": {parte: t[parte][chave]["linha_csv"] for parte in CAMPOS},
        })
    candidatos.sort(key=lambda x: (-Decimal(x["patrimonio_liquido"]), x["cnpj"]))
    for ordem, candidato in enumerate(candidatos, 1):
        candidato["ordem_triagem"] = ordem
    return {
        "competencia": mes,
        "fonte": f"https://dados.cvm.gov.br/dados/FII/DOC/INF_MENSAL/DADOS/inf_mensal_fii_{ano}.zip",
        "sha256_zip": hashlib.sha256(zip_bytes).hexdigest(),
        "criterio": "Bolsa informada, público geral, CRI/CRA direto >= 50% do ativo; ordem por PL",
        "observacao": "Triagem documental; não confirma ticker negociado, classificação oficial, risco, cobertura ou investidores únicos.",
        "classes_com_observacao": len(vigentes), "candidatos": len(candidatos),
        "pendencias": pendencias, "exclusoes": dict(sorted(motivos.items())), "fundos": candidatos,
    }


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("zip", type=Path, help="ZIP mensal anual oficial da CVM, disponível localmente")
    parser.add_argument("--mes", required=True, help="Competência AAAA-MM")
    parser.add_argument("--limite", type=int, default=0, help="Limita fundos exibidos; zero mostra todos")
    args = parser.parse_args()
    if args.limite < 0:
        parser.error("limite não pode ser negativo")
    if args.zip.stat().st_size > LIMITE_ZIP:
        parser.error("ZIP acima do limite")
    resultado = gerar(args.zip.read_bytes(), args.mes)
    if args.limite:
        resultado["fundos"] = resultado["fundos"][:args.limite]
    print(json.dumps(resultado, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
