#!/usr/bin/env python3
"""Confere as linhas do recorte de setembro/2026 sem gravar o acervo no Git.

Uso: python3 scripts/conferir-cadeia-rura11.py cda_fi_202609.zip inf_mensal_cra_2026.zip
O termo do título e o emissor no espelho do Fundos.NET exigem leitura separada.
"""

import argparse
import csv
import hashlib
import io
from decimal import Decimal
from zipfile import ZipFile


def linha_unica(rows, predicado, contexto):
    linhas = [(i, r) for i, r in rows if predicado(r)]
    if len(linhas) != 1:
        raise ValueError(f"{contexto}: esperava 1 linha, encontrei {len(linhas)}")
    return linhas[0]


def exigir(campos, esperado, contexto):
    divergencias = {chave: campos.get(chave) for chave, valor in esperado.items()
                   if campos.get(chave) != valor}
    if divergencias:
        raise ValueError(f"{contexto}: fonte mudou ou não é o recorte testado: {divergencias}")


def ler(zip_caminho, nome):
    with ZipFile(zip_caminho) as z, io.TextIOWrapper(z.open(nome), encoding="latin1") as f:
        return list(enumerate(csv.DictReader(f, delimiter=";"), start=2))


def conferir_emissoes_agrosepac(caminho, series):
    emissora = "41.811.375/0001-19"
    agosto = "2026-08-01"
    versao = "1"
    geral = ler(caminho, "inf_mensal_cra_geral_2026.csv")
    fluxos = ler(caminho, "inf_mensal_cra_fluxo_caixa_2026.csv")
    for codigo, isin, numero in (("CRA02300F4I", "BRCASCCRI0R2", "53"),
                                 ("CRA02300VY2", "BRCASCCRA0U4", "74")):
        def mesma_chave(r):
            return (r["CNPJ_Emissora"], r["Codigo_Identificacao_Certificado"],
                    r["Data_Referencia"], r["Versao"]) == (emissora, isin, agosto, versao)

        i_classe, classe = linha_unica(series, mesma_chave, f"{codigo} classe")
        i_geral, cadastro = linha_unica(geral, mesma_chave, f"{codigo} emissão")
        exigir(classe, {"Codigo_CETIP": codigo, "Codigo_ISIN": isin, "Numero_Serie": "1"}, codigo)
        exigir(cadastro, {"Numero_Emissao": numero}, codigo)
        if codigo == "CRA02300F4I":
            exigir(classe, {"Quantidade_Certificados": "52932", "Valor_Certificados": "0.00",
                            "Rendimentos": "0.00", "Amortizacoes": "0.00"}, codigo)
            _, fluxo = linha_unica(fluxos, mesma_chave, f"{codigo} fluxo")
            exigir(fluxo, {"Pagamentos_Classe_Senior": "0.00"}, codigo)
        print(f"Agrosepac agosto/2026 v1: {codigo}, emissão {numero}, "
              f"classe linha {i_classe}, geral linha {i_geral}; sem inferir liquidação.")


def conferir_santa_colomba(posicoes, series, mes):
    """Evidência de compatibilidade, não de titularidade ou de pagamento."""
    def linha_cda(doc):
        return linha_unica(posicoes, lambda r: r["ID_DOC"] == doc and r["DT_COMPTC"] == mes
                          and r["TP_ATIVO"] == "CRA" and r["DT_VENC"] == "2032-03-31",
                          "Linha de março de 2032 no CDA " + doc)

    i_rura, rura = linha_cda("1348746")
    i_itauba, itauba = linha_cda("1348748")
    for r, cnpj, qtd, valor in ((rura, "42.479.593/0001-60", "15000.000000", "14762671.17"),
                                (itauba, "68.164.780/0001-49", "120000.000000", "119999997.82")):
        # O emissor está no espelho do Fundos.NET; o CSV não nomeia o CRA.
        exigir(r, {"CNPJ_FUNDO_CLASSE": cnpj, "QT_POS_FINAL": qtd, "VL_MERC_POS_FINAL": valor,
                   "CD_ATIVO": "", "DS_ATIVO": ""}, "Santa Colomba CDA " + cnpj)

    candidatas = [(i, r) for i, r in series if r["CNPJ_Emissora"] == "02.773.542/0001-22"
                  and r["Data_Referencia"] == "2026-09-01" and r["Data_Vencimento"] == "2032-03-31"]
    if len(candidatas) != 2:
        raise ValueError("Santa Colomba: mudou a lista de séries da Opea com mesmo vencimento")
    for codigo, isin, num, quantidade in (("CRA025001JL", "BRRBRACRA6U6", "1", "120000"),
                                         ("CRA025001JM", "BRRBRACRA6V4", "2", "40000")):
        _, serie = linha_unica(candidatas, lambda r: r["Codigo_CETIP"] == codigo, codigo)
        exigir(serie, {"Versao": "2", "Codigo_ISIN": isin, "Numero_Serie": num,
                       "Quantidade_Certificados": quantidade}, codigo)
    # O campo Codigo_Identificacao_Certificado é comum à emissão; não identifica a série.
    # Mesmo uma única série que comporte a quantidade não prova o código da carteira.
    comportam = [r["Codigo_CETIP"] for _, r in candidatas
                 if Decimal(r["Quantidade_Certificados"]) >= Decimal(itauba["QT_POS_FINAL"])]
    if comportam != ["CRA025001JL"]:
        raise ValueError("Santa Colomba: a quantidade deixou de apontar uma única candidata")
    print(f"Santa Colomba: CDAs sem código ({i_rura}/{i_itauba}); "
          "somente JL comporta a quantidade do Itaúba entre as duas séries conferidas, sem confirmar o elo.")


