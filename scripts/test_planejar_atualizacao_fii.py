import hashlib
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
import zipfile

import planejar_atualizacao_fii as p

AVALIADO = "2027-01-01T03:00:00Z"  # Meia-noite em São Paulo
OLD = "2026-12-26T12:00:00Z"


class PlanejamentoTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.dir = Path(self.tmp.name)
        self.cat = self.dir / "catalogo.json"
        self.cat_ant = self.dir / "anterior.json"
        self.mf = self.dir / "manifestos.jsonl"
        self.conferencia = self.dir / "conferencia.json"
        self.arquivos = []
        self.manifestos = []
        for ano in (2022, 2023, 2024, 2025, 2026):
            for tipo in p.TIPOS:
                nome = f"inf_{tipo}_fii_{ano}.zip"
                self.zip(nome, "original")
                self.arquivos.append({"nome": nome, "modificado_em": OLD})
            self.manifestos.append(self.manifesto(ano))
        self.gravar()

    def zip(self, nome, conteudo):
        with zipfile.ZipFile(self.dir / nome, "w") as z:
            z.writestr(zipfile.ZipInfo("fixture.txt"), conteudo)
        return hashlib.sha256((self.dir / nome).read_bytes()).hexdigest()

    def manifesto(self, ano, id=None, resultado="APLICADA", recorte=False):
        detalhe = {"versao": 2, "dataAvaliacao": "2026-12-26"}
        for tipo in p.TIPOS:
            detalhe["fonte" + tipo.capitalize()] = {
                "sha256": hashlib.sha256((self.dir / f"inf_{tipo}_fii_{ano}.zip").read_bytes()).hexdigest()}
        if recorte:
            detalhe["recorte"] = {"mensal": [f"{ano}-09"], "trimestral": []}
        return {"id": id or ano, "ticker": "KNCR11", "cnpj_classe": "16706958000132",
                "ano": ano, "iniciado_em": OLD, "resultado": resultado, "detalhe": detalhe}

    def gravar(self, quando=AVALIADO):
        self.cat.write_text(json.dumps({"formato": 1, "verificado_em": quando, "arquivos": self.arquivos}))
        self.mf.write_text("\n".join(json.dumps(l) for l in self.manifestos))

    def rodar(self, quando=AVALIADO, anterior=False, conferencia=False):
        cmd = [sys.executable, str(Path(p.__file__)), "--catalogo", str(self.cat),
               "--manifestos", str(self.mf), "--dir", str(self.dir), "--ticker", "KNCR11",
               "--ano-inicial", "2022", "--avaliado-em", quando]
        if anterior:
            cmd += ["--catalogo-anterior", str(self.cat_ant)]
        if conferencia:
            cmd += ["--conferencia", str(self.conferencia)]
        return subprocess.run(cmd, capture_output=True, text=True)

    def plano(self, quando=AVALIADO, anterior=False, conferencia=False):
        res = self.rodar(quando, anterior, conferencia)
        self.assertEqual(0, res.returncode, res.stderr)
        d = json.loads(res.stdout)
        self.assertEqual("planejamento_offline_sem_execucao", d["modo"])
        return d, {r["ano"]: r for r in d["registros"]}

    def test_virada_sao_paulo_2027_e_2026_reavaliado(self):
        d, r = self.plano()
        self.assertEqual("2027-01", d["mes_avaliacao_sao_paulo"])
        self.assertEqual("AINDA_NAO_LISTADO_ANO_INICIADO", r[2027]["situacao"])
        self.assertFalse(r[2027]["fila_revisao"])
        self.assertEqual("REAVALIAR_COBERTURA_ANUAL_HASH_IGUAL", r[2026]["situacao"])
        self.assertIn("--fiis-papel.ano=2026", r[2026]["argumentos_cli_local"])
        self.assertEqual("2026-12-26", r[2026]["base_anual"]["data_avaliacao"])
        for ano in range(2022, 2026):
            self.assertEqual("HASH_IGUAL_NA_BASE_ANUAL", r[ano]["situacao"])
            self.assertIsNone(r[ano]["argumentos_cli_local"])

    def test_antes_da_meia_noite_no_brasil(self):
        quando = "2027-01-01T02:59:59Z"
        self.gravar(quando)
        d, r = self.plano(quando)
        self.assertEqual("2026-12", d["mes_avaliacao_sao_paulo"])
        self.assertNotIn(2027, r)
        self.assertEqual("HASH_IGUAL_NA_BASE_ANUAL", r[2026]["situacao"])

    def test_hash_historico_mudou_contrario_ao_mtime(self):
        self.zip("inf_trimestral_fii_2023.zip", "fixture diferente")
        _, r = self.plano()
        self.assertEqual(["trimestral"], r[2023]["hashes_diferentes_da_base"])
        self.assertEqual("REPROCESSAR_ANO_HASH_DIFERENTE", r[2023]["situacao"])
        self.assertIn("--fiis-papel.ano=2023", r[2023]["argumentos_cli_local"])
        self.assertFalse(any("competencia" in a for a in r[2023]["argumentos_cli_local"]))

    def test_mtime_diferente_nao_prova_retificacao(self):
        self.cat_ant.write_text(json.dumps({"formato": 1, "verificado_em": OLD,
                                            "arquivos": self.arquivos}))
        for a in self.arquivos:
            a["modificado_em"] = "2026-12-28T10:00:00Z"
        self.gravar()
        _, r = self.plano(anterior=True)
        self.assertTrue(r[2024]["arquivos"]["mensal"]["mtime_diferente_do_catalogo_anterior"])
        self.assertEqual("RECONFERIR_BYTES_APOS_CATALOGO", r[2024]["situacao"])
        self.assertFalse(r[2024]["fila_revisao"])
        self.assertEqual(["mensal", "trimestral"], r[2024]["periodicidades_a_reconferir"])
        self.assertEqual("2026-12-26", r[2024]["base_anual"]["data_avaliacao"])
        self.assertFalse(r[2024]["arquivos"]["mensal"]["bytes_conferidos_apos_catalogo"])

        # Confirmação explícita simulada de download da cópia após o catálogo,
        # com digest que corresponde aos bytes locais, não mtime do arquivo.
        confirmacoes = [{"nome": a["nome"], "origem": "DOWNLOAD_MANUAL",
                         "sha256": hashlib.sha256((self.dir / a["nome"]).read_bytes()).hexdigest(),
                         "conferido_em": AVALIADO} for a in self.arquivos]
        self.conferencia.write_text(json.dumps({"formato": 1, "catalogo_verificado_em": AVALIADO,
                                                "arquivos": confirmacoes}))
        _, r = self.plano(anterior=True, conferencia=True)
        self.assertEqual("HASH_IGUAL_NA_BASE_ANUAL", r[2024]["situacao"])
        self.assertFalse(r[2024]["fila_revisao"])
        self.assertTrue(r[2024]["arquivos"]["mensal"]["bytes_conferidos_apos_catalogo"])
        self.assertEqual([], r[2024]["periodicidades_a_reconferir"])
        self.assertEqual("2026-12-26", r[2024]["base_anual"]["data_avaliacao"])

        # Digest da confirmação não bate mais com a cópia: não liberar CLI.
        self.zip("inf_mensal_fii_2024.zip", "mudou depois da confirmação")
        _, r = self.plano(anterior=True, conferencia=True)
        self.assertEqual("RECONFERIR_BYTES_APOS_CATALOGO", r[2024]["situacao"])
        self.assertEqual(["mensal"], r[2024]["periodicidades_a_reconferir"])

        # Metadado anterior ao catálogo não é prova de conferência.
        confirmacoes[0]["conferido_em"] = OLD
        self.conferencia.write_text(json.dumps({"formato": 1, "catalogo_verificado_em": AVALIADO,
                                                "arquivos": confirmacoes}))
        self.assertEqual(2, self.rodar(anterior=True, conferencia=True).returncode)

    def test_mtime_e_digest_novos_confirmados_entram_na_fila_anual(self):
        self.cat_ant.write_text(json.dumps({"formato": 1, "verificado_em": OLD,
                                            "arquivos": self.arquivos}))
        nome = "inf_mensal_fii_2023.zip"
        for a in self.arquivos:
            if a["nome"] == nome:
                a["modificado_em"] = "2026-12-28T10:00:00Z"
        self.gravar()
        digest = self.zip(nome, "bytes novos")
        _, r = self.plano(anterior=True)
        self.assertEqual("RECONFERIR_BYTES_APOS_CATALOGO", r[2023]["situacao"])
        self.conferencia.write_text(json.dumps({"formato": 1, "catalogo_verificado_em": AVALIADO,
            "arquivos": [{"nome": nome, "origem": "DOWNLOAD_MANUAL", "sha256": digest,
                           "conferido_em": AVALIADO}]}))
        _, r = self.plano(anterior=True, conferencia=True)
        self.assertEqual("REPROCESSAR_ANO_HASH_DIFERENTE", r[2023]["situacao"])
        self.assertIn("--fiis-papel.ano=2023", r[2023]["argumentos_cli_local"])

    def test_arquivo_local_ausente_sem_importar_par_parcial(self):
        (self.dir / "inf_mensal_fii_2024.zip").unlink()
        _, r = self.plano()
        self.assertEqual("CONFERIR_BYTES_LOCAIS", r[2024]["situacao"])
        self.assertFalse(r[2024]["fila_revisao"])

    def test_catalogo_parcial_nao_importa_mesmo_com_arquivo_local(self):
        self.arquivos = [a for a in self.arquivos if a["nome"] != "inf_mensal_fii_2024.zip"]
        self.gravar()
        _, r = self.plano()
        self.assertEqual("PAR_NAO_LISTADO", r[2024]["situacao"])
        self.assertIsNone(r[2024]["arquivos"]["mensal"]["sha256_local"])

    def test_recorte_seletivo_nao_e_base_anual(self):
        self.manifestos = [m for m in self.manifestos if m["ano"] != 2022]
        self.manifestos.append(self.manifesto(2022, recorte=True))
        self.gravar()
        _, r = self.plano()
        self.assertEqual("CARGA_ANUAL_SEM_BASE_COMPARAVEL", r[2022]["situacao"])

    def test_falha_anual_posterior_nao_oculta_alerta(self):
        self.manifestos.append(self.manifesto(2022, id=9999, resultado="FALHA_GRAVACAO"))
        self.gravar()
        _, r = self.plano()
        self.assertEqual("REVISAR_FALHA_ANUAL_POSTERIOR", r[2022]["situacao"])
        self.assertEqual(2022, r[2022]["base_anual"]["id"])
        self.assertEqual(9999, r[2022]["ultima_tentativa_anual"]["id"])

    def test_classe_ausente_nao_e_aplicada(self):
        self.manifestos[0]["resultado"] = "CLASSE_AUSENTE"
        self.gravar()
        _, r = self.plano()
        self.assertEqual("HASH_IGUAL_CLASSE_AUSENTE", r[2022]["situacao"])

    def test_novo_ano_parcial_nao_e_falha_de_pagamento(self):
        nome = "inf_mensal_fii_2027.zip"
        self.arquivos.append({"nome": nome, "modificado_em": AVALIADO})
        self.zip(nome, "novo")
        self.gravar()
        _, r = self.plano()
        self.assertEqual("PAR_NAO_LISTADO", r[2027]["situacao"])

    def test_catalogo_duplicado_falha_sem_saida(self):
        self.arquivos.append(self.arquivos[0])
        self.gravar()
        res = self.rodar()
        self.assertEqual(2, res.returncode)
        self.assertEqual("", res.stdout)


if __name__ == "__main__":
    unittest.main()
