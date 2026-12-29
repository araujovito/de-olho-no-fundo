import hashlib
from email.message import Message
import io
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import time
import unittest
from urllib.error import HTTPError
import zipfile

import adquirir_zip_fii as a
import planejar_atualizacao_fii as p

ANO = 2022
NOMES = [f"inf_{tipo}_fii_{ANO}.zip" for tipo in p.TIPOS]


def bytes_zip(nome, extra=None):
    tipo = "mensal" if "mensal" in nome else "trimestral"
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", compression=zipfile.ZIP_STORED) as z:
        for e in ("geral", "complemento" if tipo == "mensal" else "ativo"):
            z.writestr(f"inf_{tipo}_fii_{e}_{ANO}.csv", b"dados-sinteticos")
        if extra:
            z.writestr(extra, b"x")
    return buf.getvalue()


class Resposta(io.BytesIO):
    status = 200
    def __init__(self, url, corpo, anunciado=None):
        super().__init__(corpo)
        self.url = url
        self.headers = Message()
        if anunciado is not None:
            self.headers["Content-Length"] = str(anunciado)
    def geturl(self):
        return self.url


class AquisicaoTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.dir = Path(self.tmp.name)
        self.fixtures = self.dir / "fixtures"
        self.fixtures.mkdir()
        self.saida = self.dir / "staging"
        self.cat = self.dir / "catalogo.json"
        self.cat_ant = self.dir / "anterior.json"
        self.catalogo = {"formato": 1, "verificado_em": "2022-12-30T12:00:00Z",
                         "arquivos": [{"nome": n, "modificado_em": "2022-12-30T12:00:00Z"} for n in NOMES]}
        self.cat.write_text(json.dumps(self.catalogo))
        for n in NOMES:
            (self.fixtures / n).write_bytes(bytes_zip(n))

    def cmd(self):
        return [sys.executable, str(Path(a.__file__)), "--catalogo", str(self.cat), "--ano", str(ANO),
                "--saida", str(self.saida), "--fixtures", str(self.fixtures)]

    def test_entrypoint_fixture_publica_par_e_nao_conferencia_remota(self):
        r = subprocess.run(self.cmd(), capture_output=True)
        self.assertEqual(0, r.returncode, r.stderr)
        m = json.loads((self.saida / "manifesto_aquisicao.json").read_text())
        self.assertEqual("fixture_local", m["modo"])
        self.assertFalse((self.saida / "conferencia.json").exists())
        for arquivo in m["arquivos"]:
            self.assertEqual("FIXTURE_LOCAL", arquivo["origem"])
            self.assertEqual(hashlib.sha256((self.saida / arquivo["nome"]).read_bytes()).hexdigest(),
                             arquivo["sha256"])
            self.assertTrue(arquivo["crc_validado"])
        r = subprocess.run(self.cmd(), capture_output=True)
        self.assertEqual(2, r.returncode)
        self.assertTrue((self.saida / "manifesto_aquisicao.json").exists())

    def test_entrypoint_fixture_truncado_nao_publica_parcial(self):
        (self.fixtures / NOMES[1]).write_bytes(bytes_zip(NOMES[1])[:-15])
        r = subprocess.run(self.cmd(), capture_output=True)
        self.assertEqual(2, r.returncode)
        self.assertFalse(self.saida.exists())
        self.assertFalse(list(self.dir.glob(".staging*")))

    def test_entrypoint_catalogo_parcial_nao_publica(self):
        self.catalogo["arquivos"].pop()
        self.cat.write_text(json.dumps(self.catalogo))
        r = subprocess.run(self.cmd(), capture_output=True)
        self.assertEqual(2, r.returncode)
        self.assertFalse(self.saida.exists())

    def test_https_injetado_retry_e_conferencia_consumida_pelo_planejador(self):
        urls, esperas = [], []
        def abrir(url, _):
            urls.append(url)
            if len(urls) == 1:
                h = Message()
                h["Retry-After"] = "3"
                raise HTTPError(url, 503, "offline", h, io.BytesIO())
            nome = url.rsplit("/", 1)[1]
            corpo = bytes_zip(nome)
            return Resposta(url, corpo, len(corpo))
        dados = a.adquirir(p.ler_catalogo(self.cat), [ANO], self.saida, abrir=abrir, dormir=esperas.append)
        self.assertEqual([
            "https://dados.cvm.gov.br/dados/FII/DOC/INF_MENSAL/DADOS/inf_mensal_fii_2022.zip",
            "https://dados.cvm.gov.br/dados/FII/DOC/INF_MENSAL/DADOS/inf_mensal_fii_2022.zip",
            "https://dados.cvm.gov.br/dados/FII/DOC/INF_TRIMESTRAL/DADOS/inf_trimestral_fii_2022.zip",
        ], urls)
        self.assertEqual([3], esperas)
        self.assertEqual([2, 1], [x["tentativas"] for x in dados["arquivos"]])
        conf = self.saida / "conferencia.json"
        self.assertEqual(set(NOMES), set(p.ler_conferencia(conf, p.ler_catalogo(self.cat)[0], a.agora())))
        antigo = dict(self.catalogo)
        antigo["arquivos"] = [{"nome": n, "modificado_em": "2022-12-29T12:00:00Z"} for n in NOMES]
        self.cat_ant.write_text(json.dumps(antigo))
        mf = self.dir / "manifestos.jsonl"
        mf.write_text("")
        cmd = [sys.executable, str(Path(p.__file__)), "--catalogo", str(self.cat), "--catalogo-anterior",
               str(self.cat_ant), "--manifestos", str(mf), "--conferencia", str(conf), "--dir", str(self.saida),
               "--ticker", "KNCR11", "--ano-inicial", str(ANO), "--avaliado-em", a.agora().isoformat()]
        res = subprocess.run(cmd, capture_output=True)
        self.assertEqual(0, res.returncode, res.stderr)
        registro = json.loads(res.stdout)["registros"][0]
        self.assertEqual("CARGA_ANUAL_SEM_BASE_COMPARAVEL", registro["situacao"])
        self.assertTrue(all(x["bytes_conferidos_apos_catalogo"] for x in registro["arquivos"].values()))
        # URL arbitrária não pode ser aceita como prova HTTPS.
        invalido = json.loads(conf.read_text())
        invalido["arquivos"][0]["url"] = "https://example.com/copia.zip"
        conf.write_text(json.dumps(invalido))
        self.assertEqual(2, subprocess.run(cmd, capture_output=True).returncode)

    def test_retries_limitados_e_definitivos(self):
        for status, quantidade in ((429, 3), (404, 1), (302, 1)):
            chamadas = []
            def abrir(url, _):
                chamadas.append(url)
                raise HTTPError(url, status, "offline", Message(), io.BytesIO())
            with self.assertRaises(a.Falha):
                a.baixar(NOMES[0], self.dir / "download", abrir=abrir, dormir=lambda _: None)
            self.assertEqual(quantidade, len(chamadas))

    def test_retry_after_excessivo_nao_insiste(self):
        chamadas = []
        def abrir(url, _):
            chamadas.append(url)
            h = Message()
            h["Retry-After"] = "120"
            raise HTTPError(url, 429, "offline", h, io.BytesIO())
        with self.assertRaisesRegex(a.Falha, "RETRY_AFTER_ACIMA"):
            a.baixar(NOMES[0], self.dir / "download", abrir=abrir, dormir=lambda _: self.fail("sleep"))
        self.assertEqual(1, len(chamadas))

    def test_size_e_corpo_incompleto(self):
        for anunciado in (a.LIMITE_ZIP + 1, 100):
            def abrir(url, _):
                return Resposta(url, b"x", anunciado)
            with self.assertRaises(a.Falha):
                a.baixar(NOMES[0], self.dir / "download", abrir=abrir)
        with self.assertRaises(a.Falha):
            a.copiar_limitado(io.BytesIO(b"x" * (a.LIMITE_ZIP + 1)), self.dir / "download")

    def test_redirect_arbitrario_rejeitado(self):
        self.assertIsNone(a.SemRedirect().redirect_request(None, None, 302, "", {}, "http://example.com"))
        with self.assertRaisesRegex(a.Falha, "URL_FINAL"):
            a.baixar(NOMES[0], self.dir / "download",
                     abrir=lambda url, _: Resposta("https://example.com", b"x"))

    def test_zip_traversal_crc_e_expansao(self):
        path = self.dir / "arquivo"
        path.write_bytes(bytes_zip(NOMES[0], "../arquivo.csv"))
        with self.assertRaises(a.Falha):
            a.validar_zip(path, NOMES[0])
        path.write_bytes(bytes_zip(NOMES[0]).replace(b"dados-sinteticos", b"corpo-incorreto!", 1))
        with self.assertRaises(a.Falha):
            a.validar_zip(path, NOMES[0])
        path.write_bytes(bytes_zip(NOMES[0]))
        from unittest.mock import patch
        with patch.object(a, "LIMITE_EXPANDIDO", 1), self.assertRaises(a.Falha):
            a.validar_zip(path, NOMES[0])

    def test_timeout_de_parede_limpa_staging(self):
        def abrir(url, _):
            if url.endswith(NOMES[1]):
                time.sleep(0.5)
            return Resposta(url, bytes_zip(url.rsplit("/", 1)[1]))
        with self.assertRaises(a.PrazoRodada):
            with a.limite_rodada(0.05):
                a.adquirir(p.ler_catalogo(self.cat), [ANO], self.saida, abrir=abrir)
        self.assertFalse(self.saida.exists())
        self.assertFalse(list(self.dir.glob(".staging*")))

    def test_lock_existente_nao_publica(self):
        (self.dir / ".staging.lock").mkdir()
        with self.assertRaisesRegex(a.Falha, "STAGING_EM_USO"):
            a.adquirir(p.ler_catalogo(self.cat), [ANO], self.saida, fixtures=self.fixtures)
        self.assertFalse(self.saida.exists())
        self.assertTrue((self.dir / ".staging.lock").exists())


if __name__ == "__main__":
    unittest.main()
