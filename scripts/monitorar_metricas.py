#!/usr/bin/env python3
"""Coleta local privada de contadores agregados do MBean operacional."""
import argparse
from contextlib import closing
import json
import math
import os
from pathlib import Path
import re
import sqlite3
import stat
import subprocess
import sys
import time

FAMILIAS = frozenset(("fundos-papel", "fundos-rura", "credito", "devedores", "companhias",
                      "fatores", "comparador", "alertas", "operacao", "outras"))
RESULTADOS = frozenset(("2xx", "3xx", "4xx", "429", "5xx", "503", "sobrecarga", "outro"))
MAX_SERIES = len(FAMILIAS) * len(RESULTADOS)
MAX_SAIDA = 16_384
MAX_INT = 2**63 - 1
CLIENTE = Path(__file__).with_name("LerMetricasJmx.java").resolve()


def agora_ms():
    return time.time_ns() // 1_000_000


def ler_protocolo(texto):
    """Rejeita antes de persistir: formato fixo, sem etiquetas arbitrárias."""
    if len(texto) > MAX_SAIDA:
        raise ValueError("Resposta JMX excessiva")
    linhas = texto.splitlines()
    if not linhas or len(linhas) > MAX_SERIES + 1:
        raise ValueError("Resposta JMX inválida")
    cab = linhas[0].split("\t")
    if len(cab) != 2 or cab[0] != "V1" or not re.fullmatch(r"[1-9][0-9]{0,18}", cab[1]):
        raise ValueError("Identidade da JVM inválida")
    inicio_jvm = int(cab[1])
    if inicio_jvm > MAX_INT:
        raise ValueError("Identidade da JVM inválida")
    series = {}
    for linha in linhas[1:]:
        campos = linha.split("\t")
        if len(campos) != 5:
            raise ValueError("Série inválida")
        familia, resultado, contagem, total, maximo = campos
        chave = familia, resultado
        if familia not in FAMILIAS or resultado not in RESULTADOS or chave in series:
            raise ValueError("Etiqueta inválida ou duplicada")
        if not re.fullmatch(r"(?:0|[1-9][0-9]{0,18})", contagem):
            raise ValueError("Contagem inválida")
        n, total, maximo = int(contagem), float(total), float(maximo)
        if (n > MAX_INT or not math.isfinite(total) or not math.isfinite(maximo)
                or total < 0 or maximo < 0):
            raise ValueError("Medição inválida")
        series[chave] = n, total, maximo
    return inicio_jvm, series


def privado(caminho, diretorio):
    info = caminho.lstat()
    esperado = stat.S_ISDIR if diretorio else stat.S_ISREG
    if not esperado(info.st_mode) or info.st_uid != os.geteuid() or info.st_mode & 0o077:
        raise ValueError("Estado deve ser privado, do usuário atual, e não pode ser link simbólico")


def abrir_estado(diretorio, criar):
    diretorio = Path(diretorio).absolute()
    if criar:
        diretorio.mkdir(mode=0o700, exist_ok=True)
    privado(diretorio, True)
    arquivo = diretorio / "metricas.sqlite3"
    if criar and not arquivo.exists():
        # O_EXCL não segue symlink, mesmo quando aponta para alvo inexistente.
        try:
            fd = os.open(arquivo, os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o600)
        except FileExistsError:
            pass
        else:
            os.close(fd)
    privado(arquivo, False)
    conexao = sqlite3.connect(arquivo, timeout=5)
    try:
        conexao.execute("PRAGMA foreign_keys=ON")
        if criar:
            conexao.executescript("""
                CREATE TABLE IF NOT EXISTS amostra (
                    instante INTEGER PRIMARY KEY,
                    inicio_jvm INTEGER,
                    estado TEXT NOT NULL CHECK (estado IN ('ok', 'indisponivel')),
                    CHECK ((estado = 'ok' AND inicio_jvm IS NOT NULL)
                        OR (estado = 'indisponivel' AND inicio_jvm IS NULL))
                );
                CREATE TABLE IF NOT EXISTS serie (
                    instante INTEGER REFERENCES amostra(instante) ON DELETE CASCADE,
                    familia TEXT NOT NULL,
                    resultado TEXT NOT NULL,
                    contagem INTEGER NOT NULL,
                    total_ms REAL NOT NULL,
                    max_ms REAL NOT NULL,
                    PRIMARY KEY (instante, familia, resultado)
                );
            """)
        else:
            conexao.execute("PRAGMA query_only=ON")
        return conexao
    except Exception:
        conexao.close()
        raise


