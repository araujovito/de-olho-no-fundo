"""Exporta o recorte 3T25/3T26 de arquivos ITR locais da CVM, sem rede."""
import argparse
import csv
from decimal import Decimal
from hashlib import file_digest
from io import TextIOWrapper
import json
from zipfile import ZipFile

# O código CVM e o CNPJ precisam concordar: nome e ticker mudam.
EMPRESAS = {
    "itausa": ("007617", "61.532.644/0001-15"),
    "aegea": ("023396", "08.827.501/0001-58"),
    "motiva": ("018821", "02.846.056/0001-97"),
    "alpargatas": ("010456", "61.079.117/0001-05"),
    "dexco": ("021091", "97.837.181/0001-47"),
    "nts": ("024708", "04.992.714/0001-84"),
}
CVM_DADOS = "https://dados.cvm.gov.br/dados/CIA_ABERTA/DOC/ITR/DADOS/"
CVM_DOC = "https://www.rad.cvm.gov.br/ENETWeb/frmGerenciaPaginaFRE.aspx?CodigoTipoInstituicao=1&NumeroSequencialDocumento="
ESCALA_PARA_MI = {"MIL": Decimal(1000), "UNIDADE": Decimal(1_000_000)}
PERIODOS = {"publicado25": (2025, 2025, "ÚLTIMO"),
            "comparativo25": (2026, 2025, "PENÚLTIMO"),
            "publicado26": (2026, 2026, "ÚLTIMO")}


def planos():
    for empresa, identidade in EMPRESAS.items():
        escopo = "ind" if empresa == "nts" else "con"
        yield (empresa, identidade, "resultado", "DRE_" + escopo,
               "3.11" if escopo == "ind" else "3.11.01", "07-01")
        if empresa != "itausa":
            yield (empresa, identidade, "caixaOperacional", "DFC_MI_" + escopo, "6.01", "01-01")


def ler(arquivo, membro):
    with arquivo.open(membro) as f, TextIOWrapper(f, encoding="latin-1", newline="") as texto:
        yield from csv.DictReader(texto, delimiter=";")


def chave_empresa(r):
    return r["CD_CVM"].zfill(6), r["CNPJ_CIA"]


def resumo_documentos(arquivo, ano):
    data_base = f"{ano}-09-30"
    por_empresa = {}
    for r in ler(arquivo, f"itr_cia_aberta_{ano}.csv"):
        k = chave_empresa(r)
        if (k in EMPRESAS.values() and r["DT_REFER"] == data_base and r["CATEG_DOC"] == "ITR"
                and data_base <= r["DT_RECEB"] <= f"{ano}-12-31"):
            registrado = por_empresa.setdefault(k, {})
            versao = int(r["VERSAO"])
            if versao in registrado:
                raise ValueError(f"Documento duplicado: {k} {data_base} v{versao}")
            registrado[versao] = r
    # Congela a versão 1; reenvios não substituem o dado original por acidente.
    return {k: v[1] for k, v in por_empresa.items() if 1 in v}


def valor_em_milhoes(r):
    if r["MOEDA"] != "REAL" or r["ESCALA_MOEDA"] not in ESCALA_PARA_MI:
        raise ValueError("Moeda ou escala sem conversão definida")
    valor = Decimal(r["VL_CONTA"]) / ESCALA_PARA_MI[r["ESCALA_MOEDA"]]
    if not valor.is_finite():
        raise ValueError("Valor não finito")
    return float(valor)


def selecionar(arquivo, ano, docs, planos_metricas):
    por_membro = {}
    valores = {}
    for empresa, identidade, metrica, tipo, conta, inicio in planos_metricas:
        doc = docs.get(identidade)
        if doc is None:
            raise ValueError(f"ITR v1 não localizado para {empresa} em {ano}")
        for papel, (referencia, exercicio, ordem) in PERIODOS.items():
            if referencia != ano:
                continue
            membro = f"itr_cia_aberta_{tipo}_{ano}.csv"
            lookup = (identidade, doc["DT_REFER"], doc["VERSAO"], conta, ordem,
                      f"{exercicio}-{inicio}", f"{exercicio}-09-30")
            por_membro.setdefault(membro, {})[lookup] = ((empresa, metrica, papel), doc)
    for membro, seletores in por_membro.items():
        for r in ler(arquivo, membro):
            lookup = (chave_empresa(r), r["DT_REFER"], r["VERSAO"], r["CD_CONTA"],
                      r["ORDEM_EXERC"], r["DT_INI_EXERC"], r["DT_FIM_EXERC"])
            par = seletores.get(lookup)
            if par is None:
                continue
            k, doc = par
            if k in valores:
                raise ValueError(f"Linha contábil duplicada: {k}")
            if not doc["ID_DOC"].isdigit():
                raise ValueError("Identificador CVM inválido")
            valores[k] = {
                "valor": valor_em_milhoes(r),
                "inicio": r["DT_INI_EXERC"],
                "fim": r["DT_FIM_EXERC"],
                "dataBaseDocumento": doc["DT_REFER"],
                "recebidoEm": doc["DT_RECEB"],
                "versao": int(doc["VERSAO"]),
                "documento": int(doc["ID_DOC"]),
                "href": CVM_DOC + doc["ID_DOC"],
                "arquivo": membro,
                "conta": r["CD_CONTA"],
            }
        ausentes = [k for k, _ in seletores.values() if k not in valores]
        if ausentes:
            raise ValueError(f"Linhas contábeis não localizadas: {ausentes}")
    return valores


def extrair(caminhos):
    dados = {}
    arquivos = {}
    plano = tuple(planos())
    for ano, caminho in sorted(caminhos.items()):
        with open(caminho, "rb") as f:
            hash_arquivo = file_digest(f, "sha256").hexdigest()
        arquivos[str(ano)] = {"sha256": hash_arquivo, "href": CVM_DADOS + f"itr_cia_aberta_{ano}.zip"}
        with ZipFile(caminho) as z:
            for (empresa, metrica, papel), ponto in selecionar(z, ano, resumo_documentos(z, ano), plano).items():
                dados.setdefault(empresa, {}).setdefault(metrica, {})[papel] = ponto
    identidades = {k: {"codigoCvm": codigo, "cnpj": cnpj} for k, (codigo, cnpj) in EMPRESAS.items()}
    return {"unidade": "BRL milhões", "versao": 1, "zips": arquivos,
            "identidades": identidades, "empresas": dados}


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--itr-2025", required=True)
    cli.add_argument("--itr-2026", required=True)
    args = cli.parse_args()
    print(json.dumps(extrair({2025: args.itr_2025, 2026: args.itr_2026}),
                     ensure_ascii=False, sort_keys=True, indent=2, allow_nan=False))
