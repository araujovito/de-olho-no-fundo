import json
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
import unittest

import monitorar_coleta_fii as m

AGORA = m.instante("2026-12-29T12:00:00Z")


def registro(id, resultado="APLICADA", mes="2026-09", versoes=(1,), recorte=None, ticker="KNCR11",
             avaliacao="2026-10-01", inicio="2026-10-01T10:00:00Z", lacunas=()):
    detalhe = {"versao": 2, "dataAvaliacao": avaliacao,
               "fonteMensal": {"origem": "ZIP_LOCAL", "sha256": "a" * 64},
               "coberturaMensal": {"informes": [{"competencia": mes + "-01", "versao": v} for v in versoes],
                                     "lacunas": list(lacunas)}}
    if recorte is not None:
        detalhe["recorte"] = {"mensal": recorte, "trimestral": []}
    return m.validar({"id": id, "resultado": resultado, "ticker": ticker, "ano": 2026,
                      "cnpj_classe": "12345678901234", "iniciado_em": inicio, "detalhe": detalhe})


def report(linhas, ticker="KNCR11", periodo="mensal", mes="2026-09", limite=30):
    return m.relatorio(linhas, [ticker], mes, periodo, AGORA, limite)["registros"][0]


class MonitorTest(unittest.TestCase):
    def test_separar_falha_da_ultima_aplicacao(self):
        ok = registro(1)
        falha = registro(2, "FALHA_GRAVACAO", inicio="2026-12-12T10:00:00Z")
        falha["detalhe"]["conflitosMensais"] = [{"competencia": "2026-09-01", "versao": 1}]
        r = report([falha, ok])
        self.assertEqual(2, r["ultima_tentativa"]["id"])
        self.assertEqual(1, r["ultima_aplicacao_com_informe"]["id"])
        self.assertEqual(["FALHA_NA_ULTIMA_TENTATIVA", "APLICACAO_ACIMA_LIMITE_OPERACIONAL",
                          "CONFLITOS_REGISTRADOS_REQUEREM_TRIAGEM"], r["alertas"])

    def test_recorte_seletivo_nao_atualiza_outro_mes(self):
        ok = registro(1)
        outro = registro(2, recorte=["2026-11"], mes="2026-11", inicio="2026-12-29T10:00:00Z")
        r = report([ok, outro], limite=100)
        self.assertEqual(1, r["ultima_tentativa"]["id"])
        self.assertEqual([], r["alertas"])

    def test_ausencia_nao_e_aplicacao(self):
        ausente = registro(1, "CLASSE_AUSENTE", versoes=(), lacunas=["2026-09"])
        r = report([ausente])
        self.assertIsNone(r["ultima_aplicacao_com_informe"])
        self.assertIn("CLASSE_AUSENTE_NA_ULTIMA_TENTATIVA", r["alertas"])

    def test_lacuna_annual_aplicada_nao_atualiza_alvo(self):
        ok = registro(1)
        lacuna = registro(2, versoes=(), lacunas=["2026-09"], inicio="2026-12-28T10:00:00Z")
        r = report([ok, lacuna], limite=100)
        self.assertEqual(1, r["ultima_aplicacao_com_informe"]["id"])
        self.assertEqual(["LACUNA"], r["alertas"])

    def test_reutilizacao_e_conflito_historico_preservados(self):
        falha = registro(1, "FALHA_GRAVACAO")
        falha["detalhe"]["conflitosMensais"] = [{"competencia": "2026-09-01", "versao": 1}]
        ok = registro(2, versoes=(2,), inicio="2026-12-29T10:00:00Z")
        ok["detalhe"]["reutilizadoDe"] = 10
        r = report([ok, falha])
        self.assertEqual([2], r["ultima_aplicacao_com_informe"]["versoes"])
        self.assertEqual(10, r["ultima_aplicacao_com_informe"]["reutilizado_de"])
        self.assertEqual(["CONFLITOS_REGISTRADOS_REQUEREM_TRIAGEM"], r["alertas"])

    def test_sem_manifesto_e_sem_tentativa_futura(self):
        anterior = registro(1, "FALHA_COLETA", versoes=(), avaliacao="2026-09-20")
        futuro = registro(2, inicio="2027-01-01T10:00:00Z")
        for linhas in ([], [anterior, futuro]):
            self.assertEqual(["SEM_TENTATIVA", "SEM_APLICACAO_REGISTRADA_DO_RECORTE"],
                             report(linhas)["alertas"])

    def test_trimestral_isolado_e_conflito_legado(self):
        a = registro(1)
        a["detalhe"]["coberturaTrimestral"] = {"informes": [{"competencia": "2026-09-30", "versao": 2}],
                                               "lacunas": []}
        a["detalhe"]["conflitoTrimestral"] = {"dataReferencia": "2026-09-30", "versao": 1}
        r = report([a], periodo="trimestral", limite=100)
        self.assertEqual([2], r["ultima_aplicacao_com_informe"]["versoes"])
        self.assertEqual(["CONFLITOS_REGISTRADOS_REQUEREM_TRIAGEM"], r["alertas"])

    def test_identidade_ambigua_e_trimestre_invalido(self):
        a, b = registro(1), registro(2)
        b["cnpj_classe"] = "99999999999999"
        with self.assertRaises(ValueError):
            report([a, b])
        with self.assertRaises(ValueError):
            report([a], periodo="trimestral", mes="2026-08")

    def test_cli_codigos_sem_dados_e_json_invalido(self):
        with TemporaryDirectory() as tmp:
            arquivo = Path(tmp) / "manifestos.jsonl"
            cmd = [sys.executable, str(Path(m.__file__)), "--manifestos", str(arquivo),
                   "--ticker", "KNCR11", "--competencia", "2026-09", "--periodicidade",
                   "mensal", "--avaliado-em", AGORA.isoformat(), "--limite-dias", "100"]
            for dados, retorno in (("", 1), (json.dumps(registro(1)), 0), ("x", 2)):
                arquivo.write_text(dados)
                res = subprocess.run(cmd, capture_output=True)
                self.assertEqual(retorno, res.returncode, res.stderr)
                if retorno == 2:
                    self.assertEqual(b"", res.stdout)
                else:
                    self.assertEqual(1, json.loads(res.stdout)["formato"])

    def test_malformado_e_cobertura_contraditoria(self):
        a = registro(1, lacunas=["2026-09"])
        with self.assertRaises(ValueError):
            report([a])


if __name__ == "__main__":
    unittest.main()
