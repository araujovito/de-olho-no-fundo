#!/usr/bin/env python3
"""Experimento fechado para MXRF11/set-2026. Não altera o catálogo nem o banco."""
import argparse
import collections
import csv
import dataclasses
from decimal import Decimal
import hashlib
import io
import json
import pathlib
import re
import subprocess
import zipfile

FII_CNPJ = "97521225000125"
DATA_FII = "2026-09-30"
COMPETENCIA_CRI = "2026-09-01"  # mês de referência, não posição em 01/09
HASHES = {
    "fii": "7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe",
    "cri": "46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a",
    "pdf": "35da3201d08eca98cadca1c158af67d9aba8be2f7e868ee7f7db943f925ce3a4",
}
# Alias exato do relatório, conferido pela associação código/CNPJ no informe da securitizadora.
# Nunca prova um vínculo sozinho; serve para validar a identidade e detectar colisões no relatório.
ALIASES = {
    "Bari Sec.": "10608405000160", "Canal Sec.": "41811375000119",
    "Casa da Pedra Sec.": "31468139000198", "Ecoagro": "10753164000143",
    "Habitasec Sec.": "09304427000158", "Opea Sec.": "02773542000122",
    "Riza Sec": "08769451000108", "Vert Cia Sec.": "25005683000109",
}
CODIGO_CRI = re.compile(r"\d{2}[A-L]\d{7}")
LINHA = re.compile(
    r"^(\d{2}[A-L]\d{7})\s+(.*?)\s{2,}(.*?)\s+(\d+)/(\d*)\s+"
    r"(\d[\d.]*)\s+([\d.,]+)\s+"
)


@dataclasses.dataclass(frozen=True)
class Posicao:
    registro: int
    chave: tuple[str, int, int]
    valor: Decimal


@dataclasses.dataclass(frozen=True)
class Declaracao:
    pagina: int
    linha: int
    codigo: str
    chave: tuple[str, int, int]
    valor_milhoes: Decimal


def cnpj(s):
    if not re.fullmatch(r"(?:\d{13,14}|\d{2}\.\d{3}\.\d{3}/\d{4}-\d{2})", s):
        raise ValueError("CNPJ fora do formato")
    return re.sub(r"\D", "", s).zfill(14)


def numero(s):
    if not re.fullmatch(r"\d+", s):
        raise ValueError("número de emissão/série inválido")
    return int(s)


def chave_completa(chave):
    return chave[1] > 0 and chave[2] > 0


def linhas_zip(z, nome, literal=False):
    # Estes ZIPs CRI usam aspas literais em campos; o parser com aspas engole linhas válidas.
    # Na leitura literal, verificamos largura de TODOS os registros e falhamos diante de alteração.
    with z.open(nome) as bruto:
        reader = csv.reader(io.TextIOWrapper(bruto, encoding="latin1"), delimiter=";",
                            quoting=csv.QUOTE_NONE if literal else csv.QUOTE_MINIMAL)
        header = next(reader)
        if len(header) != len(set(header)):
            raise ValueError(f"cabeçalho duplicado: {nome}")
        for registro, linha in enumerate(reader, 2):
            if len(linha) != len(header):
                raise ValueError(f"largura inesperada: {nome} registro {registro}")
            yield registro, dict(zip(header, linha))


def posicoes_fii(path):
    with zipfile.ZipFile(path) as z:
        geral = [r for _, r in linhas_zip(z, "inf_trimestral_fii_geral_2026.csv")
                 if cnpj(r["CNPJ_Fundo_Classe"]) == FII_CNPJ and r["Data_Referencia"] == DATA_FII]
        if len(geral) != 1 or geral[0]["Versao"] != "1":
            raise ValueError("versão trimestral não conferida")
        pos = [Posicao(i, (cnpj(r["CNPJ_Emissor"]), numero(r["Emissao"]), numero(r["Serie"])),
                       Decimal(r["Valor"]))
               for i, r in linhas_zip(z, "inf_trimestral_fii_ativo_2026.csv")
               if cnpj(r["CNPJ_Fundo_Classe"]) == FII_CNPJ and r["Data_Referencia"] == DATA_FII
               and r["Versao"] == "1" and r["Tipo"] == "CRI/CRA"]
    if len(pos) != 98 or sum(p.valor for p in pos) != Decimal("3892924050.08"):
        raise ValueError("total de posições CRI/CRA fora da amostra conferida")
    return pos


