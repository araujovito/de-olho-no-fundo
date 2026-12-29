import json
import os
from pathlib import Path
import signal
import subprocess
import sys
import tempfile
import time
import unittest
from datetime import datetime, timedelta, timezone

SCRIPT = Path(__file__).with_name("executar_ciclo_coleta.py").resolve()
PREVISTO = "2026-01-01T00:00:00Z"


class CicloLocalTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.base = Path(self.temp.name)
        self.estado = self.base / "estado"

    def comando(self, acao, previsto=PREVISTO):
        return [sys.executable, str(SCRIPT), acao, "--estado-dir", str(self.estado),
                "--previsto-em", previsto]

    def executar(self, codigo, timeout=2, previsto=PREVISTO):
        return self.comando("executar", previsto) + [
            "--timeout-segundos", str(timeout), "--graca-termino-segundos", "1",
            "--", sys.executable, "-c", codigo]

    def monitorar(self, agora=None, previsto=PREVISTO):
        args = self.comando("monitorar", previsto) + ["--tolerancia-segundos", "2"]
        if agora:
            args += ["--agora", agora]
        return self.resultado(args)

    def resultado(self, args):
        p = subprocess.run(args, capture_output=True, text=True, timeout=8)
        return p.returncode, json.loads(p.stdout), p.stderr

    def esperar(self, predicado, limite=3):
        fim = time.monotonic() + limite
        while time.monotonic() < fim:
            if predicado():
                return
            time.sleep(0.03)
        self.fail("Condição não observada dentro do prazo de teste")

    def status(self):
        return json.loads((self.estado / "status.json").read_text())

    def rodando(self, codigo, timeout=5):
        p = subprocess.Popen(self.executar(codigo, timeout), stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
        def limpar():
            if p.poll() is None:
                p.terminate()
            p.communicate(timeout=5)
        self.addCleanup(limpar)
        return p

    def test_monitor_independente_antes_e_depois_da_janela_e_sem_criar_diretorio(self):
        codigo, relatorio, _ = self.monitorar("2026-01-01T00:00:01Z")
        self.assertEqual((codigo, relatorio["estado"]), (0, "AGUARDANDO_INICIO"))
        codigo, relatorio, _ = self.monitorar("2026-01-01T00:00:02Z")
        self.assertEqual((codigo, relatorio["estado"]), (1, "SEM_INICIO"))
        self.assertFalse(self.estado.exists())

    def test_sucesso_falha_preserva_sucesso_e_nao_vaza_dados(self):
        secret = "credencial-de-ensaio-XXX"
        codigo, relatorio, stderr = self.resultado(self.executar(f"import sys; print({secret!r}); print({secret!r}, file=sys.stderr)"))
        self.assertEqual((codigo, relatorio["estado"], stderr), (0, "SUCESSO_PROCESSO", ""))
        inicio = self.status()["ultima_tentativa"]
        self.assertTrue((self.estado / (inicio["id"] + ".inicio.json")).exists())
        self.assertTrue((self.estado / (inicio["id"] + ".fim.json")).exists())
        codigo, relatorio, _ = self.resultado(self.executar("raise SystemExit(9)"))
        self.assertEqual((codigo, relatorio["estado"]), (1, "FALHA_PROCESSO"))
        status = self.status()
        self.assertEqual(status["ultimo_sucesso"], inicio)
        self.assertEqual(status["ultima_tentativa"]["codigo_processo"], 9)
        for path in self.estado.glob("*.json"):
            self.assertNotIn(secret, path.read_text())
            self.assertEqual(path.stat().st_mode & 0o777, 0o600)
        codigo, relatorio, _ = self.monitorar()
        self.assertEqual((codigo, relatorio["estado"]), (1, "FALHA_PROCESSO"))
        self.assertEqual(relatorio["ultimo_sucesso"], inicio)
        codigo, relatorio, _ = self.monitorar(previsto="2026-01-02T00:00:00Z")
        self.assertEqual((codigo, relatorio["estado"]), (1, "SEM_INICIO"))

    def test_lock_rejeita_overlap_sem_tocar_estado_e_monitor_ve_execucao(self):
        marcador = self.base / "em-execucao"
        p = self.rodando(f"from pathlib import Path; import time; Path({str(marcador)!r}).touch(); time.sleep(2)")
        self.esperar(marcador.exists)
        ativo = self.status()
        codigo, relatorio, _ = self.resultado(self.executar("raise SystemExit(99)"))
        self.assertEqual((codigo, relatorio["estado"]), (75, "CONCORRENTE_RECUSADO"))
        self.assertEqual(self.status(), ativo)
        codigo, relatorio, _ = self.monitorar()
        self.assertEqual((codigo, relatorio["estado"], relatorio["lock_ocupado"]), (0, "EM_EXECUCAO", True))
        prazo = datetime.fromisoformat(ativo["ultima_tentativa"]["prazo"]) + timedelta(seconds=3)
        codigo, relatorio, _ = self.monitorar(prazo.isoformat())
        self.assertEqual((codigo, relatorio["estado"]), (1, "EXECUCAO_ACIMA_PRAZO"))
        p.communicate(timeout=5)
        self.assertEqual(p.returncode, 0)

    def test_timeout_mata_grupo_inclusive_filho_que_ignora_term(self):
        marcador = self.base / "filho-iniciou"
        indevido = self.base / "filho-sobreviveu"
        filho = ("import signal,time; from pathlib import Path;"
                 "signal.signal(signal.SIGTERM,signal.SIG_IGN);"
                 f"Path({str(marcador)!r}).touch();time.sleep(3);Path({str(indevido)!r}).touch()")
        codigo = ("import time,subprocess,sys,signal;"
                  "signal.signal(signal.SIGTERM,signal.SIG_IGN);"
                  f"subprocess.Popen([sys.executable,'-c',{filho!r}]);time.sleep(8)")
        comeco = time.monotonic()
        rc, relatorio, _ = self.resultado(self.executar(codigo, timeout=1))
        self.assertEqual((rc, relatorio["estado"]), (1, "TIMEOUT"))
        self.assertTrue(marcador.exists())
        self.assertLess(time.monotonic() - comeco, 5)
        time.sleep(1.3)
        self.assertFalse(indevido.exists())
        rc, relatorio, _ = self.resultado(self.executar("pass"))
        self.assertEqual((rc, relatorio["estado"]), (0, "SUCESSO_PROCESSO"))

    def test_sigterm_interrompe_executor_e_registra_conclusao(self):
        marcador = self.base / "filho-ativo"
        p = self.rodando(f"import signal,time; from pathlib import Path; signal.signal(signal.SIGTERM,signal.SIG_IGN); Path({str(marcador)!r}).touch(); time.sleep(10)")
        self.esperar(marcador.exists)
        p.terminate()
        stdout, stderr = p.communicate(timeout=5)
        self.assertEqual((p.returncode, json.loads(stdout)["estado"], stderr), (1, "INTERROMPIDO", ""))
        rc, relatorio, _ = self.monitorar()
        self.assertEqual((rc, relatorio["estado"], relatorio["lock_ocupado"]), (1, "INTERROMPIDO", False))
        self.assertIsNone(relatorio["ultimo_sucesso"])

    def test_sigkill_do_runner_monitor_detecta_crash_apos_filho_liberar_lock(self):
        marcador = self.base / "filho-ativo"
        p = self.rodando(f"from pathlib import Path; import time; Path({str(marcador)!r}).touch(); time.sleep(1.5)")
        self.esperar(marcador.exists)
        os.kill(p.pid, signal.SIGKILL)
        p.communicate(timeout=3)
        self.assertEqual(p.returncode, -signal.SIGKILL)
        rc, relatorio, _ = self.resultado(self.executar("pass"))
        self.assertEqual((rc, relatorio["estado"]), (75, "CONCORRENTE_RECUSADO"))
        def lock_livre():
            return not self.monitorar()[1]["lock_ocupado"]
        self.esperar(lock_livre)
        rc, relatorio, _ = self.monitorar()
        self.assertEqual((rc, relatorio["estado"]), (1, "EXECUCAO_SEM_CONCLUSAO"))
        self.assertIsNone(relatorio["ultimo_sucesso"])
        rc, relatorio, _ = self.resultado(self.executar("pass"))
        self.assertEqual((rc, relatorio["estado"]), (0, "SUCESSO_PROCESSO"))

    def test_recupera_conclusao_atomica_antes_da_atualizacao_status(self):
        rc, _, _ = self.resultado(self.executar("pass"))
        self.assertEqual(rc, 0)
        status = self.status()
        fim = status["ultima_tentativa"]
        # Simula a janela de crash entre fim.json e status.json.
        inicio = json.loads((self.estado / (fim["id"] + ".inicio.json")).read_text())
        (self.estado / "status.json").write_text(json.dumps({"versao": 1, "ultima_tentativa": inicio,
                                                            "ultimo_sucesso": None}))
        rc, relatorio, _ = self.monitorar()
        self.assertEqual((rc, relatorio["estado"]), (0, "SUCESSO_PROCESSO"))
        self.assertEqual(relatorio["ultimo_sucesso"], fim)
        rc, relatorio, _ = self.resultado(self.executar("raise SystemExit(7)"))
        self.assertEqual(rc, 1)
        self.assertEqual(self.status()["ultimo_sucesso"], fim)

    def rejeita_privacidade(self):
        for resultado in (self.monitorar(), self.resultado(self.executar("pass"))):
            self.assertEqual(resultado, (2, {"estado": "ERRO_OPERACIONAL"}, ""))

    def test_diretorio_publico_ou_symlink_recusado(self):
        for mode in (0o755, 0o777):
            self.estado.mkdir(mode=0o700)
            self.estado.chmod(mode)
            self.rejeita_privacidade()
            self.estado.rmdir()
        alvo = self.base / "alvo"
        alvo.mkdir(mode=0o700)
        self.estado.symlink_to(alvo, target_is_directory=True)
        self.rejeita_privacidade()
        self.assertEqual(list(alvo.iterdir()), [])

    def test_status_e_lock_nao_seguem_symlink_fifo_ou_hardlink_ou_permissao_publica(self):
        self.estado.mkdir(mode=0o700)
        alvo = self.base / "credencial"
        alvo.write_text("segredo sintético")
        alvo.chmod(0o600)
        for nome in ("status.json", "ciclo.lock"):
            path = self.estado / nome
            path.unlink(missing_ok=True)
            for tipo in ("symlink", "fifo", "hardlink", "publico"):
                with self.subTest(nome=nome, tipo=tipo):
                    if tipo == "symlink":
                        path.symlink_to(alvo)
                    elif tipo == "fifo":
                        os.mkfifo(path, mode=0o600)
                    elif tipo == "hardlink":
                        os.link(alvo, path)
                    else:
                        path.touch(mode=0o644)
                        path.chmod(0o644)
                    self.rejeita_privacidade()
                    self.assertEqual(alvo.read_text(), "segredo sintético")
                    path.unlink()

    def test_fim_anterior_ao_inicio_nao_pode_ser_sucesso(self):
        rc, _, _ = self.resultado(self.executar("pass"))
        self.assertEqual(rc, 0)
        status = self.status()
        status["ultima_tentativa"]["fim"] = "2026-01-01T00:00:00Z"
        (self.estado / "status.json").write_text(json.dumps(status))
        self.rejeita_privacidade()

    def test_falha_ao_criar_processo_e_estado_corrompido_sao_fechados(self):
        rc, relatorio, stderr = self.resultado(self.comando("executar") + [
            "--timeout-segundos", "1", "--", "/comando-inexistente-credencial"])
        self.assertEqual((rc, relatorio["estado"], stderr), (1, "FALHA_INICIO", ""))
        (self.estado / "status.json").write_text("invalido")
        rc, relatorio, _ = self.monitorar()
        self.assertEqual((rc, relatorio), (2, {"estado": "ERRO_OPERACIONAL"}))
        rc, relatorio, _ = self.resultado(self.executar("pass"))
        self.assertEqual((rc, relatorio), (2, {"estado": "ERRO_OPERACIONAL"}))
        self.assertEqual((self.estado / "status.json").read_text(), "invalido")


if __name__ == "__main__":
    unittest.main()
