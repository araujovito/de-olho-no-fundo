import contextlib
import io
import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import monitorar_metricas as m


def leitura(inicio=100, **kw):
    return inicio, {("credito", k): (*v, float(v[1])) for k, v in kw.items()}


class MonitorMetricasTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.estado = Path(self.tmp.name) / "estado"
        self.con = m.abrir_estado(self.estado, True)
        self.addCleanup(self.con.close)

    def gravar(self, t, leitura, dias=30):
        m.gravar(self.con, t, leitura, dias)

    def avaliar(self, agora=2000, **kw):
        return m.avaliar(self.con, agora, 5, **kw)

    def test_protocolo_valida_universo_fechado_e_entrada(self):
        self.assertEqual(m.ler_protocolo("V1\t100\ncredito\t2xx\t3\t12.5\t7\n"),
                         (100, {("credito", "2xx"): (3, 12.5, 7)}))
        self.assertEqual(m.ler_protocolo("V1\t100\n"), (100, {}))
        for invalido in (
                "V1\t100\nCNPJ-123\t2xx\t3\t12.5\t7",
                "V1\t100\ncredito\t/rota\t3\t12.5\t7",
                "V1\t100\ncredito\t2xx\t3\tNaN\t7",
                "V1\t100\ncredito\t2xx\t-1\t12.5\t7",
                "V1\t100\ncredito\t2xx\t3\t12.5\t7\ncredito\t2xx\t3\t12.5\t7",
                "V1\t100\ncredito\t2xx\t9223372036854775808\t12.5\t7",
                "V1\t100\ncredito\t2xx\t1\t0\t0\tIP"):
            with self.subTest(invalido=invalido), self.assertRaises(ValueError):
                m.ler_protocolo(invalido)

    def test_delta_e_alertas_com_volume_minimo(self):
        self.gravar(1000, leitura(**{"2xx": (5, 40), "5xx": (2, 12)}))
        self.gravar(2000, leitura(**{"2xx": (8, 100), "5xx": (3, 16),
                                    "sobrecarga": (1, 1), "429": (1, 1)}))
        rel = self.avaliar(min_requisicoes=3, erro_pct=30, sobrecarga_pct=10, latencia_ms=10)
        self.assertEqual(rel["situacao"], "observado")
        resumo, = rel["familias"]
        self.assertEqual(resumo["requisicoes"], 6)
        self.assertAlmostEqual(resumo["erro_pct"], 100/3)
        self.assertEqual(resumo["latencia_media_2xx_ms"], 20)
        self.assertEqual({a["indicador"] for a in rel["alertas"]},
                         {"erro_pct", "sobrecarga_pct", "latencia_media_2xx_ms"})
        self.assertEqual(self.avaliar()["alertas"], [])
        self.assertEqual(self.avaliar(min_requisicoes=7, erro_pct=0)["alertas"], [])
        self.assertEqual(self.avaliar(min_requisicoes=4, latencia_ms=0)["alertas"], [])

    def test_reinicio_invalida_delta_mesmo_se_contagem_maior(self):
        self.gravar(1000, leitura(100, **{"2xx": (1, 1)}))
        self.gravar(2000, leitura(199, **{"2xx": (99, 99)}))
        self.assertEqual(self.avaliar()["situacao"], "reinicio")
        self.gravar(3000, leitura(199, **{"2xx": (102, 103)}))
        self.assertEqual(self.avaliar(3000)["familias"][0]["requisicoes"], 3)

    def test_reset_de_contador_e_serie_ausente(self):
        self.gravar(1000, leitura(**{"2xx": (12, 100)}))
        self.gravar(2000, leitura(**{"2xx": (11, 101)}))
        self.assertEqual(self.avaliar()["situacao"], "contador_reduzido")
        self.gravar(3000, leitura())
        self.assertEqual(self.avaliar(3000)["situacao"], "serie_ausente")

    def test_zero_trafego_nao_e_disponibilidade_100(self):
        self.assertEqual(self.avaliar()["situacao"], "sem_base")
        self.gravar(1000, leitura())
        self.assertEqual(self.avaliar()["situacao"], "sem_base")
        self.gravar(2000, leitura())
        rel = self.avaliar()
        self.assertEqual(rel["situacao"], "sem_trafego")
        self.assertFalse(rel["familias"])
        self.assertFalse(rel["alertas"])

    def test_lacuna_explicita_e_atraso_nunca_interpolados(self):
        self.gravar(1000, leitura())
        self.gravar(2000, None)
        self.assertEqual(self.avaliar()["situacao"], "coleta_indisponivel")
        self.gravar(3000, leitura(**{"2xx": (3, 3)}))
        self.assertEqual(self.avaliar(3000)["situacao"], "lacuna")
        self.assertEqual(self.avaliar(10000)["situacao"], "amostra_atrasada_ou_relogio")
        self.gravar(10000, leitura(**{"2xx": (8, 9)}))
        self.assertEqual(self.avaliar(10000)["situacao"], "lacuna")

    def test_retencao_exclui_series_por_cascata_e_relogio_nao_retrocede(self):
        self.gravar(1000, leitura(**{"2xx": (1, 1)}))
        self.gravar(86_402_000, leitura(**{"2xx": (3, 3)}), dias=1)
        self.assertEqual(self.con.execute("SELECT count(*) FROM amostra").fetchone(), (1,))
        self.assertEqual(self.con.execute("SELECT count(*) FROM serie").fetchone(), (1,))
        with self.assertRaises(ValueError):
            self.gravar(5000, None)
        self.assertEqual(self.con.execute("SELECT count(*) FROM amostra").fetchone(), (1,))

    def test_arquivo_e_diretorio_sao_privados_e_sem_symlink(self):
        self.assertEqual(self.estado.stat().st_mode & 0o777, 0o700)
        self.assertEqual((self.estado / "metricas.sqlite3").stat().st_mode & 0o777, 0o600)
        with self.assertRaises(ValueError):
            self.estado.chmod(0o755)
            m.abrir_estado(self.estado, False)
        self.estado.chmod(0o700)
        link = Path(self.tmp.name) / "atalho"
        link.symlink_to(self.estado, target_is_directory=True)
        with self.assertRaises(ValueError):
            m.abrir_estado(link, False)

    def test_entrypoint_falha_privada_e_avaliacao(self):
        with patch("monitorar_metricas.coletar_jmx", return_value=None), contextlib.redirect_stdout(io.StringIO()) as saida:
            self.assertEqual(m.main(["--estado", str(self.estado), "coletar", "--pid", "3"]), 1)
            self.assertEqual(json.loads(saida.getvalue()), {"coleta": "indisponivel"})
        with contextlib.redirect_stdout(io.StringIO()) as saida:
            self.assertEqual(m.main(["--estado", str(self.estado), "avaliar", "--max-intervalo-s", "60"]), 1)
            self.assertEqual(json.loads(saida.getvalue())["situacao"], "coleta_indisponivel")

    def test_entrypoint_avaliacao_nao_confunde_alerta_ou_falta_de_base_com_ok(self):
        args = ["--estado", str(self.estado), "avaliar", "--max-intervalo-s", "10"]
        self.gravar(1000, leitura())
        with patch("monitorar_metricas.agora_ms", return_value=2000), contextlib.redirect_stdout(io.StringIO()) as saida:
            self.assertEqual(m.main(args), 1)
            self.assertEqual(json.loads(saida.getvalue())["situacao"], "sem_base")
        self.gravar(2000, leitura(**{"5xx": (3, 12)}))
        with patch("monitorar_metricas.agora_ms", return_value=2000), contextlib.redirect_stdout(io.StringIO()) as saida:
            self.assertEqual(m.main(args), 0)
            self.assertEqual(json.loads(saida.getvalue())["situacao"], "observado")
        with patch("monitorar_metricas.agora_ms", return_value=2000), contextlib.redirect_stdout(io.StringIO()) as saida:
            self.assertEqual(m.main(args + ["--min-requisicoes", "1", "--erro-pct", "50"]), 1)
            self.assertTrue(json.loads(saida.getvalue())["alertas"])
        with patch("monitorar_metricas.agora_ms", return_value=15000), contextlib.redirect_stdout(io.StringIO()) as saida:
            self.assertEqual(m.main(args), 1)
            self.assertEqual(json.loads(saida.getvalue())["situacao"], "amostra_atrasada_ou_relogio")

    def test_falha_jmx_nao_persiste_conteudo_da_excecao(self):
        with patch("monitorar_metricas.subprocess.run", side_effect=OSError("segredo")):
            self.assertIsNone(m.coletar_jmx(9))


if __name__ == "__main__":
    unittest.main()