def registro_cri(path):
    with zipfile.ZipFile(path) as z:
        # Vínculo entre geral e classe, incluindo competência e versão, nunca só por emissão.
        vigentes = {}
        for i, r in linhas_zip(z, "inf_mensal_cri_geral_2026.csv", literal=True):
            if r["Data_Referencia"] != COMPETENCIA_CRI:
                continue
            k = cnpj(r["CNPJ_Emissora"]), r["Codigo_Identificacao_Certificado"]
            v = numero(r["Versao"])
            if k not in vigentes or v > vigentes[k][0]:
                vigentes[k] = (v, i, r["Numero_Emissao"])
            elif v == vigentes[k][0]:
                raise ValueError("registro geral CRI duplicado")
        por_codigo, por_chave = collections.defaultdict(set), collections.defaultdict(set)
        provas = collections.defaultdict(list)
        for i, r in linhas_zip(z, "inf_mensal_cri_classe_2026.csv", literal=True):
            if r["Data_Referencia"] != COMPETENCIA_CRI:
                continue
            k = cnpj(r["CNPJ_Emissora"]), r["Codigo_Identificacao_Certificado"]
            v = numero(r["Versao"])
            if k not in vigentes or v > vigentes[k][0]:
                raise ValueError("registro classe sem versão geral correspondente")
            if v < vigentes[k][0]:
                continue
            _, i_geral, emissao = vigentes[k]
            codigo = r["Codigo_CETIP"].strip()
            # Chave incompleta no registro oficial também é evidência de incerteza sobre
            # um código, não desaparece da indexação por código.
            e = int(emissao) if emissao.isdigit() else 0
            serie = r["Numero_Serie"]
            s = int(serie) if serie.isdigit() else 0
            chave = k[0], e, s
            por_codigo[codigo].add(chave)
            por_chave[chave].add(codigo)
            provas[(chave, codigo)].append({"registro_geral": i_geral, "registro_classe": i,
                                            "versao": v, "certificado": k[1]})
    return por_codigo, por_chave, provas


def relatorio_pdf(path):
    bruto = subprocess.run(["pdftotext", "-f", "11", "-l", "12", "-layout", str(path), "-"],
                           capture_output=True, check=True).stdout.decode("utf-8")
    paginas = bruto.split("\f")
    if len(paginas) != 3 or paginas[-1].strip():
        raise ValueError("numeração de páginas incompatível com o perfil revisado")
    linhas = []
    for pagina, texto in enumerate(paginas[:-1], 11):
        if not all(t in texto for t in ["MXRF11", "Setembro de 2026", "Securitizadora", "Emissão/"]):
            raise ValueError("cabeçalho da carteira MXRF não conferido")
        for i, linha in enumerate(texto.splitlines(), 1):
            if not CODIGO_CRI.match(linha.strip()):
                continue
            m = LINHA.match(linha.strip())
            if not m:
                raise ValueError(f"linha do relatório não lida: p. {pagina}/{i}")
            codigo, alias, _, emissao, serie, _, valor = m.groups()
            if alias not in ALIASES:
                raise ValueError("alias de securitizadora sem validação")
            linhas.append(Declaracao(pagina, i, codigo,
                          (ALIASES[alias], numero(emissao), numero(serie) if serie else 0),
                          Decimal(valor.replace(".", "").replace(",", "."))))
    if len(linhas) != 91 or len({x.codigo for x in linhas}) != 91:
        raise ValueError("quantidade/códigos da tabela divergem da amostra")
    if sum(x.valor_milhoes for x in linhas) != Decimal("3892.95"):
        raise ValueError("soma do volume das linhas diverge da conferência")
    return linhas


