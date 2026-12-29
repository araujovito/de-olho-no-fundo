#!/usr/bin/env python3
"""Auditoria local, não publicação: MCCI11, posição declarada em 30/09/2026.

O relatório de outubro contém a carteira de setembro, com códigos mas sem
emissão/série. A associação proposta exige chave completa e única do FII
corroborada pelos informes CRI/CRA do mesmo mês; valor apenas corrobora.
"""
import argparse
from collections import Counter, defaultdict
from dataclasses import asdict, dataclass
from decimal import Decimal
import hashlib
import json
from pathlib import Path
import re
import subprocess
import zipfile

from auditar_chave_mxrf11 import CODIGO_CRI, cnpj, chave_completa, linhas_zip, numero

CNPJ = "23648935000184"
DATA_FII = "2026-09-30"
DATA_CRI_CRA = "2026-09-01"
FONTES = {
    "fii": ("https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2026.zip",
            "7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe"),
    "cri": ("https://dados.cvm.gov.br/dados/SECURIT/DOC/INF_MENSAL_CRI/DADOS/inf_mensal_cri_2026.zip",
            "46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a"),
    "cra": ("https://dados.cvm.gov.br/dados/SECURIT/DOC/INF_MENSAL_CRA/DADOS/inf_mensal_cra_2026.zip",
            "f298d747f265f87db6dcd5f9aaf5e5063ca20fc266d8729ce06dd61b3fe0a96b"),
    "pdf": ("https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=1360873",
            "d9e63792d5053d5ffbdbc8117a8fc62b8f535f1506b1183cd236f159c2e6f1bf"),
}
# Nome abreviado no relatório x CNPJ literal do emissor no informe trimestral.
# Não é chave de associação por si só: o código CVM também deve corroborar.
ALIASES = {
    "Canal": "41811375000119", "Opea": "02773542000122",
    "Vert": "25005683000109", "Riza": "08769451000108",
    "Habitasec": "09304427000158", "Leverage": "48415978000140",
    "BariSec": "10608405000160",
}
MILHAO = Decimal("1000000")
TOLERANCIA_ARREDONDAMENTO = Decimal("50000")


@dataclass(frozen=True)
class Posicao:
    registro: int
    chave: tuple[str, int, int]
    valor: Decimal


@dataclass(frozen=True)
class LinhaRelatorio:
    pagina: int
    linha: int
    ativo: str
    emissora: str
    codigos: tuple[str, ...]
    valor_milhoes: Decimal


@dataclass(frozen=True)
class Classe:
    tipo: str
    codigo: str
    chave: tuple[str, int, int]
    certificado: str
    versao: int
    registro_geral: int
    registro_classe: int


def posicoes_fii(path):
    with zipfile.ZipFile(path) as z:
        geral = [(i, r) for i, r in linhas_zip(z, "inf_trimestral_fii_geral_2026.csv")
                 if cnpj(r["CNPJ_Fundo_Classe"]) == CNPJ and r["Data_Referencia"] == DATA_FII]
        if len(geral) != 1 or geral[0][1]["Versao"] != "1":
            raise ValueError("versão trimestral divergente; revalidar amostra")
        pos = [Posicao(i, (cnpj(r["CNPJ_Emissor"]), numero(r["Emissao"]), numero(r["Serie"])),
                       Decimal(r["Valor"]))
               for i, r in linhas_zip(z, "inf_trimestral_fii_ativo_2026.csv")
               if cnpj(r["CNPJ_Fundo_Classe"]) == CNPJ and r["Data_Referencia"] == DATA_FII
               and r["Versao"] == "1" and r["Tipo"] == "CRI/CRA"]
    if len(pos) != 28 or any(p.valor < 0 for p in pos):
        raise ValueError("carteira CRI/CRA divergente")
    return geral[0][0], pos


