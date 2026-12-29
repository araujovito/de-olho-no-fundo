import os
import pathlib
import tempfile
import unittest
from decimal import Decimal

from auditar_chave_recr11 import auditar, comparar, comparar_periodos, parse_portfolio, classificar_alias, intersecao

A = ("02773542000122", 1, 254)
B = ("03559006000191", 1, 254)
X = "20A0882847"
P = {"registro_geral": 17, "registro_classe": 18, "versao": 1, "certificado": "TESTE"}
L = {"pagina": 5, "linha": 10, "alias_relatorio": "Opea", "valor_reais": Decimal("100")}


def lote(chave=A, valor="100.00", linha=2):
    return {"registro_fii": linha, "chave": chave, "valor_reais": Decimal(valor), "quantidade": Decimal("1")}


class RecrAuditoriaTest(unittest.TestCase):
    def test_multiplos_lotes_com_mesmo_codigo_sem_repartir_valor_pdf(self):
        r = comparar(X, [lote(valor="40.20"), lote(valor="59.49", linha=3)], L,
                     {X: {A}}, {(A, X): [P]})
        self.assertEqual(r["valor_cvm_reais"], Decimal("99.69"))
        self.assertTrue(r["valor_compativel_arredondamento_real"])
        self.assertEqual(r["relatorio"]["valor_reais"], Decimal("100"))
        self.assertEqual([p["estado_registro"] for p in r["lotes"]], ["confirmado_codigo_chave"] * 2)

    def test_codigo_e_valor_nao_superam_cnpj_divergente(self):
        r = comparar(X, [lote(B)], L, {X: {A}}, {(A, X): [P]})
        self.assertTrue(r["valor_compativel_arredondamento_real"])
        self.assertEqual(r["lotes"][0]["estado_registro"], "chave_divergente")

    def test_ausencia_ambiguidade_e_valor_divergente(self):
        self.assertEqual(comparar(X, [lote()], L, {}, {})["lotes"][0]["estado_registro"], "sem_registro_cri")
        r = comparar(X, [lote()], L, {X: {A, B}}, {(A, X): [P], (B, X): [P]})
        self.assertEqual(r["lotes"][0]["estado_registro"], "codigo_ambiguo")
        r = comparar(X, [lote(valor="99.49")], L, {X: {A}}, {(A, X): [P]})
        self.assertFalse(r["valor_compativel_arredondamento_real"])
        self.assertEqual(r["lotes"][0]["estado_registro"], "confirmado_codigo_chave")

    def test_formato_pdf_desconhecido_falha(self):
        with self.assertRaisesRegex(ValueError, "cabeçalho"):
            parse_portfolio(["incompleto", "", ""])
        cabecalho = "PORTFÓLIO Código ativo Valor setembro de 2026\n"
        with self.assertRaisesRegex(ValueError, "linha da carteira"):
            parse_portfolio([cabecalho + f"Opea  {X}  1.23  1,0%", cabecalho, cabecalho])
        with self.assertRaisesRegex(ValueError, "código repetido"):
            parse_portfolio([cabecalho + f"Opea  {X}  100  1,0%\nOpea  {X}  100  1,0%", cabecalho, cabecalho])

    def test_intersecao_alias_divergente_ou_nao_validado_nao_entra(self):
        grupo = comparar(X, [lote()], L, {X: {A}}, {(A, X): [P]})
        geral = {17: {"CNPJ_Emissora": "03.559.006/0001-91",
                      "Companhia_Emissora": "OUTRA", "Data_Referencia": "2026-09-01",
                      "Codigo_Identificacao_Certificado": "TESTE", "Versao": "1"}}
        grupo["alias"] = classificar_alias(grupo, geral)
        self.assertEqual(grupo["alias"]["estado"], "divergente")
        self.assertEqual(intersecao([grupo], False)["grupos"], 1)
        self.assertEqual(intersecao([grupo], True)["grupos"], 0)
        grupo["alias"] = classificar_alias(grupo, {})
        self.assertEqual(grupo["alias"]["estado"], "nao_validado")
        self.assertEqual(intersecao([grupo], True)["grupos"], 0)

    def test_historico_preserva_conjuntos_e_chaves(self):
        r = comparar_periodos({X: [lote()]}, {X: [lote(B, "101")], "99A0000000": [lote()]})
        self.assertEqual(r["codigos_com_chave_declarada_diferente"], [X])
        self.assertEqual(r["variacao_saldo_comuns_reais"], Decimal("1"))
        self.assertEqual(r["entradas_no_conjunto"][0]["codigo"], "99A0000000")

    @unittest.skipUnless(os.getenv("FUNDO_FIXTURE_RECR_DIR") and os.getenv("FUNDO_FIXTURE_CVM_PAPEL_DIR")
                         and os.getenv("FUNDO_FIXTURE_MXRF_CONCILIACAO_DIR"), "Fontes oficiais opcionais")
    def test_amostra_oficial_e_hash(self):
        fii = pathlib.Path(os.environ["FUNDO_FIXTURE_CVM_PAPEL_DIR"])
        registro = pathlib.Path(os.environ["FUNDO_FIXTURE_MXRF_CONCILIACAO_DIR"])
        pdf = pathlib.Path(os.environ["FUNDO_FIXTURE_RECR_DIR"]) / "1342523.pdf"
        args = [fii / "inf_trimestral_fii_2026.zip", fii / "inf_mensal_fii_2026.zip",
                registro / "inf_mensal_cri_2026.zip", registro / "inf_mensal_cra_2026.zip", pdf]
        r = auditar(*args)
        self.assertEqual((r["lotes_cvm"], r["codigos_comuns"], r["codigos_valor_compativel"]), (322, 99, 93))
        self.assertEqual(r["contagem_lotes_por_registro"],
                         {"confirmado_codigo_chave": 232, "chave_divergente": 72, "sem_registro_cri": 18})
        self.assertEqual(r["valor_lotes_por_registro_reais"]["confirmado_codigo_chave"], Decimal("1711495060.56"))
        self.assertEqual(r["diferenca_mensal_menos_trimestral_reais"], Decimal("89757520.62"))
        self.assertEqual(r["contagem_codigos_por_registro"],
                         {"confirmado_codigo_chave": 78, "chave_divergente": 20, "sem_registro_cri": 1})
        g = {p["codigo"]: p for p in r["grupos_codigo"]}
        self.assertEqual(g["21K0906902"]["diferenca_pdf_menos_cvm_reais"], Decimal("41690294.17"))
        self.assertEqual(len(g["21K0906902"]["lotes"]), 18)
        self.assertTrue(all(p["estado_registro"] == "chave_divergente" for p in g["21K0906902"]["lotes"]))
        self.assertEqual(r["historico_trimestral"]["variacao_saldo_comuns_reais"], Decimal("75415911.07"))
        self.assertEqual(r["historico_trimestral"]["codigos_comuns"], 98)
        self.assertEqual(r["historico_trimestral"]["codigos_com_chave_declarada_diferente"], [])
        self.assertEqual(r["cra_codigos_encontrados"], 0)
        for chave in ("intersecao_codigo_chave_valor", "intersecao_com_alias_conferido"):
            inter = r[chave]
            self.assertEqual((inter["grupos"], inter["lotes"], inter["valor_cvm_reais"]),
                             (73, 212, Decimal("1550915674.30")))
        self.assertEqual(g["15E0186329"]["alias"]["nome_historico"]["registro_geral"], 10534)
        self.assertEqual(g["15E0186329"]["alias"]["registro_geral"], 10537)
        with tempfile.TemporaryDirectory() as tmp:
            alterado = pathlib.Path(tmp) / "pdf.bin"
            alterado.write_bytes(pdf.read_bytes() + b"\n")
            with self.assertRaisesRegex(ValueError, "fonte pdf diferente"):
                auditar(*args[:-1], alterado)


if __name__ == "__main__":
    unittest.main()
