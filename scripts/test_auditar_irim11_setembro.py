import os
import pathlib
import unittest
from decimal import Decimal
from auditar_irim11_setembro import classificar, auditar


class TestIrim11Audit(unittest.TestCase):
    def setUp(self):
        self.k = ("02773542000122", 174, 1)
        self.c = "23I1696564"
        self.provas = {(self.k, self.c): [{"registro_classe": 3, "registro_geral": 2}]}
        self.memo = {self.c: {"peso_pl_pct": Decimal("10.00")}}

    def status(self, *, k=None, n=1, codigos=None, por_codigo=None, provas=None, cra=None, memo=None, valor="100"):
        return classificar(k or self.k, n, {self.c} if codigos is None else codigos,
            {self.c: {self.k}} if por_codigo is None else por_codigo,
            self.provas if provas is None else provas, {} if cra is None else cra,
            self.memo if memo is None else memo, Decimal(valor), Decimal("1000"))

    def test_codigo_candidato_exige_tres_fontes_e_peso(self):
        self.assertEqual(self.status(), ("candidato_documental", self.c))
        self.assertEqual(self.status(memo={}), ("sem_codigo_relatorio", None))
        self.assertEqual(self.status(valor="100.06"), ("peso_pl_divergente", None))
        self.assertEqual(self.status(provas={}), ("divergencia_registro", None))

    def test_colisoes_nao_sao_resolvidas_por_peso(self):
        self.assertEqual(self.status(cra={self.k: [{"codigo": "CRA99999999"}]}), ("colisao_cri_cra", None))
        self.assertEqual(self.status(codigos={self.c, "23F2356215"}), ("colisao_registro_cri", None))
        self.assertEqual(self.status(n=2), ("colisao_fii", None))
        self.assertEqual(self.status(por_codigo={self.c: {self.k, ("08769451000108", 174, 1)}}), ("divergencia_registro", None))
        self.assertEqual(self.status(k=(self.k[0], 0, 1)), ("chave_fii_incompleta", None))
        self.assertEqual(self.status(codigos=set()), ("sem_chave_registro", None))

    @unittest.skipUnless(os.getenv("FUNDO_FIXTURE_IRIM_DIR"), "fontes oficiais opcionais")
    def test_amostra_oficial_setembro(self):
        d = pathlib.Path(os.environ["FUNDO_FIXTURE_IRIM_DIR"])
        r = auditar(d/"inf_trimestral_fii_2026.zip", d/"inf_mensal_fii_2026.zip", d/"inf_mensal_cri_2026.zip",
                    d/"inf_mensal_cra_2026.zip", d/"1349876.pdf")
        self.assertEqual(r["situacao"], "CANDIDATOS_PENDENTES_REVISAO")
        self.assertEqual(r["contagem"]["candidato_documental"], 91)
        self.assertEqual(r["valores_reais"]["candidato_documental"], "876721486.22")
        self.assertEqual(r["contagem"]["colisao_cri_cra"], 23)
        self.assertEqual(len(r["posicoes"]), 154)
        self.assertEqual(sum(r["contagem"].values()), 154)
        self.assertEqual(sum(Decimal(v) for v in r["valores_reais"].values()), Decimal(r["total_fii_reais"]))
        self.assertTrue(all(p["codigo_candidato"] is None for p in r["posicoes"] if p["estado"] != "candidato_documental"))


    @unittest.skipUnless(os.getenv("FUNDO_FIXTURE_IRIM_DIR"), "fontes oficiais opcionais")
    def test_junho_com_data_base_29_nao_passa_perfil_setembro(self):
        d = pathlib.Path(os.environ["FUNDO_FIXTURE_IRIM_DIR"])
        if not (d / "1246365.pdf").is_file():
            self.skipTest("relatório excepcional de junho não disponível")
        with self.assertRaisesRegex(ValueError, "hash de pdf"):
            auditar(d/"inf_trimestral_fii_2026.zip", d/"inf_mensal_fii_2026.zip", d/"inf_mensal_cri_2026.zip",
                    d/"inf_mensal_cra_2026.zip", d/"1246365.pdf")

if __name__ == "__main__":
    unittest.main()