def gravar(con, instante, leitura, retencao_dias):
    with con:
        con.execute("BEGIN IMMEDIATE")
        ultimo = con.execute("SELECT max(instante) FROM amostra").fetchone()[0]
        if ultimo is not None and instante <= ultimo:
            raise ValueError("Relógio ou ordem de coleta inválida; amostra não gravada")
        inicio, series = leitura if leitura is not None else (None, {})
        estado = "ok" if leitura is not None else "indisponivel"
        con.execute("INSERT INTO amostra VALUES (?, ?, ?)", (instante, inicio, estado))
        con.executemany("INSERT INTO serie VALUES (?, ?, ?, ?, ?, ?)",
                        ((instante, familia, resultado, *valores)
                         for (familia, resultado), valores in sorted(series.items())))
        con.execute("DELETE FROM amostra WHERE instante < ?",
                    (instante - retencao_dias * 86_400_000,))


def coletar_jmx(pid):
    try:
        proc = subprocess.run(["java", "--add-modules", "jdk.attach", str(CLIENTE), str(pid)],
                              stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, timeout=30, check=True)
        return ler_protocolo(proc.stdout.decode("ascii"))
    except (OSError, subprocess.SubprocessError, UnicodeError, ValueError, OverflowError):
        # Não armazenar stderr ou saída bruta da JVM.
        return None


def series_em(con, instante):
    return {(f, r): (n, total) for f, r, n, total in con.execute(
        "SELECT familia, resultado, contagem, total_ms FROM serie WHERE instante = ?", (instante,))}


def avaliar(con, agora, max_intervalo_s, min_requisicoes=None,
            erro_pct=None, sobrecarga_pct=None, latencia_ms=None):
    """Último intervalo consecutivo válido; sem extrapolação através de lacunas ou reinícios."""
    resultado = {"situacao": "sem_base", "familias": [], "alertas": []}
    amostras = con.execute(
        "SELECT instante, inicio_jvm, estado FROM amostra ORDER BY instante DESC LIMIT 2").fetchall()
    if not amostras:
        return resultado
    fim, inicio_jvm, estado = amostras[0]
    resultado["ultima_amostra_ms"] = fim
    if agora < fim or agora - fim > max_intervalo_s * 1000:
        resultado["situacao"] = "amostra_atrasada_ou_relogio"
        return resultado
    if estado != "ok":
        resultado["situacao"] = "coleta_indisponivel"
        return resultado
    if len(amostras) < 2:
        return resultado
    anterior, processo_anterior, estado_anterior = amostras[1]
    resultado["intervalo_segundos"] = (fim - anterior) / 1000
    if estado_anterior != "ok" or fim - anterior > max_intervalo_s * 1000:
        resultado["situacao"] = "lacuna"
        return resultado
    if inicio_jvm != processo_anterior:
        resultado["situacao"] = "reinicio"
        return resultado
    antes, depois = series_em(con, anterior), series_em(con, fim)
    if set(antes) - set(depois):
        resultado["situacao"] = "serie_ausente"
        return resultado
    deltas = {}
    for chave, (n, total) in depois.items():
        n0, total0 = antes.get(chave, (0, 0))
        if n < n0 or total < total0:
            resultado["situacao"] = "contador_reduzido"
            return resultado
        deltas[chave] = n - n0, total - total0
    resultado["situacao"] = "sem_trafego"
    for familia in sorted(FAMILIAS):
        def quantidade(r):
            return deltas.get((familia, r), (0, 0))[0]

        n = sum(quantidade(r) for r in RESULTADOS)
        if not n:
            continue
        resultado["situacao"] = "observado"
        success = quantidade("2xx")
        erros = sum(quantidade(r) for r in ("5xx", "503", "sobrecarga"))
        sobrecarga = quantidade("sobrecarga")
        dados = {"familia": familia, "requisicoes": n,
                 "vazao_por_s": n / resultado["intervalo_segundos"],
                 "erro_pct": 100 * erros / n,
                 "sobrecarga_pct": 100 * sobrecarga / n,
                 "429_pct": 100 * quantidade("429") / n,
                 "latencia_media_ms": sum(deltas.get((familia, r), (0, 0))[1] for r in RESULTADOS) / n,
                 "sucessos": success,
                 "latencia_media_2xx_ms": deltas.get((familia, "2xx"), (0, 0))[1] / success if success else None}
        resultado["familias"].append(dados)
        if min_requisicoes is None or n < min_requisicoes:
            continue
        for indicador, limite in (("erro_pct", erro_pct), ("sobrecarga_pct", sobrecarga_pct),
                                   ("latencia_media_2xx_ms", latencia_ms)):
            valor = dados[indicador]
            if limite is not None and valor is not None and valor > limite:
                if indicador == "latencia_media_2xx_ms" and success < min_requisicoes:
                    continue
                resultado["alertas"].append({"familia": familia, "indicador": indicador,
                                             "observado": valor, "limiar_configurado": limite})
    return resultado