def sha256(caminho):
    with open(caminho, "rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("cda_setembro")
    parser.add_argument("cra_2026")
    args = parser.parse_args()
    mes = "2026-09-30"
    posicoes = ler(args.cda_setembro, "cda_fie_202609.csv")
    linhas_raiz = [(i, r) for i, r in posicoes
                   if r["ID_DOC"] == "1348746" and r["DT_COMPTC"] == mes
                   and r["TP_APLIC"] == "Cotas de Fundos"]
    index_agr, agr = linha_unica(linhas_raiz, lambda r: r["CPF_CNPJ_EMISSOR"] == "64289974000110",
                                 "Cota Agrosepac")
    exigir(agr, {"CNPJ_FUNDO_CLASSE": "42.479.593/0001-60", "VL_MERC_POS_FINAL": "38899066.51"},
           "Cota Agrosepac")
    index_rec, recebivel = linha_unica(posicoes, lambda r: r["ID_DOC"] == "1371584"
                                       and r["DT_COMPTC"] == mes
                                       and r["DS_ATIVO"] == "CRA02300F4I 21092026",
                                       "Valor a receber Agrosepac")
    exigir(recebivel, {"CNPJ_FUNDO_CLASSE": "64.289.974/0001-10", "TP_APLIC": "Valores a receber",
                       "CPF_CNPJ_EMISSOR": "41811375000119", "VL_MERC_POS_FINAL": "2395745.16"},
           "Valor a receber Agrosepac")
    index_itb, itb = linha_unica(linhas_raiz, lambda r: r["CPF_CNPJ_EMISSOR"] == "68164780000149",
                                 "Cota Itaúba")
    exigir(itb, {"CNPJ_FUNDO_CLASSE": "42.479.593/0001-60", "VL_MERC_POS_FINAL": "254008918.75",
                  "CD_ATIVO": "", "DS_ATIVO": "", "DT_VENC": ""}, "Cota Itaúba")
    cotas_itauba = Decimal(itb["QT_POS_FINAL"]).quantize(Decimal("0.01"))
    if cotas_itauba != Decimal("250000.00"):
        raise ValueError("Cota Itaúba: quantidade diverge do espelho do Fundos.NET")
    index_cra, suspeita = linha_unica(posicoes, lambda r: r["ID_DOC"] == "1348748"
                                      and r["DT_COMPTC"] == mes and r["TP_ATIVO"] == "CRA"
                                      and r["DT_VENC"] == "2028-07-24", "CRA candidato no Itaúba")
    exigir(suspeita, {"CNPJ_FUNDO_CLASSE": "68.164.780/0001-49", "VL_MERC_POS_FINAL": "41896023.52",
                      "CD_ATIVO": "", "DS_ATIVO": ""}, "CRA candidato no Itaúba")

    series = ler(args.cra_2026, "inf_mensal_cra_classe_2026.csv")
    index_informe, serie = linha_unica(series, lambda r: r["Data_Referencia"] == "2026-09-01"
                                      and r["CNPJ_Emissora"] == "41.534.746/0001-62"
                                      and r["Data_Vencimento"] == suspeita["DT_VENC"],
                                      "CRA Ceres candidato")
    exigir(serie, {"Codigo_CETIP": "CRA02300GIH", "Codigo_ISIN": "BRCESCCRA132", "Numero_Serie": "1",
                   "Quantidade_Certificados": "70000", "Valor_Certificados": "39999990.66"},
           "CRA Ceres candidato")
    if Decimal(suspeita["QT_POS_FINAL"]) != Decimal(serie["Quantidade_Certificados"]):
        raise ValueError("A quantidade do CRA no Itaúba não coincide com a série candidata")

    conferir_emissoes_agrosepac(args.cra_2026, series)
    conferir_santa_colomba(posicoes, series, mes)

    print(f"CDA SHA-256 {sha256(args.cda_setembro)}; Informe CRA SHA-256 {sha256(args.cra_2026)}")
    print(f"RURA11 → Agrosepac: cota na linha {index_agr}; valor a receber com código na linha {index_rec}.")
    print(f"RURA11 → Itaúba: {cotas_itauba} cotas sem série na linha {index_itb}; CRA sem código na linha {index_cra}.")
    print(f"Linha {index_informe} do informe: série Ceres compatível, mas o elo com a carteira não está confirmado.")


if __name__ == "__main__":
    try:
        main()
    except (ValueError, KeyError, OSError) as err:
        raise SystemExit(str(err)) from err
