"""Casos artificiais adversariais e amostra real opt-in, sem rede."""
from decimal import Decimal
import os
from pathlib import Path
import tempfile
import unittest
import zipfile

from auditar_chave_mcci11 import Classe, LinhaRelatorio, Posicao, associar, auditar, registro

A = ("41811375000119", 7, 1)
B = ("41811375000119", 7, 2)
X = "26A0000001"
Y = "26A0000002"


def pos(chave=A, valor="1000000", registro=2):
    return Posicao(registro, chave, Decimal(valor))


def rel(codigos=(X,), valor="1.0", emissora=A[0]):
    return LinhaRelatorio(9, 10, "Fictício", emissora, codigos, Decimal(valor))


def classe(chave=A, codigo=X, tipo="CRI", certificado="FICTICIO"):
    return Classe(tipo, codigo, chave, certificado, 1, 2, 3)


class AuditoriaMcciTeste(unittest.TestCase):
    def test_candidato_exige_chave_codigo_e_valor(self):
        rows, _ = associar([pos()], [rel()], [classe()])
        self.assertEqual(rows[0]["estado"], "CANDIDATO_REVISAO_HUMANA")
        self.assertEqual(rows[0]["codigo_candidato"], X)
        self.assertEqual(rows[0]["valor_fii_reais"], Decimal("1000000"))

    def test_emissao_zero_ou_serie_errada_nao_cria_associacao_por_valor(self):
        for p in (pos((A[0], 0, 1)), pos(B)):
            result, _ = associar([p], [rel()], [classe()])
            self.assertIsNone(result[0]["codigo_candidato"])

    def test_colisao_cri_cra_e_duplicata_de_registro(self):
        for classe_extra in (classe(codigo=Y), classe(codigo="CRA02600001", tipo="CRA"), classe()):
            result, relatorio = associar([pos()], [rel()], [classe(), classe_extra])
            self.assertIsNone(result[0]["codigo_candidato"])
            self.assertEqual(result[0]["estado"], "COLISAO_CRI_CRA")
            self.assertEqual(relatorio[0]["estado"], "NAO_ASSOCIADO")

    def test_valor_divergente_emissor_divergente_codigo_repetido_e_posicao_repetida(self):
        for ps, ls, cs in [
            ([pos()], [rel(valor="1.1")], [classe()]),
            ([pos()], [rel(emissora="00000000000000")], [classe()]),
            ([pos()], [rel(), rel()], [classe()]),
            ([pos(), pos(registro=3)], [rel()], [classe()]),
            ([pos()], [rel()], [classe(), classe(B)]),
            ([pos()], [rel()], [classe(certificado="")]),
        ]:
            result, _ = associar(ps, ls, cs)
            self.assertTrue(all(r["codigo_candidato"] is None for r in result))

    def test_grupo_multicodigo_so_candidato_se_completo_e_soma_confere(self):
        ps = [pos(valor="1000000"), pos(B, "2000000", 3)]
        cs = [classe(), classe(B, Y)]
        rows, _ = associar(ps, [rel((X, Y), "3.0")], cs)
        self.assertEqual([r["codigo_candidato"] for r in rows], [X, Y])
        for poss, linha, classes in [
            (ps[:1], rel((X, Y), "3.0"), cs),
            (ps, rel((X, Y), "2.9"), cs),
            (ps, rel((X, Y), "3.0"), cs + [classe(B, "CRA02600001", "CRA")]),
        ]:
            result, _ = associar(poss, [linha], classes)
            self.assertTrue(all(r["codigo_candidato"] is None for r in result))

    def test_registro_de_versao_vigente_mes_exato(self):
        with tempfile.TemporaryDirectory() as d:
            p = Path(d) / "cri.zip"
            with zipfile.ZipFile(p, "w") as z:
                z.writestr("inf_mensal_cri_geral_2026.csv",
                           "CNPJ_Emissora;Codigo_Identificacao_Certificado;Data_Referencia;Versao;Numero_Emissao\n"
                           f"{A[0]};AAA;2026-08-01;4;8\n"
                           f"{A[0]};AAA;2026-09-01;1;9\n"
                           f"{A[0]};AAA;2026-09-01;2;7\n")
                z.writestr("inf_mensal_cri_classe_2026.csv",
                           "CNPJ_Emissora;Codigo_Identificacao_Certificado;Data_Referencia;Versao;Numero_Serie;Codigo_CETIP\n"
                           f"{A[0]};AAA;2026-08-01;4;1;{Y}\n"
                           f"{A[0]};AAA;2026-09-01;1;1;{Y}\n"
                           f"{A[0]};AAA;2026-09-01;2;1;{X}\n")
            self.assertEqual(registro(p, "cri"), [Classe("CRI", X, A, "AAA", 2, 4, 4)])

    @unittest.skipUnless(all(os.environ.get("MCCI_AUDIT_" + f) for f in ("FII", "CRI", "CRA", "PDF")),
                         "Arquivos oficiais da amostra MCCI não fornecidos")
    def test_amostra_oficial_sem_publicacao(self):
        result = auditar(*(Path(os.environ["MCCI_AUDIT_" + f]) for f in ("FII", "CRI", "CRA", "PDF")))
        self.assertEqual(result["status"], "AUDITORIA_CANDIDATOS_NAO_PUBLICADOS")
        self.assertFalse(result["metadados_relatorio"]["referencia_fnet_coincidente"])
        self.assertEqual(result["metadados_relatorio"]["referencia_fnet"], "2026-10-28")
        self.assertEqual(result["contagem"], {"CANDIDATO_REVISAO_HUMANA": 14, "CHAVE_FII_INCOMPLETA": 6,
                                            "SEM_CORROBORACAO_RELATORIO": 1, "COLISAO_CRI_CRA": 7})
        self.assertEqual(result["total_cri_cra_fii_reais"], Decimal("1268164768.73"))
        self.assertEqual(result["valores_fii_reais"]["CANDIDATO_REVISAO_HUMANA"], Decimal("670552054.23"))
        ps = {p["registro_fii"]: p for p in result["posicoes"]}
        self.assertEqual((ps[5082]["codigo_candidato"], ps[5034]["codigo_candidato"]), ("23L1538459", "25A1296532"))
        self.assertIsNone(ps[5067]["codigo_candidato"])
        self.assertEqual({c["tipo"] for c in ps[5067]["registros_chave"]}, {"CRI", "CRA"})
        self.assertIsNone(ps[5040]["codigo_candidato"])
        self.assertIsNone(ps[5054]["codigo_candidato"])
