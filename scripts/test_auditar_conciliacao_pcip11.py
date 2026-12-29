import os
import dataclasses
import pathlib
import tempfile
import unittest
from decimal import Decimal

from auditar_conciliacao_pcip11 import (
    ALIASES, PERFIS, Declaracao, Lote, associar, auditar, chave_fii, cnpj_validado, ler_paginas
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

    def test_registros_classe_duplicados_mesma_chave_codigo_nao_sao_inequivocos(self):
        # O conjunto codigo/chave é unitário, mas a fonte tem dois registros lógicos.
        # Não escolher um nem interpretar duplicidade como igualdade de declarações.
        r = associar([self.linha(2, "106600000")], [self.rel()],
                     {self.codigo: {self.chave}}, {self.chave: {self.codigo}},
                     {(self.chave, self.codigo): [
                         {"registro_geral": 2, "registro_classe": 3},
                         {"registro_geral": 2, "registro_classe": 4}]})[0]
        self.assertEqual(r["estado"], "nao_conciliado")
        self.assertEqual(r["problemas"], ["divergencia_ou_colisao_registro"])
        self.assertEqual(len(r["provas_cri_chave_codigo"]), 2)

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

    def test_perfil_junho_separa_linhas_estruturadas_com_codigo_nao_cri(self):
        perfil = dataclasses.replace(PERFIS["2026-06"], primeira_pagina=11, ultima_pagina=11,
                                     codigos_pdf=1, estruturadas_pdf=1,
                                     mtm_cri_milhoes=Decimal("3.2"),
                                     mtm_estruturadas_milhoes=Decimal("5.0"))
        tabela = ("Detalhamento de Ativos Código B3 Montante MTM\n"
                  "1 CRI fictício        3,2  0,2% Riza 24L1786760\n"
                  "2 FII fictício        5,0  0,3% n/a 6532725UN1\f")
        linhas, outros = ler_paginas(tabela, perfil)
        self.assertEqual((linhas[0].codigo, linhas[0].pagina), ("24L1786760", 11))
        self.assertEqual(outros, [{"numero_tabela": 2,"pagina": 11,"valor_milhoes": Decimal("5.0")}])
        with self.assertRaisesRegex(ValueError,"operação estruturada"):
            ler_paginas(tabela.replace("6532725UN1","24L1786760"), perfil)
        with self.assertRaisesRegex(ValueError,"seis páginas"):
            ler_paginas(tabela, PERFIS["2026-09"])

    def test_fonte_oficial_junho_se_disponivel(self):
        fii, cri, pdf = (os.getenv(f"PCIP11_{k}") for k in ("FII","CRI","PDF_JUNHO"))
        if not all((fii, cri, pdf)):
            self.skipTest("configure PCIP11_FII, PCIP11_CRI e PCIP11_PDF_JUNHO com as três fontes")
        r = auditar(*map(pathlib.Path,(fii,cri,pdf)),competencia="2026-06")
        self.assertEqual((r["referencia_fii"],r["competencia_cri"],r["relatorio_fnet"]),
                         ("2026-06-30","2026-06-01",1261593))
        self.assertEqual((r["lotes_cri_cra"],r["grupos_fii"],r["codigos_relatorio_cri"]), (144,83,81))
        self.assertEqual((r["quantidade_codigos_candidatos_estritos"],r["quantidade_lotes_candidatos_estritos"]),
                         (67,116))
        self.assertEqual(r["valor_candidato_estrito_reais"],Decimal("1003030993.57"))
        g = {x["codigo"]: x for x in r["grupos"]}
        self.assertEqual(g["24L1786760"]["problemas"], ["divergencia_valor"])
        self.assertIn("divergencia_emissor_relatorio",g["24K1726028"]["problemas"])
        self.assertIn("divergencia_ou_colisao_registro",g["25H3737685"]["problemas"])
        self.assertIn("chave_ou_codigo_registro_ausente",g["25H3737686"]["problemas"])
        conflito = g["24D3314338"]
        self.assertEqual(conflito["problemas"], ["divergencia_ou_colisao_registro"])
        self.assertEqual([p["registro_classe"] for p in conflito["provas_cri_chave_codigo"]], [46428, 46429])
        self.assertEqual(conflito["valor_fii_reais"], Decimal("8115242.27"))
        # A carta de junho não pode ser aceita no perfil de setembro, mesmo que a tabela seja parecida.
        with self.assertRaisesRegex(ValueError,"hash da fonte pdf"):
            auditar(*map(pathlib.Path,(fii,cri,pdf)),competencia="2026-09")

    def test_fonte_oficial_se_disponivel(self):
        fii, cri, pdf = (os.getenv(f"PCIP11_{k}") for k in ("FII","CRI","PDF"))
        if not all((fii, cri, pdf)):
            self.skipTest("configure PCIP11_FII, PCIP11_CRI e PCIP11_PDF com as três fontes originais")
        r = auditar(*map(pathlib.Path, (fii, cri, pdf)))
        self.assertEqual((r["lotes_cri_cra"], r["grupos_fii"],r["codigos_relatorio_cri"]), (165,90,88))
        self.assertEqual(r["quantidade_codigos_candidatos_estritos"],72)
        self.assertEqual(r["quantidade_lotes_candidatos_estritos"],118)
        self.assertEqual(r["valor_candidato_estrito_reais"],Decimal("1009901235.97"))
        g = {x["codigo"]: x for x in r["grupos"]}
        self.assertEqual(g["24L1786760"]["problemas"],["divergencia_valor"])
        self.assertEqual(g["26F3683226"]["problemas"],["divergencia_emissor_relatorio"])
        self.assertIn("chave_fii_incompleta_ou_divergente",g["24J2922844"]["problemas"])
        conflito = g["24D3314338"]
        self.assertEqual(conflito["problemas"], ["divergencia_ou_colisao_registro"])
        self.assertEqual([p["registro_classe"] for p in conflito["provas_cri_chave_codigo"]], [46437, 46438])
        self.assertEqual(conflito["valor_fii_reais"], Decimal("6608494.82"))


if __name__ == "__main__":
    unittest.main()
