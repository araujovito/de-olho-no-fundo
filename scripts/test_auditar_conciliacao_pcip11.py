import os
import pathlib
import tempfile
import unittest
from decimal import Decimal

from auditar_conciliacao_pcip11 import (
    ALIASES, Declaracao, Lote, associar, auditar, chave_fii, cnpj_validado, ler_paginas
)


class AuditoriaPCIPTest(unittest.TestCase):
    codigo = "26F3683226"
    chave = (ALIASES["Província"][0], 171, 1)

    def linha(self, registro, valor, codigo=None, chave=None):
        return Lote(registro, codigo or self.codigo, "4200649000107", chave or self.chave, Decimal(valor))

    def rel(self, valor="106.6", alias="Província", codigo=None):
        return Declaracao(13, 7, 1, codigo or self.codigo, alias, Decimal(valor))

    def combinar(self, linhas, rel=None, por_codigo=None, por_chave=None):
        return associar(linhas, [self.rel()] if rel is None else rel,
                        {self.codigo: {self.chave}} if por_codigo is None else por_codigo,
                        {self.chave: {self.codigo}} if por_chave is None else por_chave,
                        {(self.chave, self.codigo): [{"registro_geral": 2, "registro_classe": 3}]})

    def test_agrupa_lotes_por_codigo_e_chave_sem_rateio(self):
        r = self.combinar([self.linha(2, "55261857.65"), self.linha(3, "33460366.01"),
                           self.linha(4, "17894698.47")])[0]
        self.assertEqual(r["estado"], "candidato_estrito")
        self.assertEqual(r["valor_fii_reais"], Decimal("106616922.13"))
        self.assertEqual(len(r["lotes"]), 3)
        self.assertEqual(r["diferenca_fii_menos_mtm_reais"], Decimal("16922.13"))

    def test_identidade_contradita_nao_vira_match_por_valor(self):
        linha = self.linha(2, "106600000")
        self.assertIn("divergencia_emissor_relatorio", self.combinar([linha], [self.rel(alias="Opea")])[0]["problemas"])
        self.assertIn("divergencia_ou_colisao_registro", self.combinar(
            [linha], por_chave={self.chave: {self.codigo, "24L1786760"}})[0]["problemas"])
        self.assertIn("divergencia_ou_colisao_registro", self.combinar(
            [linha], por_codigo={self.codigo: {("02773542000122", 171, 1)}})[0]["problemas"])
        self.assertIn("colisao_codigo_relatorio", self.combinar([linha], [self.rel(), self.rel()])[0]["problemas"])

    def test_codigo_mesmo_com_chaves_diferentes_e_valor_fora_da_margem(self):
        r = self.combinar([self.linha(2, "106600000"), self.linha(3, "0", chave=("02773542000122",171,1))])[0]
        self.assertIn("chave_fii_incompleta_ou_divergente", r["problemas"])
        r = self.combinar([self.linha(2, "106549999.99")])[0]
        self.assertIn("divergencia_valor", r["problemas"])
        self.assertEqual(self.combinar([self.linha(2, "106550000")])[0]["estado"], "candidato_estrito")

    def test_cnpj_invalidado_sem_inferir_digito_perdido_interno(self):
        self.assertEqual(cnpj_validado("4200649000107"), "04200649000107")
        self.assertIsNone(cnpj_validado("2500568300109"))
        self.assertIsNone(chave_fii({"CNPJ_Emissor":"2500568300109","Emissao":"134","Serie":"12"}))
        self.assertEqual(cnpj_validado("25005683000109"), "25005683000109")

    def test_hash_trocado_e_perfil_pdf_incompleto_falham(self):
        with tempfile.TemporaryDirectory() as d:
            falso = pathlib.Path(d) / "falso.zip"
            falso.write_bytes(b"falso")
            with self.assertRaisesRegex(ValueError, "hash da fonte fii"):
                auditar(falso, falso, falso)
        with self.assertRaisesRegex(ValueError, "seis páginas"):
            ler_paginas("Detalhamento de Ativos\f")

    def test_fonte_oficial_se_disponivel(self):
        fii, cri, pdf = (os.getenv(f"PCIP11_{k}") for k in ("FII","CRI","PDF"))
        if not all((fii, cri, pdf)):
            self.skipTest("configure PCIP11_FII, PCIP11_CRI e PCIP11_PDF com as três fontes originais")
        r = auditar(*map(pathlib.Path, (fii, cri, pdf)))
        self.assertEqual((r["lotes_cri_cra"], r["grupos_fii"],r["codigos_relatorio_cri"]), (165,90,88))
        self.assertEqual(r["quantidade_codigos_candidatos_estritos"],73)
        self.assertEqual(r["quantidade_lotes_candidatos_estritos"],125)
        self.assertEqual(r["valor_candidato_estrito_reais"],Decimal("1016509730.79"))
        g = {x["codigo"]: x for x in r["grupos"]}
        self.assertEqual(g["24L1786760"]["problemas"],["divergencia_valor"])
        self.assertEqual(g["26F3683226"]["problemas"],["divergencia_emissor_relatorio"])
        self.assertIn("chave_fii_incompleta_ou_divergente",g["24J2922844"]["problemas"])


if __name__ == "__main__":
    unittest.main()
