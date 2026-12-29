"""Conferência transversal dos quatro adaptadores, contra as linhas originais.
Só lê fixtures oficiais fornecidas pelo operador; não aprova vínculos nem acessa rede.
"""
import os
from pathlib import Path
import unittest
import zipfile
from decimal import Decimal

import auditar_conciliacao_pcip11 as pcip
import auditar_irim11_setembro as irim
import auditar_chave_mcci11 as mcci
import auditar_chave_recr11 as recr
from auditar_chave_mxrf11 import linhas_zip


@unittest.skipUnless(os.getenv("FUNDO_FIXTURE_MULTIFUNDO_DIR") and os.getenv("FUNDO_FIXTURE_PCIP_DIR"),
                     "Fixtures oficiais multifundo e PCIP opcionais")
class ConferenciaManifestoMultifundo(unittest.TestCase):
    def test_denominador_original_particao_e_provas_validas_em_todos_perfis(self):
        pasta = Path(os.environ["FUNDO_FIXTURE_MULTIFUNDO_DIR"])
        pcip_pasta = Path(os.environ["FUNDO_FIXTURE_PCIP_DIR"])
        fii = pasta / "inf_trimestral_fii_2026.zip"
        mensal = pasta / "inf_mensal_fii_2026.zip"
        cri = pasta / "inf_mensal_cri_2026.zip"
        cra = pasta / "inf_mensal_cra_2026.zip"

        def conferir(cnpj, referencia, linhas, candidatos, esperado):
            """Cada registro do CRI/CRA direto comparece uma vez; nenhum grupo muda a base."""
            with zipfile.ZipFile(fii) as z:
                bruto = {i: Decimal(r["Valor"]) for i, r in
                         linhas_zip(z, "inf_trimestral_fii_ativo_2026.csv")
                         if pcip.cnpj_validado(r["CNPJ_Fundo_Classe"]) == cnpj
                         and r["Data_Referencia"] == referencia and r["Versao"] == "1"
                         and r["Tipo"] == "CRI/CRA"}
            self.assertEqual(len(linhas), len(bruto))
            self.assertEqual({i: Decimal(v) for i, v in linhas}, bruto)
            self.assertEqual(len({i for i, _ in linhas}), len(linhas), "registro repetido")
            self.assertEqual(len({i for i, _, _ in candidatos}), len(candidatos), "lote candidato repetido")
            for i, chave, codigo in candidatos:
                self.assertIn(i, bruto)
                self.assertEqual(pcip.cnpj_validado(chave[0]), chave[0])
                self.assertGreater(int(chave[1]), 0)
                self.assertGreater(int(chave[2]), 0)
                self.assertRegex(codigo, r"^\d{2}[A-L]\d{7}$")
            self.assertEqual((len(candidatos), sum(bruto[i] for i, _, _ in candidatos), sum(bruto.values())),
                             esperado)

        for mes, documento, esperado in (
            ("2026-06", 1261593, (116, Decimal("1003030993.57"), Decimal("1130104109.78"))),
            ("2026-09", 1356052, (118, Decimal("1009901235.97"), Decimal("1212530594.59"))),
        ):
            with self.subTest(fundo="PCIP11", mes=mes):
                r = pcip.auditar(fii, cri, pcip_pasta / f"{documento}.pdf", mes)
                linhas = [(l["registro"], l["valor"]) for g in r["grupos"] for l in g["lotes"]]
                gs = [g for g in r["grupos"] if g["estado"] == "candidato_estrito"]
                for g in gs:
                    self.assertEqual(len(g["provas_cri_chave_codigo"]), 1)
                    self.assertEqual(len(g["relatorio"]), 1)
                    self.assertEqual(g["problemas"], [])
                    self.assertNotEqual(g["codigo"], "24D3314338")
                    self.assertLessEqual(abs(g["diferenca_fii_menos_mtm_reais"]), Decimal("50000"))
                candidatos = [(l["registro"], l["chave"], g["codigo"]) for g in gs for l in g["lotes"]]
                conferir(r["cnpj"], r["referencia_fii"], linhas, candidatos, esperado)

        with self.subTest(fundo="IRIM11"):
            r = irim.auditar(fii, mensal, cri, cra, pasta / "1349876.pdf")
            linhas = [(p["registro_fii"], p["valor_fii_reais"]) for p in r["posicoes"]]
            ps = [p for p in r["posicoes"] if p["estado"] == "candidato_documental"]
            self.assertEqual(r["situacao"], "CANDIDATOS_PENDENTES_REVISAO")
            for p in ps:
                self.assertEqual(len(p["provas_registro"]), 1)
                self.assertEqual(p["colisoes_cra"], [])
                self.assertEqual(len(p["linhas_relatorio"]), 1)
                self.assertIn("peso_pl_pct", p["linhas_relatorio"][0])
                self.assertNotIn("valor_reais", p["linhas_relatorio"][0])
            candidatos = [(p["registro_fii"], p["chave"], p["codigo_candidato"]) for p in ps]
            conferir(irim.CNPJ, r["data_referencia"], linhas, candidatos,
                      (91, Decimal("876721486.22"), Decimal("2304560181.43")))

        with self.subTest(fundo="MCCI11"):
            r = mcci.auditar(fii, cri, cra, pasta / "1360873.pdf")
            linhas = [(p["registro_fii"], p["valor_fii_reais"]) for p in r["posicoes"]]
            ps = [p for p in r["posicoes"] if p["estado"] == "CANDIDATO_REVISAO_HUMANA"]
            self.assertEqual(r["status"], "AUDITORIA_CANDIDATOS_NAO_PUBLICADOS")
            self.assertFalse(r["metadados_relatorio"]["referencia_fnet_coincidente"])
            self.assertEqual(r["metadados_relatorio"]["referencia_fnet"], "2026-10-28")
            for p in ps:
                self.assertEqual(len(p["registros_chave"]), 1)
                self.assertEqual(p["evidencia"]["classe"]["tipo"], "CRI")
            candidatos = [(p["registro_fii"], p["chave"], p["codigo_candidato"]) for p in ps]
            conferir(mcci.CNPJ, r["data_referencia_fii"], linhas, candidatos,
                      (14, Decimal("670552054.23"), Decimal("1268164768.73")))

        with self.subTest(fundo="RECR11"):
            r = recr.auditar(fii, mensal, cri, cra, pasta / "1342523.pdf")
            linhas = [(l["registro_fii"], l["valor_reais"]) for g in r["grupos_codigo"] for l in g["lotes"]]
            aprovaveis = set(r["intersecao_com_alias_conferido"]["codigos"])
            gs = [g for g in r["grupos_codigo"] if g["codigo"] in aprovaveis]
            self.assertEqual(len(gs), 73)
            self.assertEqual(r["diferenca_mensal_menos_trimestral_reais"], Decimal("89757520.62"))
            for g in gs:
                self.assertEqual(len(g["registros_cri_candidatos"]), 1)
                self.assertEqual(g["alias"]["estado"], "conferido")
                self.assertLessEqual(abs(g["diferenca_pdf_menos_cvm_reais"]), Decimal("0.50"))
                self.assertTrue(all(l["estado_registro"] == "confirmado_codigo_chave" for l in g["lotes"]))
            candidatos = [(l["registro_fii"], l["chave"], g["codigo"]) for g in gs for l in g["lotes"]]
            conferir(recr.CNPJ, r["data_referencia"], linhas, candidatos,
                      (212, Decimal("1550915674.30"), Decimal("2214069365.75")))


if __name__ == "__main__":
    unittest.main()
