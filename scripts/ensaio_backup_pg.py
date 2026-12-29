#!/usr/bin/env python3
"""Backup lógico e restauração não destrutiva de laboratório PostgreSQL local (opt-in)."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import time

FORMATO = 1
IDENT = re.compile(r"^[a-z_][a-z0-9_]{0,62}$")
SHA = re.compile(r"^[0-9a-f]{64}$")
RESTRICT = re.compile(rb"^\\(?:un)?restrict [a-zA-Z0-9]+\r?\n$")


class Falha(RuntimeError):
    pass


def sha256(path, normalizar=False):
    h = hashlib.sha256()
    with path.open("rb") as f:
        if normalizar:
            # pg_restore >= 16 atualizado usa guardas aleatórias do psql.
            # Nenhuma linha COPY ou outra parte do SQL é normalizada.
            em_copy = False
            for linha in f:
                if not em_copy and RESTRICT.fullmatch(linha):
                    continue
                h.update(linha)
                if linha.startswith(b"COPY ") and linha.rstrip().endswith(b"FROM stdin;"):
                    em_copy = True
                elif em_copy and linha.rstrip(b"\r\n") == b"\\.":
                    em_copy = False
        else:
            for bloco in iter(lambda: f.read(1024 * 1024), b""):
                h.update(bloco)
    return h.hexdigest()


class PgLocal:
    def __init__(self, port, user, bin_dir, timeout):
        self.port, self.user, self.bin_dir, self.timeout = port, user, bin_dir, timeout
        # Não herdar configuração de serviço, hostaddr, URL ou opções libpq.
        # O operador deve possuir acesso local previamente configurado.
        self.env = {k: v for k, v in os.environ.items() if not k.startswith("PG")}
        self.env.update(PGCONNECT_TIMEOUT="5", PGPASSFILE=os.devnull)

    def run(self, programa, argumentos, conectado=False, saida=None):
        exe = str(self.bin_dir / programa) if self.bin_dir else programa
        cli = [exe]
        if conectado:
            cli += ["-h", "127.0.0.1", "-p", str(self.port), "-U", self.user, "-w"]
        cli += [str(a) for a in argumentos]
        try:
            # Sem shell, sem imprimir argumentos, stderr ou conteúdo de dados.
            resultado = subprocess.run(
                cli, env=self.env, stdin=subprocess.DEVNULL,
                stdout=saida if saida is not None else subprocess.DEVNULL,
                stderr=subprocess.DEVNULL, timeout=self.timeout, check=False,
            )
        except (OSError, subprocess.TimeoutExpired) as exc:
            raise Falha(f"{programa} não concluiu ({type(exc).__name__})") from exc
        if resultado.returncode:
            raise Falha(f"{programa} retornou {resultado.returncode}; artefato/ensaio não certificado")

    def dump(self, db, arquivo):
        self.run("pg_dump", ["--format=custom", "--no-owner", "--no-privileges",
                            "--file", arquivo, "--dbname", db], conectado=True)

    def fingerprint(self, arquivo, workdir):
        # A comparação data-only conserva bytes, COPY, valores das sequências
        # e histórico Flyway. É conservadora: diferença de ordenação reprova.
        plano = workdir / "dados.sql"
        self.run("pg_restore", ["--data-only", "--no-owner", "--no-privileges",
                               "--file", plano, arquivo])
        resultado = sha256(plano, normalizar=True)
        plano.unlink()
        return resultado


def backup(pg, origem, pasta):
    pasta.mkdir(mode=0o700, parents=False, exist_ok=False)
    arquivo = pasta / "backup.dump"
    inicio = time.monotonic()
    pg.dump(origem, arquivo)
    with tempfile.TemporaryDirectory(prefix="validar-", dir=pasta) as tmp:
        workdir = Path(tmp)
        pg.run("pg_restore", ["--list", arquivo])
        dados = pg.fingerprint(arquivo, workdir)
    manifesto = {
        "formato": FORMATO, "arquivo": "backup.dump",
        "bytes": arquivo.stat().st_size, "sha256": sha256(arquivo),
        "sha256_dados_sql": dados,
    }
    # O manifesto é criado por último; sem ele o restore sempre recusa.
    with (pasta / "manifesto.json").open("x", encoding="utf-8") as f:
        json.dump(manifesto, f, indent=2)
        f.write("\n")
    print(f"Backup local verificado: formato custom, {manifesto['bytes']} bytes, "
          f"SHA-256 {manifesto['sha256']}, {time.monotonic() - inicio:.1f}s. "
          "Ainda não é prova de restauração.")


def manifesto_validado(pasta):
    arq = pasta / "manifesto.json"
    if not arq.is_file() or arq.is_symlink() or arq.stat().st_size > 4096:
        raise Falha("Manifesto ausente, inválido ou incompleto")
    try:
        m = json.loads(arq.read_text(encoding="utf-8"))
    except (OSError, ValueError) as exc:
        raise Falha("Manifesto inválido") from exc
    if (
        not isinstance(m, dict) or m.get("formato") != FORMATO
        or m.get("arquivo") != "backup.dump"
        or type(m.get("bytes")) is not int or m["bytes"] <= 0
        or not all(isinstance(m.get(k), str) and SHA.fullmatch(m[k])
                   for k in ("sha256", "sha256_dados_sql"))
    ):
        raise Falha("Manifesto inválido")
    return m


def restaurar(pg, pasta, destino):
    m = manifesto_validado(pasta)
    arquivo = pasta / "backup.dump"
    if arquivo.is_symlink() or not arquivo.is_file():
        raise Falha("Backup ausente ou inválido")
    inicio = time.monotonic()
    with tempfile.TemporaryDirectory(prefix="ensaio-pg-") as tmp:
        workdir = Path(tmp)
        copia = workdir / "backup.dump"
        # Usar cópia privada verificada, não reabrir o caminho compartilhado
        # depois de conferir o hash (troca acidental entre verificações).
        shutil.copyfile(arquivo, copia)
        if copia.stat().st_size != m["bytes"] or sha256(copia) != m["sha256"]:
            raise Falha("Backup divergente do manifesto; nenhum banco criado")
        pg.run("pg_restore", ["--list", copia])
        if pg.fingerprint(copia, workdir) != m["sha256_dados_sql"]:
            raise Falha("Conteúdo data-only divergente; nenhum banco criado")
        # createdb é a guarda atômica: não usar IF NOT EXISTS, DROP, --clean
        # ou --create. Se existir, encerra antes de pg_restore.
        pg.run("createdb", ["--maintenance-db=postgres", "--template=template0", destino],
               conectado=True)
        print("Banco novo de ensaio criado; será preservado, inclusive em caso de falha.", flush=True)
        pg.run("pg_restore", ["--exit-on-error", "--single-transaction",
                             "--no-owner", "--no-privileges", "--dbname", destino, copia],
               conectado=True)
        restaurado = workdir / "restaurado.dump"
        pg.dump(destino, restaurado)
        if pg.fingerprint(restaurado, workdir) != m["sha256_dados_sql"]:
            raise Falha("Dados restaurados não coincidem com o backup; não usar o banco")
    print(f"Ensaio local aprovado: novo banco, restore transacional, "
          f"fingerprint data-only idêntico, {time.monotonic() - inicio:.1f}s. "
          "Não valida Flyway, aplicação, segurança, RPO/RTO ou produção automaticamente.")


def identificador(s):
    if not IDENT.fullmatch(s):
        raise argparse.ArgumentTypeError("identificador PostgreSQL simples obrigatório")
    return s


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--porta", type=int, required=True)
    parser.add_argument("--usuario", type=identificador, required=True)
    parser.add_argument("--bin", type=Path, help="diretório de pg_dump, pg_restore e createdb locais")
    parser.add_argument("--timeout", type=int, default=300, help="limite por comando em segundos")
    sub = parser.add_subparsers(dest="acao", required=True)
    b = sub.add_parser("backup")
    b.add_argument("--origem", required=True, type=identificador)
    b.add_argument("--pasta", required=True, type=Path)
    r = sub.add_parser("restaurar")
    r.add_argument("--pasta", required=True, type=Path)
    r.add_argument("--destino", required=True, type=identificador)
    args = parser.parse_args()
    if not 1024 <= args.porta <= 65535 or not 1 <= args.timeout <= 1800:
        parser.error("porta local 1024–65535 e timeout 1–1800 segundos")
    if args.acao == "restaurar" and not args.destino.startswith("carteira_ensaio_"):
        parser.error("destino precisa começar com carteira_ensaio_")
    os.umask(0o077)
    pg = PgLocal(args.porta, args.usuario, args.bin, args.timeout)
    try:
        if args.acao == "backup":
            backup(pg, args.origem, args.pasta)
        else:
            restaurar(pg, args.pasta, args.destino)
    except (Falha, OSError) as exc:
        parser.exit(1, f"Ensaio recusado: {exc}\n")


if __name__ == "__main__":
    main()