def registro(path, tipo):
    """Seleciona versão vigente de cada certificado, incluindo códigos ausentes."""
    geral = {}
    classes = []
    with zipfile.ZipFile(path) as z:
        for i, r in linhas_zip(z, f"inf_mensal_{tipo}_geral_2026.csv", literal=True):
            if r["Data_Referencia"] != DATA_CRI_CRA:
                continue
            k = cnpj(r["CNPJ_Emissora"]), r["Codigo_Identificacao_Certificado"]
            v = numero(r["Versao"])
            if k not in geral or v > geral[k][0]:
                geral[k] = (v, i, r["Numero_Emissao"])
            elif v == geral[k][0]:
                raise ValueError(f"registro geral duplicado: {tipo}/{i}")
        for i, r in linhas_zip(z, f"inf_mensal_{tipo}_classe_2026.csv", literal=True):
            if r["Data_Referencia"] != DATA_CRI_CRA:
                continue
            k = cnpj(r["CNPJ_Emissora"]), r["Codigo_Identificacao_Certificado"]
            v = numero(r["Versao"])
            if k not in geral or v > geral[k][0]:
                raise ValueError(f"classe sem geral correspondente: {tipo}/{i}")
            if v < geral[k][0]:
                continue
            _, i_geral, e = geral[k]
            s = r["Numero_Serie"]
            chave = (k[0], int(e) if e.isdigit() else 0, int(s) if s.isdigit() else 0)
            classes.append(Classe(tipo.upper(), r["Codigo_CETIP"].strip(), chave, k[1], v, i_geral, i))
    return classes


def relatorio_pdf(path):
    texto = subprocess.run(["pdftotext", "-layout", str(path), "-"], capture_output=True,
                           check=True).stdout.decode("utf-8")
    paginas = texto.split("\f")
    if ("Outubro 2026" not in paginas[0] or "Informações Gerais (setembro/26)" not in paginas[1]
            or "23.648.935/0001-84" not in paginas[1]
            or "no fechamento do mês" not in paginas[7]):
        raise ValueError("capa, competência ou fundo divergentes")
    linhas = []
    for pagina in (9, 10):
        texto = paginas[pagina - 1]
        if not all(x in texto for x in ("Portfólio de Recebíveis (CRIs)", "MCCI11", "Código Cetip", "R$ M")):
            raise ValueError(f"cabeçalho não conferido: p. {pagina}")
        for i, linha in enumerate(texto.splitlines(), 1):
            if not CODIGO_CRI.search(linha):
                continue
            campos = re.split(r"\s{2,}", linha.strip())
            if len(campos) != 13 or campos[11] not in ALIASES:
                raise ValueError(f"linha não reconhecida: p. {pagina}/{i}")
            codigos = tuple(x.strip() for x in campos[10].split("/"))
            if not all(CODIGO_CRI.fullmatch(x) for x in codigos):
                raise ValueError(f"código não reconhecido: p. {pagina}/{i}")
            linhas.append(LinhaRelatorio(pagina, i, campos[0], ALIASES[campos[11]], codigos,
                                        Decimal(campos[2].replace(".", "").replace(",", "."))))
    if len(linhas) != 26 or sum(len(l.codigos) for l in linhas) != 28:
        raise ValueError("quantidade de linhas ou códigos divergente")
    return linhas


