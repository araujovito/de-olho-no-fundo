import csv
from io import StringIO
import unittest
from zipfile import ZipFile
from io import BytesIO

from scripts.itausa.extrair_itr import resumo_documentos, selecionar, valor_em_milhoes

CHAVE = ("023396", "08.827.501/0001-58")
REF = "2026-09-30"
MEMBRO = "itr_cia_aberta_DRE_con_2026.csv"
PLANO = [("aegea", CHAVE, "resultado", "DRE_con", "3.11.01", "07-01")]
DOC = dict(CD_CVM=CHAVE[0], CNPJ_CIA=CHAVE[1], DT_REFER=REF, VERSAO="1",
           CATEG_DOC="ITR", ID_DOC="161978", DT_RECEB="2026-11-04")
LINHA = dict(CD_CVM=CHAVE[0], CNPJ_CIA=CHAVE[1], DT_REFER=REF, VERSAO="1",
             CD_CONTA="3.11.01", ORDEM_EXERC="ÚLTIMO", DT_INI_EXERC="2026-07-01",
             DT_FIM_EXERC=REF, MOEDA="REAL", ESCALA_MOEDA="MIL", VL_CONTA="-246441")
ANTERIOR = dict(LINHA, ORDEM_EXERC="PENÚLTIMO", DT_INI_EXERC="2025-07-01",
                DT_FIM_EXERC="2025-09-30", VL_CONTA="-140405")


def csv_bytes(linhas):
    texto = StringIO()
    w = csv.DictWriter(texto, list(linhas[0]), delimiter=";")
    w.writeheader()
    w.writerows(linhas)
    return texto.getvalue().encode("latin-1")


def montar(docs, linhas):
    b = BytesIO()
    with ZipFile(b, "w") as z:
        z.writestr("itr_cia_aberta_2026.csv", csv_bytes(docs))
        z.writestr(MEMBRO, csv_bytes(linhas))
    return ZipFile(b)


class TestExtrator(unittest.TestCase):
    def test_versao_e_coluna_corretas(self):
        revisao = dict(DOC, VERSAO="2", ID_DOC="99999", DT_RECEB="2026-12-01")
        anualizado = dict(LINHA, DT_INI_EXERC="2026-01-01", VL_CONTA="999")
        outro_cnpj = dict(LINHA, CNPJ_CIA="00.000.000/0001-00", VL_CONTA="999")
        with montar([revisao, DOC], [anualizado, outro_cnpj, LINHA, ANTERIOR]) as z:
            docs = resumo_documentos(z, 2026)
            self.assertEqual(docs[CHAVE]["ID_DOC"], "161978")
            dados = selecionar(z, 2026, docs, PLANO)
        self.assertEqual(dados[("aegea", "resultado", "publicado26")]["valor"], -246.441)
        ponto = dados[("aegea", "resultado", "comparativo25")]
        self.assertEqual((ponto["valor"], ponto["fim"], ponto["recebidoEm"], ponto["versao"]),
                         (-140.405, "2025-09-30", "2026-11-04", 1))

    def test_linha_duplicada_falha(self):
        with montar([DOC], [LINHA, LINHA, ANTERIOR]) as z:
            with self.assertRaisesRegex(ValueError, "duplicada"):
                selecionar(z, 2026, resumo_documentos(z, 2026), PLANO)

    def test_comparativo_ausente_nao_vira_zero(self):
        with montar([DOC], [LINHA]) as z:
            with self.assertRaisesRegex(ValueError, "não localizadas"):
                selecionar(z, 2026, resumo_documentos(z, 2026), PLANO)

    def test_unidades_e_moedas(self):
        self.assertEqual(valor_em_milhoes(dict(LINHA, ESCALA_MOEDA="UNIDADE", VL_CONTA="1000000")), 1)
        with self.assertRaises(ValueError):
            valor_em_milhoes(dict(LINHA, MOEDA="DOLAR"))
        with self.assertRaises(ValueError):
            valor_em_milhoes(dict(LINHA, VL_CONTA="NaN"))

    def test_documento_versionado_em_duplicidade_falha(self):
        with montar([DOC, DOC], [LINHA, ANTERIOR]) as z:
            with self.assertRaisesRegex(ValueError, "Documento duplicado"):
                resumo_documentos(z, 2026)