def associar(posicoes, linhas, por_codigo, por_chave, provas):
    grupos_fii, grupos_rel = collections.defaultdict(list), collections.defaultdict(list)
    repeticoes_codigo = collections.Counter(x.codigo for x in linhas)
    for p in posicoes:
        grupos_fii[p.chave].append(p)
    for l in linhas:
        grupos_rel[l.chave].append(l)
    resultado = []
    for p in posicoes:
        k = p.chave
        rel = grupos_rel[k]
        codigos = por_chave.get(k, set())
        elo = None
        if not chave_completa(k):
            status = "chave_fii_incompleta"
        elif len(grupos_fii[k]) != 1:
            status = "colisao_fii"
        elif len(rel) > 1:
            status = "colisao_relatorio"
        elif not rel:
            status = "sem_linha_relatorio"
        elif not codigos:
            status = "sem_chave_registro"
        elif len(codigos) > 1:
            status = "colisao_registro"
        elif (codigos != {rel[0].codigo} or por_codigo.get(rel[0].codigo, set()) != {k}
              or not CODIGO_CRI.fullmatch(rel[0].codigo) or repeticoes_codigo[rel[0].codigo] != 1
              or not provas.get((k, rel[0].codigo))):
            status = "divergencia_registro"
        else:
            status = "associacao_inequivoca"
            elo = rel[0].codigo
        resultado.append({
            "registro_fii": p.registro, "chave": list(k), "valor_fii_reais": str(p.valor),
            "estado": status, "codigo_associado": elo,
            "linhas_relatorio": [dataclasses.asdict(l) for l in rel],
            "codigos_registro": sorted(codigos),
            "chaves_registro_por_codigo_relatorio": {
                l.codigo: sorted(por_codigo.get(l.codigo, set())) for l in rel
            },
            "provas_registro": provas.get((k, elo), []) if elo else [],
        })
    return resultado


def auditar(fii, cri, pdf):
    for k, p in (("fii", fii), ("cri", cri), ("pdf", pdf)):
        if hashlib.sha256(p.read_bytes()).hexdigest() != HASHES[k]:
            raise ValueError(f"fonte {k} diferente da amostra revisada, revalidar antes de associar")
    pos, rel = posicoes_fii(fii), relatorio_pdf(pdf)
    por_codigo, por_chave, provas = registro_cri(cri)
    dados = associar(pos, rel, por_codigo, por_chave, provas)
    contagem = collections.Counter(x["estado"] for x in dados)
    valores = collections.Counter()
    for x in dados:
        valores[x["estado"]] += Decimal(x["valor_fii_reais"])
    associado = valores["associacao_inequivoca"]
    total = sum(valores.values())
    ligados = {x["codigo_associado"] for x in dados if x["codigo_associado"] is not None}
    grupos_rel = collections.defaultdict(list)
    for l in rel:
        grupos_rel[l.chave].append(l.codigo)
    return {"cnpj_classe": FII_CNPJ, "data_referencia_fii": DATA_FII,
            "competencia_registro": COMPETENCIA_CRI, "id_relatorio": 1367646,
            "sha256": HASHES, "lotes": len(pos), "linhas_relatorio": len(rel),
            "contagem": dict(contagem), "valores_reais": dict(valores),
            "fracao_valor_fii_ligado": associado / total if total else None,
            "linhas_relatorio_sem_serie": [dataclasses.asdict(l) for l in rel if not chave_completa(l.chave)],
            "colisoes_relatorio": [{"chave": list(k), "codigos": v} for k, v in grupos_rel.items()
                                   if chave_completa(k) and len(v) > 1],
            "codigos_relatorio_sem_ligacao": sorted(l.codigo for l in rel if l.codigo not in ligados),
            "posicoes": dados}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fii", type=pathlib.Path, required=True)
    parser.add_argument("--cri", type=pathlib.Path, required=True)
    parser.add_argument("--pdf", type=pathlib.Path, required=True)
    args = parser.parse_args()
    print(json.dumps(auditar(args.fii, args.cri, args.pdf), default=str, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
