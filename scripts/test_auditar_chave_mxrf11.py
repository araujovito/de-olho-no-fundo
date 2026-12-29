from decimal import Decimal
import io
import os
from pathlib import Path
import tempfile
import unittest
import zipfile

from auditar_chave_mxrf11 import Declaracao, Posicao, associar, auditar, linhas_zip, registro_cri

A = ("10608405000160", 27, 1)
B = ("10608405000160", 27, 2)
ZERO = ("10608405000160", 0, 0)
X = "24B1276213"
Y = "24B1276266"
PROVA = {"registro_geral": 2, "registro_classe": 2, "versao": 1, "certificado": "ficticio"}


def pos(chave=A, valor="1000", registro=2):
    return Posicao(registro, chave, Decimal(valor))


def rel(chave=A, codigo=X, valor="99"):
    return Declaracao(11, 1, codigo, chave, Decimal(valor))


def resultado(posicoes, linhas, codigos=None, chaves=None, provas=None):
    return associar(posicoes, linhas, {X: {A}} if codigos is None else codigos,
                   {A: {X}} if chaves is None else chaves,
                   {(A, X): [PROVA]} if provas is None else provas)


class ChaveTeste(unittest.TestCase):
    def test_exige_identidade_e_mantem_valor_divergente(self):
        r = resultado([pos()], [rel()])[0]
        self.assertEqual(r["estado"], "associacao_inequivoca")
        self.assertEqual(r["codigo_associado"], X)
        self.assertEqual(r["valor_fii_reais"], "1000")
        self.assertEqual(r["linhas_relatorio"][0]["valor_milhoes"], Decimal("99"))
        self.assertEqual(r["provas_registro"], [PROVA])

    def test_zero_nao_e_chave_mesmo_se_codigo_unico(self):
        r = resultado([pos(ZERO)], [rel(ZERO)], {X: {ZERO}}, {ZERO: {X}})[0]
        self.assertEqual(r["estado"], "chave_fii_incompleta")
        self.assertIsNone(r["codigo_associado"])

    def test_quantidade_ou_valor_igual_nao_cria_par(self):
        r = resultado([pos(B, "99000000")], [rel(A, X, "99")])[0]
        self.assertEqual(r["estado"], "sem_linha_relatorio")
        self.assertIsNone(r["codigo_associado"])

    def test_colisao_fii_nao_reparte_valores(self):
        r = resultado([pos(registro=2), pos(registro=3)], [rel()])
        self.assertTrue(all(x["estado"] == "colisao_fii" and x["codigo_associado"] is None for x in r))

    def test_colisao_relatorio_nao_escolhe_por_valor(self):
        r = resultado([pos()], [rel(A, X, "0.001"), rel(A, Y, "99")])[0]
        self.assertEqual(r["estado"], "colisao_relatorio")
        self.assertIsNone(r["codigo_associado"])

    def test_registro_com_multiplos_codigos_mantem_lacuna(self):
        r = resultado([pos()], [rel()], {X: {A}, Y: {A}}, {A: {X, Y}})[0]
        self.assertEqual(r["estado"], "colisao_registro")
        self.assertEqual(r["codigos_registro"], [X, Y])

    def test_codigo_vinculado_a_mais_de_uma_chave_nao_confirma(self):
        r = resultado([pos()], [rel()], {X: {A, B}}, {A: {X}, B: {X}})[0]
        self.assertEqual(r["estado"], "divergencia_registro")
        self.assertIsNone(r["codigo_associado"])

    def test_codigo_repetido_em_duas_linhas_do_relatorio_nao_confirma(self):
        r = resultado([pos()], [rel(A, X), rel(B, X)])[0]
        self.assertEqual(r["estado"], "divergencia_registro")
        self.assertIsNone(r["codigo_associado"])

    def test_chave_sem_registro_e_sem_proveniencia(self):
        self.assertEqual(resultado([pos()], [rel()], {}, {})[0]["estado"], "sem_chave_registro")
        r = resultado([pos()], [rel()], provas={})[0]
        self.assertEqual(r["estado"], "divergencia_registro")
        self.assertIsNone(r["codigo_associado"])

    def test_registro_usa_competencia_e_mesma_versao(self):
        with tempfile.TemporaryDirectory() as d:
            p = Path(d) / "cri.zip"
            with zipfile.ZipFile(p, "w") as z:
                z.writestr("inf_mensal_cri_geral_2026.csv",
                           "CNPJ_Emissora;Codigo_Identificacao_Certificado;Data_Referencia;Versao;Numero_Emissao\n"
                           "10.608.405/0001-60;AAA;2026-08-01;9;80\n"
                           "10.608.405/0001-60;AAA;2026-09-01;1;99\n"
                           "10.608.405/0001-60;AAA;2026-09-01;2;27\n")
                z.writestr("inf_mensal_cri_classe_2026.csv",
                           "CNPJ_Emissora;Codigo_Identificacao_Certificado;Data_Referencia;Versao;Numero_Serie;Codigo_CETIP\n"
                           f"10.608.405/0001-60;AAA;2026-08-01;9;1;{Y}\n"
                           f"10.608.405/0001-60;AAA;2026-09-01;1;1;{Y}\n"
                           f"10.608.405/0001-60;AAA;2026-09-01;2;1;{X}\n")
            codigos, chaves, provas = registro_cri(p)
            self.assertEqual(codigos, {X: {A}})
            self.assertEqual(chaves, {A: {X}})
            self.assertEqual(provas[(A, X)][0]["versao"], 2)

    def test_csv_literal_nao_engole_registro_com_aspas(self):
        out = io.BytesIO()
        with zipfile.ZipFile(out, "w") as z:
            z.writestr("teste.csv", 'a;b;c\n1;"texto;1\n2;normal;2\n')
        with zipfile.ZipFile(out) as z:
            self.assertEqual(len(list(linhas_zip(z, "teste.csv", literal=True))), 2)

    def test_csv_largura_incorreta_falha(self):
        out = io.BytesIO()
        with zipfile.ZipFile(out, "w") as z:
            z.writestr("teste.csv", "a;b;c\n1;2\n")
        with zipfile.ZipFile(out) as z:
            with self.assertRaisesRegex(ValueError, "largura inesperada"):
                list(linhas_zip(z, "teste.csv", literal=True))

    @unittest.skipUnless(os.getenv("FUNDO_FIXTURE_MXRF_DIR") and os.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR"),
                         "Fontes oficiais opcionais")
    def test_amostra_oficial(self):
        mxrf = Path(os.environ["FUNDO_FIXTURE_MXRF_DIR"])
        fii = Path(os.environ["FUNDO_FIXTURE_CVM_PAPEL_DIR"])
        r = auditar(fii / "inf_trimestral_fii_2026.zip", mxrf / "inf_mensal_cri_2026.zip",
                     mxrf / "1367646.pdf")
        self.assertEqual(r["lotes"], 98)
        self.assertEqual(r["linhas_relatorio"], 91)
        self.assertEqual(r["contagem"], {"associacao_inequivoca": 46, "colisao_registro": 9,
                         "chave_fii_incompleta": 22, "sem_chave_registro": 1, "divergencia_registro": 5,
                         "sem_linha_relatorio": 12, "colisao_relatorio": 3})
        self.assertEqual(r["valores_reais"]["associacao_inequivoca"], Decimal("2292907999.43"))
        self.assertEqual(sum(r["valores_reais"].values()), Decimal("3892924050.08"))
        self.assertEqual(r["fracao_valor_fii_ligado"], Decimal("0.5889937666220024248020558752"))
        self.assertEqual(sum(p["codigo_associado"] is not None for p in r["posicoes"]), 46)
        self.assertEqual(len(r["linhas_relatorio_sem_serie"]), 2)
        self.assertEqual(len(r["colisoes_relatorio"]), 3)
        self.assertEqual(len(r["codigos_relatorio_sem_ligacao"]), 45)


    @unittest.skipUnless(os.getenv("FUNDO_FIXTURE_MXRF_JUN_DIR") and os.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR"),
                         "Fontes oficiais de junho opcionais")
    def test_junho_oficial_e_recusa_pdf_de_outra_competencia(self):
        mxrf = Path(os.environ["FUNDO_FIXTURE_MXRF_JUN_DIR"])
        fii = Path(os.environ["FUNDO_FIXTURE_CVM_PAPEL_DIR"]) / "inf_trimestral_fii_2026.zip"
        cri = mxrf / "inf_mensal_cri_2026.zip"
        r = auditar(fii, cri, mxrf / "1277999.pdf", "2026-06")
        self.assertEqual(r["data_referencia_fii"], "2026-06-30")
        self.assertEqual(r["competencia_registro"], "2026-06-01")
        self.assertEqual(r["id_relatorio"], 1277999)
        self.assertEqual(r["lotes"], 82)
        self.assertEqual(r["linhas_relatorio"], 77)
        self.assertEqual(r["soma_linhas_relatorio_milhoes"], Decimal("3082.68"))
        self.assertEqual(r["total_impresso_relatorio_milhoes"], Decimal("3082.65"))
        self.assertEqual(len(r["aliases_corroborados"]), 8)
        self.assertEqual(r["contagem"], {
            "associacao_inequivoca": 47, "sem_linha_relatorio": 10, "chave_fii_incompleta": 10,
            "colisao_registro": 9, "colisao_relatorio": 3, "divergencia_registro": 2, "sem_chave_registro": 1,
        })
        self.assertEqual(r["valores_reais"]["associacao_inequivoca"], Decimal("2052969465.23"))
        self.assertEqual(sum(r["valores_reais"].values()), Decimal("3082647402.49"))
        self.assertEqual(len(r["linhas_relatorio_sem_ligacao"]), 30)
        self.assertEqual(len(r["linhas_relatorio_sem_serie"]), 2)
        for posicao in r["posicoes"]:
            if posicao["estado"] == "associacao_inequivoca":
                self.assertTrue(posicao["provas_registro"])
            else:
                self.assertIsNone(posicao["codigo_associado"])
        with self.assertRaisesRegex(ValueError, "fonte pdf diferente"):
            auditar(fii, cri, mxrf / "1277999.pdf", "2026-09")


if __name__ == "__main__":
    unittest.main()
