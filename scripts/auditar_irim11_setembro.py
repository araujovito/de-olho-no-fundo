#!/usr/bin/env python3
"""Candidatos documentais IRIM11, 30/09/2026. Não aprova vínculos nem estima risco."""
import argparse
import collections
import hashlib
import json
import pathlib
import re
import subprocess
import zipfile
from decimal import Decimal, ROUND_HALF_UP
from auditar_chave_mxrf11 import cnpj, linhas_zip, numero, registro_cri

CNPJ = "41076564000195"
DATA = "2026-09-30"
MES = "2026-09-01"
HASHES = {
    "fii": "7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe",
    "mensal": "560adc15b4ac316057b70ec9200816fb4ffcc244004582e5ad9707fafd81c91d",
    "cri": "46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a",
    "cra": "f298d747f265f87db6dcd5f9aaf5e5063ca20fc266d8729ce06dd61b3fe0a96b",
    "pdf": "25e23a7cb1fba7b2a28c84d0f459783f189578d91f041555bbaebcaf1dbbc885",
}
RELATORIO = 1349876
LINHA = re.compile(r"^\s*(\d{1,3})\s+(\d{2}[A-L]\d{7})\s+(.+?)\s+(\d+[,.]\d{2})%\s+")


def inteiro(v):
    return int(v) if v.isdigit() else 0


def chave(r):
    return cnpj(r["CNPJ_Emissor"]), inteiro(r["Emissao"]), inteiro(r["Serie"])


def registro_cra(path):
    """Chave de CRA torna uma chave CRI/CRA genérica do FII ambígua, ainda que o código seja diferente."""
    with zipfile.ZipFile(path) as z:
        vigentes = {}
        for i, r in linhas_zip(z, "inf_mensal_cra_geral_2026.csv", literal=True):
            if r["Data_Referencia"] != MES:
                continue
            k = cnpj(r["CNPJ_Emissora"]), r["Codigo_Identificacao_Certificado"]
            v = numero(r["Versao"])
            if k not in vigentes or v > vigentes[k][0]:
                vigentes[k] = (v, i, inteiro(r["Numero_Emissao"]))
            elif v == vigentes[k][0]:
                raise ValueError("registro geral CRA duplicado")
        por_chave = collections.defaultdict(list)
        for i, r in linhas_zip(z, "inf_mensal_cra_classe_2026.csv", literal=True):
            if r["Data_Referencia"] != MES:
                continue
            k = cnpj(r["CNPJ_Emissora"]), r["Codigo_Identificacao_Certificado"]
            v = numero(r["Versao"])
            if k not in vigentes or v > vigentes[k][0]:
                raise ValueError("registro classe CRA sem versão geral correspondente")
            if v == vigentes[k][0]:
                _, geral, emissao = vigentes[k]
                por_chave[(k[0], emissao, inteiro(r["Numero_Serie"]))].append({
                    "codigo": r["Codigo_CETIP"].strip(), "registro_geral": geral,
                    "registro_classe": i, "certificado": k[1], "versao": v,
                })
    return por_chave


def relatorio(path):
    texto = subprocess.run(["pdftotext", "-layout", str(path), "-"], check=True, capture_output=True).stdout.decode()
    paginas = texto.split("\f")
    if len(paginas) != 17 or paginas[-1].strip() or not all(t in paginas[1] for t in ("IRIM11", "Setembro, 2026", "R$ 2.916,51")):
        raise ValueError("PDF ou patrimônio fora do perfil")
    out = []
    for p in range(6, 10):
        pagina = paginas[p-1]
        if not all(t in pagina for t in ("IRIM11", "Setembro, 2026", "Cód. Ativo", "% do PL")):
            raise ValueError(f"cabeçalho do relatório p. {p} divergente")
        for i, linha in enumerate(pagina.splitlines(), 1):
            m = LINHA.match(linha)
            if m:
                out.append({"ordem": int(m[1]), "codigo": m[2], "peso_pl_pct": Decimal(m[4].replace(",", ".")),
                            "pagina": p, "linha": i})
    if [r["ordem"] for r in out] != list(range(1, 155)) or len({r["codigo"] for r in out}) != 154:
        raise ValueError("tabela de 154 códigos não reconhecida")
    return out