def associar(posicoes, linhas, classes):
    por_codigo, por_chave, por_posicao = defaultdict(list), defaultdict(list), defaultdict(list)
    for c in classes:
        por_codigo[c.codigo].append(c)
        por_chave[c.chave].append(c)
    for p in posicoes:
        por_posicao[p.chave].append(p)
    repetidos = Counter(c for l in linhas for c in l.codigos)
    candidatos = defaultdict(list)
    relatorio = []
    for l in linhas:
        provas, registros, motivos = [], [], []
        for codigo in l.codigos:
            c = por_codigo.get(codigo, [])
            if len(c) != 1 or repetidos[codigo] != 1:
                motivos.append("COLISAO_CODIGO" if c else "CODIGO_SEM_REGISTRO")
                continue
            c = c[0]
            provas.append(c)
            if (c.tipo != "CRI" or c.chave[0] != l.emissora or not chave_completa(c.chave)
                    or not c.certificado.strip() or c.versao < 1):
                motivos.append("IDENTIDADE_REGISTRO_DIVERGENTE")
                continue
            if len(por_chave[c.chave]) != 1:
                motivos.append("COLISAO_CRI_CRA")
                continue
            p = por_posicao.get(c.chave, [])
            if len(p) != 1:
                motivos.append("COLISAO_FII" if p else "CHAVE_SEM_POSICAO_FII")
                continue
            registros.append(p[0])
        if not motivos and (len(registros) != len(l.codigos) or len({p.registro for p in registros}) != len(registros)):
            motivos.append("GRUPO_NAO_RECONCILIADO")
        if not motivos and abs(sum(p.valor for p in registros) - l.valor_milhoes * MILHAO) > TOLERANCIA_ARREDONDAMENTO:
            motivos.append("VALOR_RELATORIO_DIVERGENTE")
        estado = "CANDIDATO_REVISAO_HUMANA" if not motivos else "NAO_ASSOCIADO"
        auditoria = {"linha": asdict(l), "estado": estado, "motivos": sorted(set(motivos)),
                     "registros_fii_exatos": [p.registro for p in registros],
                     "provas_por_codigo": [asdict(c) for c in provas]}
        relatorio.append(auditoria)
        if not motivos:
            for p, c in zip(registros, provas, strict=True):
                candidatos[p.registro].append((l, c))
    saida = []
    for p in posicoes:
        cs = candidatos.get(p.registro, [])
        if not chave_completa(p.chave):
            estado = "CHAVE_FII_INCOMPLETA"
        elif len(por_posicao[p.chave]) != 1:
            estado = "COLISAO_FII"
        elif len(por_chave[p.chave]) > 1:
            estado = "COLISAO_CRI_CRA"
        elif not por_chave[p.chave]:
            estado = "SEM_CHAVE_REGISTRO"
        elif not cs:
            estado = "SEM_CORROBORACAO_RELATORIO"
        elif len(cs) != 1:
            estado = "COLISAO_RELATORIO"
        else:
            estado = "CANDIDATO_REVISAO_HUMANA"
        elo = cs[0] if estado == "CANDIDATO_REVISAO_HUMANA" else None
        saida.append({"registro_fii": p.registro, "chave": p.chave, "valor_fii_reais": p.valor,
                      "estado": estado, "codigo_candidato": elo[1].codigo if elo else None,
                      "evidencia": {"linha": asdict(elo[0]), "classe": asdict(elo[1])} if elo else None,
                      "registros_chave": [asdict(c) for c in por_chave[p.chave]]})
    return saida, relatorio


def auditar(fii, cri, cra, pdf):
    for tipo, path in (("fii", fii), ("cri", cri), ("cra", cra), ("pdf", pdf)):
        if hashlib.sha256(path.read_bytes()).hexdigest() != FONTES[tipo][1]:
            raise ValueError(f"fonte {tipo} divergente; revalidar")
    geral, pos = posicoes_fii(fii)
    rel = relatorio_pdf(pdf)
    classes = registro(cri, "cri") + registro(cra, "cra")
    dados, relatorio = associar(pos, rel, classes)
    contagem = Counter(x["estado"] for x in dados)
    valores = defaultdict(Decimal)
    for x in dados:
        valores[x["estado"]] += x["valor_fii_reais"]
    return {"status": "AUDITORIA_CANDIDATOS_NAO_PUBLICADOS", "ticker": "MCCI11",
            "cnpj_classe": CNPJ, "data_referencia_fii": DATA_FII,
            "competencia_cri_cra": DATA_CRI_CRA, "registro_geral_fii": geral,
            "versao_fii": 1,
            "metadados_relatorio": {"documento_id": 1360873, "versao_fnet": 1,
                "referencia_fnet": "2026-10-28", "entrega_fnet": "2026-10-28T18:53:00-03:00",
                "competencia_indicada_no_pdf": "2026-09", "referencia_fnet_coincidente": False,
                "protocolo_url": "https://fnet.bmfbovespa.com.br/fnet/publico/visualizarProtocoloDocumentoCVM?idDocumento=1360873"},
            "fontes": {k: {"url": v[0], "sha256": v[1]} for k, v in FONTES.items()},
            "contagem": dict(contagem), "valores_fii_reais": dict(valores),
            "total_cri_cra_fii_reais": sum(valores.values()), "posicoes": dados, "relatorio": relatorio}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for nome in FONTES:
        parser.add_argument("--" + nome, required=True, type=Path)
    args = parser.parse_args()
    print(json.dumps(auditar(args.fii, args.cri, args.cra, args.pdf), ensure_ascii=False, indent=2, default=str))