def inteiro_entre(minimo, maximo):
    def validar(valor):
        n = int(valor)
        if not minimo <= n <= maximo:
            raise argparse.ArgumentTypeError("Valor fora do intervalo permitido")
        return n
    return validar


def decimal_entre(minimo, maximo):
    def validar(valor):
        n = float(valor)
        if not math.isfinite(n) or not minimo <= n <= maximo:
            raise argparse.ArgumentTypeError("Valor fora do intervalo permitido")
        return n
    return validar


def main(argv=None):
    os.umask(0o077)
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--estado", required=True, type=Path, help="Diretório local privado (0700)")
    sub = parser.add_subparsers(dest="acao", required=True)
    coleta = sub.add_parser("coletar")
    coleta.add_argument("--pid", type=inteiro_entre(1, 2**31 - 1), required=True)
    coleta.add_argument("--retencao-dias", type=inteiro_entre(1, 365), default=30)
    relatorio = sub.add_parser("avaliar")
    relatorio.add_argument("--max-intervalo-s", type=inteiro_entre(1, 86_400), required=True)
    relatorio.add_argument("--min-requisicoes", type=inteiro_entre(1, MAX_INT))
    relatorio.add_argument("--erro-pct", type=decimal_entre(0, 100))
    relatorio.add_argument("--sobrecarga-pct", type=decimal_entre(0, 100))
    relatorio.add_argument("--latencia-ms", type=decimal_entre(0, 86_400_000))
    args = parser.parse_args(argv)
    try:
        if args.acao == "coletar":
            with closing(abrir_estado(args.estado, True)) as con:
                leitura = coletar_jmx(args.pid)
                gravar(con, agora_ms(), leitura, args.retencao_dias)
            print(json.dumps({"coleta": "ok" if leitura is not None else "indisponivel"}))
            return 0 if leitura is not None else 1
        if any(v is not None for v in (args.erro_pct, args.sobrecarga_pct, args.latencia_ms)) and args.min_requisicoes is None:
            parser.error("Informe --min-requisicoes para habilitar limiares")
        with closing(abrir_estado(args.estado, False)) as con:
            with con:  # Leituras de amostras e séries compartilham um único snapshot SQLite.
                con.execute("BEGIN")
                resultado = avaliar(con, agora_ms(), args.max_intervalo_s, args.min_requisicoes,
                                    args.erro_pct, args.sobrecarga_pct, args.latencia_ms)
        print(json.dumps(resultado, ensure_ascii=False, allow_nan=False, sort_keys=True))
        # Sem base/continuidade também merece atenção; nunca equivale a saúde comprovada.
        return 0 if resultado["situacao"] in ("observado", "sem_trafego") and not resultado["alertas"] else 1
    except (OSError, ValueError, sqlite3.Error, OverflowError):
        print("Monitor indisponível; confira estado privado, permissões e relógio.", file=sys.stderr)
        return 2


if __name__ == "__main__":
    sys.exit(main())