def classificar(k, multiplicidade, codigos, por_codigo, provas, registros_cra, memorias, valor, pl):
    if not k[1] or not k[2] or k[0] == "00000000000000":
        return "chave_fii_incompleta", None
    if multiplicidade != 1:
        return "colisao_fii", None
    if registros_cra.get(k):
        return "colisao_cri_cra", None
    if not codigos:
        return "sem_chave_registro", None
    if len(codigos) != 1:
        return "colisao_registro_cri", None
    codigo = next(iter(codigos))
    if codigo not in memorias:
        return "sem_codigo_relatorio", None
    if por_codigo.get(codigo) != {k} or len(provas.get((k, codigo), [])) != 1:
        return "divergencia_registro", None
    esperado = (valor / pl * 100).quantize(Decimal("0.01"), rounding=ROUND_HALF_UP)
    if esperado != memorias[codigo]["peso_pl_pct"]:
        return "peso_pl_divergente", None
    return "candidato_documental", codigo


def auditar(fii, mensal, cri, cra, pdf):
    paths = dict(fii=fii, mensal=mensal, cri=cri, cra=cra, pdf=pdf)
    for nome, path in paths.items():
        if hashlib.sha256(path.read_bytes()).hexdigest() != HASHES[nome]:
            raise ValueError(f"hash de {nome} não é o conferido no perfil")
    with zipfile.ZipFile(mensal) as z:
        rows = [r for _, r in linhas_zip(z, "inf_mensal_fii_complemento_2026.csv")
                if cnpj(r["CNPJ_Fundo_Classe"]) == CNPJ and r["Data_Referencia"] == MES]
        if len(rows) != 1 or rows[0]["Versao"] != "1":
            raise ValueError("PL do mês ausente/divergente")
        pl = Decimal(rows[0]["Patrimonio_Liquido"])
    if (pl / 1_000_000).quantize(Decimal("0.01"), rounding=ROUND_HALF_UP) != Decimal("2916.51"):
        raise ValueError("PL do informe não corresponde ao PL arredondado do relatório")
    with zipfile.ZipFile(fii) as z:
        gerais = [r for _, r in linhas_zip(z, "inf_trimestral_fii_geral_2026.csv")
                  if cnpj(r["CNPJ_Fundo_Classe"]) == CNPJ and r["Data_Referencia"] == DATA]
        if len(gerais) != 1 or gerais[0]["Versao"] != "1":
            raise ValueError("versão trimestral divergente")
        posicoes = [(i, chave(r), Decimal(r["Valor"])) for i, r in linhas_zip(z, "inf_trimestral_fii_ativo_2026.csv")
                    if cnpj(r["CNPJ_Fundo_Classe"]) == CNPJ and r["Data_Referencia"] == DATA
                    and r["Versao"] == "1" and r["Tipo"] == "CRI/CRA"]
    total = sum(v for _, _, v in posicoes)
    if len(posicoes) != 154 or total != Decimal("2304560181.43"):
        raise ValueError("carteira CRI/CRA trimestral fora do perfil")
    linhas_pdf = relatorio(pdf)
    mem = {r["codigo"]: r for r in linhas_pdf}
    pc, pk, provas = registro_cri(cri, MES)
    cra_keys = registro_cra(cra)
    multiplicidades = collections.Counter(k for _, k, _ in posicoes)
    out, contagem, valores = [], collections.Counter(), collections.defaultdict(Decimal)
    for i, k, v in posicoes:
        codigos = pk.get(k, set())
        estado, codigo = classificar(k, multiplicidades[k], codigos, pc, provas, cra_keys, mem, v, pl)
        contagem[estado] += 1
        valores[estado] += v
        out.append({"registro_fii": i, "chave": list(k), "valor_fii_reais": str(v), "estado": estado,
                    "codigo_candidato": codigo, "codigos_registro_cri": sorted(codigos),
                    "colisoes_cra": cra_keys.get(k, []),
                    "linhas_relatorio": [mem[x] for x in sorted(codigos) if x in mem],
                    "provas_registro": provas.get((k, codigo), []) if codigo else []})
    return {"ticker": "IRIM11", "data_referencia": DATA, "competencia_registro": MES,
            "id_relatorio": RELATORIO, "hashes": HASHES, "situacao": "CANDIDATOS_PENDENTES_REVISAO",
            "pl_reais": str(pl), "lotes_fii": len(posicoes), "total_fii_reais": str(total),
            "linhas_relatorio": len(linhas_pdf), "contagem": dict(contagem),
            "valores_reais": {k: str(v) for k, v in valores.items()},
            "fracao_candidata_valor_fii": str(valores["candidato_documental"] / total),
            "soma_pesos_pl_relatorio_pct": str(sum(r["peso_pl_pct"] for r in linhas_pdf)),
            "posicoes": out}


def main():
    p = argparse.ArgumentParser(description=__doc__)
    for k in HASHES:
        p.add_argument("--" + k, type=pathlib.Path, required=True)
    a = p.parse_args()
    print(json.dumps(auditar(**vars(a)), default=str, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
