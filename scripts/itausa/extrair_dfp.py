"""Extrai o piloto anual da Aegea de dois ZIPs DFP locais da CVM."""
import argparse
import json
from hashlib import file_digest
from zipfile import ZipFile

from .extrair_itr import CVM_DOC, EMPRESAS, chave_empresa, ler, valor_em_milhoes

CATALOGO = "https://dados.cvm.gov.br/dataset/cia_aberta-doc-dfp"
CVM_DFP = "https://dados.cvm.gov.br/dados/CIA_ABERTA/DOC/DFP/DADOS/"
IDENTIDADE = EMPRESAS["aegea"]
# A v2 de 2025 corrige a carga da DRE da v1. Não escolher max(VERSAO).
DOCUMENTOS = {2024: (3, 151964), 2025: (2, 156163)}
COLUNAS = {2024: {"entregaAnterior24": (2024, "ÚLTIMO")},
           2025: {"comparativo24": (2024, "PENÚLTIMO"), "fechamento25": (2025, "ÚLTIMO")}}
CONTAS = {"3.11": "lucroConsolidado", "3.11.01": "atribuidoControladores",
          "3.11.02": "atribuidoNaoControladores"}


def extrair_ano(arquivo, ano):
    versao, doc_id = DOCUMENTOS[ano]
    data_base = f"{ano}-12-31"
    docs = [r for r in ler(arquivo, f"dfp_cia_aberta_{ano}.csv")
            if chave_empresa(r) == IDENTIDADE and r["DT_REFER"] == data_base
            and r["CATEG_DOC"] == "DFP" and r["VERSAO"] == str(versao)]
    if len(docs) != 1 or docs[0]["ID_DOC"] != str(doc_id):
        raise ValueError(f"Esperado um DFP {ano} v{versao} com ID {doc_id}")
    doc = docs[0]
    nome = f"dfp_cia_aberta_DRE_con_{ano}.csv"
    seletores = {(f"{a}-01-01", f"{a}-12-31", ordem): chave
                 for chave, (a, ordem) in COLUNAS[ano].items()}
    resultado = {k: {} for k in COLUNAS[ano]}
    for r in ler(arquivo, nome):
        papel = seletores.get((r["DT_INI_EXERC"], r["DT_FIM_EXERC"], r["ORDEM_EXERC"]))
        metrica = CONTAS.get(r["CD_CONTA"])
        if (papel is None or metrica is None or chave_empresa(r) != IDENTIDADE
                or r["DT_REFER"] != data_base or r["VERSAO"] != str(versao)
                or r["GRUPO_DFP"] != "DF Consolidado - Demonstração do Resultado"):
            continue
        if metrica in resultado[papel]:
            raise ValueError(f"Linha duplicada: {papel}/{metrica}")
        resultado[papel][metrica] = {
            "valor": valor_em_milhoes(r), "conta": r["CD_CONTA"],
            "inicio": r["DT_INI_EXERC"], "fim": r["DT_FIM_EXERC"],
            "ordemExercicio": r["ORDEM_EXERC"], "dataBaseDocumento": data_base,
            "documento": doc_id, "versao": versao, "recebidoEm": doc["DT_RECEB"],
            "arquivo": nome, "href": CVM_DOC + str(doc_id), "escopo": "consolidado",
        }
    for chave, linhas in resultado.items():
        if set(linhas) != set(CONTAS.values()):
            raise ValueError(f"Linhas contábeis ausentes: {chave}")
        total = linhas["lucroConsolidado"]["valor"]
        parcelas = (linhas["atribuidoControladores"]["valor"] +
                    linhas["atribuidoNaoControladores"]["valor"])
        if abs(total - parcelas) > 0.001:
            raise ValueError(f"Total não concilia com as parcelas: {chave}")
    return resultado


def extrair(caminhos):
    if set(caminhos) != set(DOCUMENTOS):
        raise ValueError("Informe os ZIPs de 2024 e 2025")
    dados, zips = {}, {}
    for ano, caminho in sorted(caminhos.items()):
        with open(caminho, "rb") as f:
            zips[str(ano)] = {"sha256": file_digest(f, "sha256").hexdigest(),
                              "href": CVM_DFP + f"dfp_cia_aberta_{ano}.zip"}
        with ZipFile(caminho) as z:
            dados.update(extrair_ano(z, ano))
    return {"versao": 1, "unidade": "BRL milhões", "catalogo": CATALOGO, "licenca": "ODbL",
            "identidade": {"codigoCvm": IDENTIDADE[0], "cnpj": IDENTIDADE[1]},
            "zips": zips, "series": dados}


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--dfp-2024", required=True)
    cli.add_argument("--dfp-2025", required=True)
    a = cli.parse_args()
    print(json.dumps(extrair({2024: a.dfp_2024, 2025: a.dfp_2025}),
                     ensure_ascii=False, sort_keys=True, indent=2, allow_nan=False))
