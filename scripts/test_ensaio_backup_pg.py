import importlib.util
import json
import os
from pathlib import Path
import socket
import subprocess
import sys
import tempfile
import unittest

SCRIPT = Path(__file__).with_name("ensaio_backup_pg.py")
spec = importlib.util.spec_from_file_location("ensaio_backup_pg", SCRIPT)
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)


class Fingerprint(unittest.TestCase):
    def test_nao_normaliza_dados_copy(self):
        with tempfile.TemporaryDirectory() as d:
            p = Path(d) / "dados.sql"
            p.write_bytes(b"\\restrict AA\nCOPY x FROM stdin;\n\\restrict XX\n\\.\n\\unrestrict AA\n")
            a = mod.sha256(p, normalizar=True)
            p.write_bytes(b"\\restrict BB\nCOPY x FROM stdin;\n\\restrict XX\n\\.\n\\unrestrict BB\n")
            self.assertEqual(mod.sha256(p, normalizar=True), a)
            p.write_bytes(b"\\restrict BB\nCOPY x FROM stdin;\n\\restrict YY\n\\.\n\\unrestrict BB\n")
            self.assertNotEqual(mod.sha256(p, normalizar=True), a)

    def test_manifesto_incompleto_recusado(self):
        with tempfile.TemporaryDirectory() as d:
            p = Path(d)
            with self.assertRaises(mod.Falha):
                mod.manifesto_validado(p)
            (p / "manifesto.json").write_text(json.dumps({"formato": 1}))
            with self.assertRaises(mod.Falha):
                mod.manifesto_validado(p)


SERVER_BIN = os.getenv("CARTEIRA_TEST_PG_SERVER_BIN")
CLIENT_BIN = os.getenv("CARTEIRA_TEST_PG_CLIENT_BIN")


@unittest.skipUnless(SERVER_BIN and CLIENT_BIN, "PostgreSQL descartável opt-in com binários locais")
class EnsaioReal(unittest.TestCase):
    def test_cli_backup_restore_colisao_adulteracao(self):
        # Não usa PostgreSQL existente: inicializa cluster próprio.
        with tempfile.TemporaryDirectory(prefix="teste-ensaio-pg-") as tmp:
            base = Path(tmp)
            cluster = base / "pg"
            with socket.socket() as s:
                s.bind(("127.0.0.1", 0))
                porta = s.getsockname()[1]
            env = {k: v for k, v in os.environ.items() if not k.startswith("PG")}

            def run(bin_dir, prog, *args, check=True):
                return subprocess.run([str(Path(bin_dir) / prog), *map(str, args)],
                                      env=env, check=check, capture_output=True, text=True, timeout=30)

            run(SERVER_BIN, "initdb", "-D", cluster, "-U", "testador", "--auth=trust", "--no-locale", "-E", "UTF8")
            started = False
            try:
                run(SERVER_BIN, "pg_ctl", "-D", cluster, "-l", base / "pg.log",
                    "-o", f"-p {porta} -h 127.0.0.1 -c unix_socket_directories=''", "-w", "start")
                started = True

                def sql(db, comando):
                    return run(CLIENT_BIN, "psql", "-X", "-h", "127.0.0.1", "-p", porta, "-U", "testador",
                               "-w", "-d", db, "-At", "-v", "ON_ERROR_STOP=1", "-c", comando).stdout.strip()

                sql("postgres", "CREATE DATABASE carteira_teste")
                sql("carteira_teste", "CREATE TABLE fonte(id bigint generated always as identity primary key, dados bytea);"
                    "INSERT INTO fonte(dados) VALUES (decode('abcd','hex')), (NULL);"
                    "CREATE TABLE revisao(id int primary key, fonte bigint references fonte);"
                    "INSERT INTO revisao VALUES(1,1);"
                    "CREATE TABLE flyway_schema_history(version text, checksum int);"
                    "INSERT INTO flyway_schema_history VALUES('36',42)")

                def cli(*args, code=0):
                    p = subprocess.run([sys.executable, str(SCRIPT), "--porta", str(porta), "--usuario",
                                        "testador", "--bin", CLIENT_BIN, *map(str, args)], env=env,
                                       check=False, capture_output=True, text=True, timeout=30)
                    self.assertEqual(p.returncode, code, p.stdout + p.stderr)
                    return p.stdout + p.stderr

                pasta = base / "backup"
                cli("backup", "--origem", "carteira_teste", "--pasta", pasta)
                self.assertEqual(pasta.stat().st_mode & 0o777, 0o700)
                cli("restaurar", "--pasta", pasta, "--destino", "carteira_ensaio_novo")
                esperado = sql("carteira_teste", "SELECT id,encode(dados,'hex') FROM fonte ORDER BY id")
                self.assertEqual(sql("carteira_ensaio_novo", "SELECT id,encode(dados,'hex') FROM fonte ORDER BY id"), esperado)
                self.assertEqual(sql("carteira_ensaio_novo", "SELECT version,checksum FROM flyway_schema_history"), "36|42")
                cli("restaurar", "--pasta", pasta, "--destino", "carteira_ensaio_novo", code=1)
                self.assertEqual(sql("carteira_ensaio_novo", "SELECT count(*) FROM fonte"), "2")
                with (pasta / "backup.dump").open("ab") as f:
                    f.write(b"X")
                cli("restaurar", "--pasta", pasta, "--destino", "carteira_ensaio_corrompido", code=1)
                self.assertEqual(sql("postgres", "SELECT count(*) FROM pg_database WHERE datname='carteira_ensaio_corrompido'"), "0")
                cli("restaurar", "--pasta", pasta, "--destino", "carteira_teste", code=2)
                self.assertEqual(sql("carteira_teste", "SELECT count(*) FROM fonte"), "2")
            finally:
                if started:
                    run(SERVER_BIN, "pg_ctl", "-D", cluster, "-m", "fast", "-w", "stop")


if __name__ == "__main__":
    unittest.main()
