import copy
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

from autorizar_release import Recusado, autorizar

REPO = "example/carteira"
SHA = "a" * 40
OUTRO = "b" * 40


def main(sha=SHA):
    return {"ref": "refs/heads/main", "object": {"type": "commit", "sha": sha}}


def run(**kwargs):
    r = {"id": 123, "run_number": 21, "run_attempt": 1, "head_sha": SHA, "head_branch": "main",
         "event": "push", "path": ".github/workflows/ci.yml", "status": "completed", "conclusion": "success",
         "head_repository": {"full_name": REPO}, "repository": {"full_name": REPO}}
    r.update(kwargs)
    return r


class ReleaseTest(unittest.TestCase):
    def verificar(self, runs=None, primeira=None, segunda=None, **kwargs):
        valores = dict(repo=REPO, evento="workflow_dispatch", ref="refs/heads/main", sha=SHA)
        valores.update(kwargs)
        runs = [run()] if runs is None else runs
        respostas = iter([main() if primeira is None else primeira,
                          {"total_count": len(runs), "workflow_runs": runs},
                          main() if segunda is None else segunda])
        chamadas = []

        def api(path):
            chamadas.append(path)
            return next(respostas)

        return autorizar(api, **valores), chamadas

    def test_manual_sha_main_ci_e_revalidacao(self):
        sha, chamadas = self.verificar()
        self.assertEqual(sha, SHA)
        self.assertEqual(chamadas[0], chamadas[-1])
        self.assertIn("actions/workflows/ci.yml/runs?branch=main", chamadas[1])
        self.assertIn("head_sha=" + SHA, chamadas[1])
        self.assertNotIn("status=success", chamadas[1])

    def test_auto_exige_opt_in_run_e_tentativa(self):
        auto = dict(evento="workflow_run", id_evento="123", tentativa="1")
        with self.assertRaises(Recusado):
            self.verificar(**auto)
        self.assertEqual(self.verificar(**auto, automatico="true")[0], SHA)
        for mudanca in ({"run_attempt": 2}, {"id": 124}):
            with self.assertRaises(Recusado):
                self.verificar([run(**mudanca)], **auto, automatico="true")

    def test_commit_lateral_stale_formato_ref_e_corrida(self):
        for kwargs in (
            {"primeira": main(OUTRO)}, {"segunda": main(OUTRO)}, {"sha": "a"},
            {"ref": "refs/heads/lateral"}, {"evento": "pull_request"}, {"repo": "bad/../repo"},
        ):
            with self.subTest(kwargs=kwargs), self.assertRaises(Recusado):
                self.verificar(**kwargs)

    def test_origem_ci_incorreta(self):
        for campos in (
            {"head_sha": OUTRO}, {"head_branch": "lateral"}, {"event": "pull_request"},
            {"path": ".github/workflows/outro.yml"}, {"head_repository": {"full_name": "fork/carteira"}},
            {"repository": {"full_name": "outro/projeto"}},
        ):
            with self.subTest(campos=campos), self.assertRaises(Recusado):
                self.verificar([run(**campos)])

    def test_ci_antiga_verde_nao_supera_falha_ou_pendencia(self):
        velha = run()
        for campos in (
            {"status": "completed", "conclusion": "failure"},
            {"status": "in_progress", "conclusion": None},
        ):
            mais_recente = run(id=150, run_number=22, **campos)
            with self.assertRaises(Recusado):
                self.verificar([velha, mais_recente])
        self.assertEqual(self.verificar([velha, run(id=150, run_number=22)])[0], SHA)

    def test_sem_ci_e_historico_incompleto(self):
        with self.assertRaises(Recusado):
            self.verificar([])
        respostas = iter([main(), {"total_count": 101, "workflow_runs": [run()]}])
        with self.assertRaises(Recusado):
            autorizar(lambda _: next(respostas), REPO, "workflow_dispatch", "refs/heads/main", SHA)

    def test_cli_com_gh_sintetico(self):
        # Entrypoint real, sem rede: substitui somente o binário gh por fixture.
        with tempfile.TemporaryDirectory() as tmp:
            gh = Path(tmp) / "gh"
            gh.write_text(
                "#!" + sys.executable + "\nimport json,sys\n"
                "if '/git/ref/' in sys.argv[2]:\n"
                " print(json.dumps(" + repr(main()) + "))\n"
                "else:\n print(json.dumps(" + repr({"total_count": 1, "workflow_runs": [run()]}) + "))\n"
            )
            gh.chmod(0o700)
            env = {**os.environ, "PATH": tmp + os.pathsep + os.environ["PATH"],
                   "GITHUB_REPOSITORY": REPO, "GITHUB_EVENT_NAME": "workflow_dispatch",
                   "GITHUB_REF": "refs/heads/main"}
            script = Path(__file__).with_name("autorizar_release.py")
            ok = subprocess.run([sys.executable, str(script), "--sha", SHA], env=env,
                                capture_output=True, text=True)
            self.assertEqual(ok.returncode, 0, ok.stderr)
            self.assertEqual(ok.stdout.strip(), SHA)
            erro = subprocess.run([sys.executable, str(script), "--sha", OUTRO], env=env,
                                  capture_output=True, text=True)
            self.assertNotEqual(erro.returncode, 0)
            self.assertEqual(erro.stdout, "")


if __name__ == "__main__":
    unittest.main()
