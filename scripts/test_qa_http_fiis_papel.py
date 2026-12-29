from decimal import Decimal
import unittest

from qa_http_fiis_papel import Api, comparar_respostas, hash_resposta


class RecuperacaoHttp(unittest.TestCase):
    def test_ordem_chaves_mas_nao_ordem_lista_ou_precisao(self):
        a = {"a": Decimal("1234567890.0000000001"), "b": [1, 2]}
        b = {"b": [1, 2], "a": Decimal("1234567890.0000000001")}
        self.assertEqual(hash_resposta(a), hash_resposta(b))
        self.assertNotEqual(hash_resposta(a), hash_resposta({**a, "b": [2, 1]}))
        self.assertNotEqual(hash_resposta(a), hash_resposta({**a, "a": Decimal("1234567890.0000000002")}))
        self.assertNotEqual(hash_resposta(a), hash_resposta({**a, "a": str(a["a"])}))

    def test_comparacao_reprova_ausencia_e_conteudo_divergente(self):
        comparar_respostas({"a": "x"}, {"a": "x"})
        for a, b in ((None, {}), ({}, {}), ({"a": "x"}, {"b": "x"}), ({"a": "x"}, {"a": "y"})):
            with self.subTest(a=a, b=b), self.assertRaises(ValueError):
                comparar_respostas(a, b)

    def test_status_e_repeticao_tambem_comparados(self):
        api = Api("http://127.0.0.1:12345", True)
        api.registrar("/teste", 404, None)
        api.registrar("/teste", 404, None)
        with self.assertRaises(ValueError):
            api.registrar("/teste", 200, None)
        self.assertIsNone(Api("http://127.0.0.1:12345").fingerprints)

if __name__ == "__main__":
    unittest.main()
