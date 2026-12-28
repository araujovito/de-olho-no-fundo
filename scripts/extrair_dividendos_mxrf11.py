#!/usr/bin/env python3
"""Extrai o recorte revisado da série mensal do MXRF11 a partir das fontes oficiais."""
import argparse
import calendar
import csv
import datetime
import hashlib
import io
import json
import pathlib
import re
import subprocess
import zipfile
from decimal import Decimal

CNPJ = "97.521.225/0001-25"
SHA_CVM = "560adc15b4ac316057b70ec9200816fb4ffcc244004582e5ad9707fafd81c91d"
PERFIS = {
    6: (1277999, 1, "2026-08-05", "jun", "29cd9dde08e25931bd8fcf64b2fb17e3538d8a505e71d475354073e31617f63f"),
    7: (1307338, 2, "2026-09-01", "jul", "0d46e5a680951e430f1747830a1be5aab1701d47dce8d76970d9a6c9402dd454"),
    8: (1339341, 1, "2026-10-02", "ago", "37ab36cdd0a8b990943299056bd4348f93232966db4ac2cf4172710c99704dcd"),
    9: (1367646, 1, "2026-11-03", "set", "35da3201d08eca98cadca1c158af67d9aba8be2f7e868ee7f7db943f925ce3a4"),
}


def conferir(path, esperado):
    if hashlib.sha256(path.read_bytes()).hexdigest() != esperado:
        raise ValueError(f"SHA-256 divergente em {path.name}")


def texto_pdf(path, pagina):
    return subprocess.run(
        ["pdftotext", "-f", str(pagina), "-l", str(pagina), "-layout", str(path), "-"],
        capture_output=True, check=True,
    ).stdout.decode("utf-8")


def numero_br(regex, texto):
    registros = re.findall(regex, texto, flags=re.MULTILINE)
    if len(registros) != 1:
        raise ValueError(f"Campo ambíguo ou ausente no PDF: {regex}")
    return Decimal(registros[0].replace(".", "").replace(",", "."))


def cotas_cvm(path):
    conferir(path, SHA_CVM)
    registros = {}
    with zipfile.ZipFile(path) as z:
        with z.open("inf_mensal_fii_complemento_2026.csv") as arquivo:
            for row in csv.DictReader(io.TextIOWrapper(arquivo, encoding="latin1"), delimiter=";"):
                if row["CNPJ_Fundo_Classe"] != CNPJ:
                    continue
                data = datetime.date.fromisoformat(row["Data_Referencia"])
                if data.year != 2026 or data.day != 1 or data.month not in PERFIS:
                    continue
                versao = int(row["Versao"])
                chave = data.month, versao
                if chave in registros:
                    raise ValueError("Versão CVM repetida na competência")
                registros[chave] = Decimal(row["Cotas_Emitidas"])
    return {mes: max((v, n) for (m, v), n in registros.items() if m == mes) for mes in PERFIS}


def extrair(pasta, zip_cvm):
    cotas = cotas_cvm(zip_cvm)
    meses = []
    for mes, (doc_id, versao, entrega, abreviatura, sha) in PERFIS.items():
        path = pasta / f"{doc_id}.pdf"
        conferir(path, sha)
        ficha, tabela = texto_pdf(path, 2), texto_pdf(path, 4)
        if CNPJ not in ficha or "MXRF11" not in ficha or not re.search(
            rf"^\s*Fluxo Financeiro \(Caixa\)\s+{abreviatura}/26\s", tabela, re.MULTILINE
        ):
            raise ValueError("Identidade ou competência do relatório divergente")
        unidades = numero_br(r"^\s*Quantidade de cotas:\s+([\d.]+)\s*$", ficha)
        versao_cvm, unidades_cvm = cotas[mes]
        if unidades != unidades_cvm:
            raise ValueError("Quantidade de cotas diverge entre o relatório e a CVM")
        evento = re.search(
            r"A distribuição de R\$ ([\d,]+) por cota foi realizada em (\d{2}/\d{2}/\d{4})"
            r" para os detentores de cotas do Fundo em\s+(\d{2}/\d{2}/\d{4})\.",
            tabela,
        )
        if not evento:
            raise ValueError("Declaração de pagamento não localizada")
        unitario, pagamento, corte = evento.groups()
        data_corte = datetime.datetime.strptime(corte, "%d/%m/%Y").date()
        data_pagamento = datetime.datetime.strptime(pagamento, "%d/%m/%Y").date()
        if data_corte != datetime.date(2026, mes, calendar.monthrange(2026, mes)[1]) or data_pagamento <= data_corte:
            raise ValueError("Datas incompatíveis com o mês do relatório")
        meses.append({
            "competencia": f"2026-{mes:02d}",
            "resultadoFinanceiroReais": str(numero_br(r"^\s*Resultado\s{2,}([\d.]+)", tabela)),
            "distribuicaoTabelaReais": str(numero_br(r"^\s*Rendimento distribuído\s{2,}([\d.]+)", tabela)),
            "distribuicaoMediaTabelaPorCota": str(numero_br(r"^\s*Distribuição média por cota\s{2,}([\d,]+)", tabela)),
            "pagamentoReportadoPorCota": unitario.replace(",", "."),
            "dataBaseCotas": data_corte.isoformat(), "dataPagamentoReportado": data_pagamento.isoformat(),
            "cotasEncerramento": str(unidades),
            "fonteRelatorio": {"documentoId": doc_id, "versao": versao, "dataEntrega": entrega, "sha256": sha,
                               "url": f"https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id={doc_id}#page=4",
                               "paginaResultado": 4, "paginaCotas": 2},
            "fonteCotasCvm": {"versao": versao_cvm, "sha256": SHA_CVM,
                             "url": "https://dados.cvm.gov.br/dados/FII/DOC/INF_MENSAL/DADOS/inf_mensal_fii_2026.zip",
                             "arquivo": "inf_mensal_fii_complemento_2026.csv"},
        })
    return meses


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--relatorios", type=pathlib.Path, required=True)
    parser.add_argument("--mensal-cvm", type=pathlib.Path, required=True)
    args = parser.parse_args()
    print(json.dumps(extrair(args.relatorios, args.mensal_cvm), ensure_ascii=False, indent=2))
