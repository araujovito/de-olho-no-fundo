import unittest
from unittest.mock import patch

import qa_carga_fiis_papel as qa


class TestCargaLocal(unittest.TestCase):
    def test_recusa_endereco_externo_antes_de_requisitar(self):
        for endereco in ("https://example.com", "http://localhost:8080", "http://127.0.0.1:8080/fora"):
            with self.subTest(endereco=endereco), patch.object(qa, "requisitar") as requisitar:
                with self.assertRaises(ValueError):
                    qa.medir(endereco, 4, [1])
                requisitar.assert_not_called()

    def test_percentis_e_falhas_sao_reportados_separadamente(self):
        amostras = [("x", t, 10, None) for t in range(1, 21)] + [("x", 1000, 0, "http_503")]
        self.assertEqual(qa.resumo(amostras), {
            "tentativas": 21, "sucessos": 20, "falhas": {"http_503": 1},
            "p50_ms": 10.5, "p95_ms": 19, "bytes_sucesso": 200,
        })

    def test_distribuicao_e_quantidade_independentes_da_concorrencia(self):
        def simular(_, rota):
            return rota[0], 10, 12, None
        with patch.object(qa, "requisitar", side_effect=simular) as requisitar:
            resultado = qa.medir("http://127.0.0.1:8080", 4, [1, 4])
        self.assertEqual(requisitar.call_count, 2 * 6 + 2 * 4 * 6)
        for rodada in resultado["rodadas"]:
            self.assertEqual(rodada["total"]["tentativas"], 24)
            self.assertTrue(all(r["sucessos"] == 4 for r in rodada["rotas"].values()))

    def test_base_incompleta_interrompe_antes_da_carga(self):
        with patch.object(qa, "requisitar", return_value=("x", 2, 0, "http_404")):
            with self.assertRaisesRegex(RuntimeError, "Base incompleta"):
                qa.medir("http://127.0.0.1:8080", 4, [1])


if __name__ == "__main__":
    unittest.main()
