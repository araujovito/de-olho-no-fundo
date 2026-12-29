#!/usr/bin/env python3
"""Carga HTTP GET limitada, somente loopback, para base CVM congelada de homologação.

Carga fechada: cada cliente espera o retorno antes do próximo GET. Mede a latência
vista pelo cliente, não taxa de chegada aberta, rede externa, Next.js ou AWS.
"""
import argparse
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
import json
from math import ceil
from statistics import median
from time import perf_counter
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import build_opener, ProxyHandler

from qa_http_fiis_papel import DATA, RAIZ, TICKERS, V1, SemRedirect, origem_local

MAX_BYTES = 16 * 1024 * 1024
# Mesma distribuição de consultas para todas as rodadas; inclui endpoints de
# tamanho diferentes e comparação agregada. Sem parâmetros fornecidos externamente.
ROTAS = (
    ("catalogo", RAIZ, {}, lambda d: isinstance(d, list) and len(d) == 9
     and {f["ticker"] for f in d} == set(TICKERS)),
    ("comparador-9", f"{V1}/comparacao-carteira",
     {"tickers": ",".join(TICKERS), "dataReferencia": DATA},
     lambda d: d["dataReferencia"] == DATA and d["fundosComparaveis"] == 9
     and len(d["fundos"]) == 9 and d["comparacaoDisponivel"]),
    ("comparador-4", f"{V1}/comparacao-carteira",
     {"tickers": "KNCR11,KNSC11,MXRF11,HCTR11", "dataReferencia": DATA},
     lambda d: d["dataReferencia"] == DATA and d["fundosComparaveis"] == 4
     and len(d["fundos"]) == 4 and d["comparacaoDisponivel"]),
    ("radar-kncr", f"{RAIZ}/KNCR11/radar-credito", {"dataReferencia": DATA},
     lambda d: d["ticker"] == "KNCR11" and d["fonteFii"]["dataReferencia"] == DATA
     and d["cobertura"]["posicoesCriCra"] == 153 and len(d["posicoes"]) == 153),
    ("radar-recr-paginado", f"{RAIZ}/RECR11/radar-credito",
     {"dataReferencia": DATA, "pagina": 1, "tamanhoPagina": 50},
     lambda d: d["ticker"] == "RECR11" and d["fonteFii"]["dataReferencia"] == DATA
     and d["cobertura"]["posicoesCriCra"] >= 50 and len(d["posicoes"]) == 50),
    ("carteira-pcip", f"{V1}/PCIP11/carteira",
     {"dataReferencia": DATA, "pagina": 0, "tamanho": 50},
     lambda d: d["ticker"] == "PCIP11" and d["informe"]["dataReferencia"] == DATA
     and len(d["ativos"]["itens"]) == 50 and d["ativos"]["totalItens"] >= 50),
)


def requisitar(base, rota):
    nome, caminho, params, validar = rota
    inicio = perf_counter()
    tamanho = 0
    erro = None
    try:
        opener = build_opener(ProxyHandler({}), SemRedirect())
        with opener.open(base + caminho + ("?" + urlencode(params) if params else ""), timeout=20) as res:
            if res.status != 200:
                raise ValueError("status inesperado")
            corpo = res.read(MAX_BYTES + 1)
            tamanho = len(corpo)
            if tamanho > MAX_BYTES:
                erro = "corpo_acima_limite"
            elif not validar(json.loads(corpo)):
                erro = "contrato_ou_recorte_divergente"
    except HTTPError as exc:
        erro = f"http_{exc.code}"
    except Exception as exc:
        erro = type(exc).__name__
    return nome, (perf_counter() - inicio) * 1000, tamanho, erro


def resumo(amostras):
    tempos = sorted(t for _, t, _, e in amostras if e is None)
    return {"tentativas": len(amostras), "sucessos": len(tempos),
            "falhas": dict(Counter(e for _, _, _, e in amostras if e)),
            "p50_ms": round(median(tempos), 2) if tempos else None,
            "p95_ms": round(tempos[ceil(0.95 * len(tempos)) - 1], 2) if tempos else None,
            "bytes_sucesso": sum(b for _, _, b, e in amostras if e is None)}


def rodada(base, clientes, repeticoes):
    # Uma tarefa por cliente; evita abrir tantas conexões simultâneas quanto GETs totais.
    rotas = ROTAS * repeticoes
    def cliente(indice):
        return [requisitar(base, rota) for rota in rotas[indice::clientes]]
    inicio = perf_counter()
    with ThreadPoolExecutor(max_workers=clientes) as executor:
        resultados = [r for parte in executor.map(cliente, range(clientes)) for r in parte]
    duracao = perf_counter() - inicio
    total = resumo(resultados)
    return {"clientes": clientes, "segundos": round(duracao, 3),
            "sucessos_por_segundo": round(total["sucessos"] / duracao, 2),
            "total": total, "rotas": {nome: resumo([r for r in resultados if r[0] == nome])
                                     for nome, *_ in ROTAS}}


def medir(api, repeticoes, clientes):
    base = origem_local(api)
    # Aquecimento com todos os recortes e verificação do conteúdo: não mede 404
    # ou fallback vazio como se fosse uma carteira carregada.
    aquecimento = [requisitar(base, r) for r in ROTAS * 2]
    if any(r[3] for r in aquecimento):
        raise RuntimeError(f"Base incompleta ou contrato divergente: {resumo(aquecimento)}")
    return {"recorte": DATA, "modelo": "clientes fechados (loopback)",
            "amostras_por_rota_por_rodada": repeticoes,
            "rodadas": [rodada(base, c, repeticoes) for c in clientes]}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--api", required=True)
    parser.add_argument("--repeticoes", type=int, default=16, choices=range(4, 41))
    parser.add_argument("--clientes", type=int, nargs="+", default=[1, 4, 8], choices=range(1, 13))
    args = parser.parse_args()
    if len(args.clientes) > 4 or len(set(args.clientes)) != len(args.clientes):
        parser.error("No máximo quatro níveis distintos de concorrência")
    dados = medir(args.api, args.repeticoes, args.clientes)
    print(json.dumps(dados, indent=2, ensure_ascii=False))
    if any(r["total"]["falhas"] for r in dados["rodadas"]):
        raise SystemExit(1)
