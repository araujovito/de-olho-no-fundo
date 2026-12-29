#!/usr/bin/env python3
"""QA somente leitura de API local, após carregar os ZIPs CVM 2016–2026 em PG descartável.

Amostra congelada: hashes em docs/etapa2-revisao-historico-fiis-2026-12-28.md.
Não usa aprovação sintética de conciliações/eventos. Não consulta internet.
"""
import argparse
from decimal import Decimal
import hashlib
import json
from math import ceil
import re
from collections import defaultdict
from time import perf_counter
from statistics import median
from urllib.error import HTTPError
from urllib.parse import urlencode, urlsplit
from urllib.request import build_opener, HTTPRedirectHandler, ProxyHandler

TICKERS = ("HCTR11", "IRIM11", "KNCR11", "KNSC11", "KNUQ11", "MCCI11", "MXRF11", "PCIP11", "RECR11")
DATA = "2026-09-30"
RAIZ = "/api/fundos/papel"
V1 = "/api/v1/fundos/papel"
CREDITO = {"CRI", "CRA", "CRI/CRA"}


class SemRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


def origem_local(url):
    origem = urlsplit(url)
    if origem.scheme != "http" or origem.hostname != "127.0.0.1" or not origem.port:
        raise ValueError("Use http://127.0.0.1:PORTA do ambiente descartável")
    if origem.username or origem.password or origem.path not in ("", "/") or origem.query or origem.fragment:
        raise ValueError("Endereço inválido")
    return f"http://127.0.0.1:{origem.port}"


def hash_resposta(valor):
    """Preserva precisão decimal e tipos; ignora apenas ordem das chaves JSON."""
    def tipar(v):
        if isinstance(v, dict):
            return ["objeto", [[k, tipar(v[k])] for k in sorted(v)]]
        if isinstance(v, list):
            return ["lista", [tipar(i) for i in v]]
        if isinstance(v, Decimal):
            return ["decimal", str(v)]
        return ["escalar", v]
    canonico = json.dumps(tipar(valor), ensure_ascii=True, separators=(",", ":"), allow_nan=False)
    return hashlib.sha256(canonico.encode("ascii")).hexdigest()


def comparar_respostas(esperado, obtido):
    if not isinstance(esperado, dict) or not esperado or set(esperado) != set(obtido):
        raise ValueError("Conjunto de consultas não coincide com o ensaio de origem")
    if esperado != obtido:
        # Não revelar conteúdo de resposta; somente consultas GET públicas da QA.
        diferentes = sorted(k for k in obtido if obtido[k] != esperado[k])
        raise ValueError(f"Respostas divergentes: {', '.join(diferentes)}")


class Api:
    def __init__(self, base, fingerprints=False):
        self.base = origem_local(base)
        self.opener = build_opener(ProxyHandler({}), SemRedirect())
        self.tempos = defaultdict(list)
        self.fingerprints = {} if fingerprints else None

    def get(self, path, status=200, grupo=None, **params):
        url = self.base + path + ("?" + urlencode(params) if params else "")
        chave = path + ("?" + urlencode(sorted(params.items())) if params else "")
        inicio = perf_counter()
        try:
            with self.opener.open(url, timeout=45) as response:
                assert response.status == status, (path, response.status, status)
                bruto = response.read(16 * 1024 * 1024 + 1)
                assert len(bruto) <= 16 * 1024 * 1024, path
        except HTTPError as e:
            assert e.code == status, (path, e.code, status)
            self.registrar(chave, status, None)
            return None
        self.tempos[grupo or path].append((perf_counter() - inicio) * 1000)
        valor = json.loads(bruto, parse_float=Decimal)
        self.registrar(chave, status, valor)
        return valor

    def registrar(self, chave, status, valor):
        if self.fingerprints is None:
            return
        fp = hash_resposta([status, valor])
        if chave in self.fingerprints and self.fingerprints[chave] != fp:
            raise ValueError(f"Resposta instável na mesma consulta: {chave}")
        self.fingerprints[chave] = fp

    def resumo_tempos(self):
        return {k: {"amostras": len(v), "mediana_ms": round(median(v), 2),
                    "p95_ms": round(sorted(v)[ceil(0.95 * len(v)) - 1], 2)}
                for k, v in sorted(self.tempos.items())}


def inteiro(x):
    return type(x) is int and x >= 0


def fonte_valida(fonte):
    assert fonte is not None
    assert urlsplit(fonte["fonteUrl"]).hostname == "dados.cvm.gov.br", fonte
    assert re.fullmatch("[0-9a-f]{64}", fonte["arquivoSha256"]), fonte


def posicoes(api, ticker, ficha):
    path = f"{V1}/{ticker}/carteira"
    informe = ficha["trimestral"]
    args = {"dataReferencia": DATA, "versao": informe["versao"], "tamanho": 17}
    pagina = api.get(path, pagina=0, grupo="carteira/paginada", **args)
    assert pagina["ticker"] == ticker and pagina["cnpjClasse"] == ficha["cnpjClasse"]
    assert pagina["informe"] == informe, ticker
    fonte_valida(informe)
    itens = []
    i = 0
    while True:
        pag = pagina["ativos"]
        assert pag["pagina"] == i and pag["tamanho"] == 17
        assert pag["totalItens"] == informe["posicoes"] and inteiro(pag["totalItens"])
        itens += pag["itens"]
        assert pag["temProxima"] == (len(itens) < pag["totalItens"]), ticker
        if not pag["temProxima"]:
            break
        i += 1
        assert i < 1000, "paginação não termina"
        proxima = api.get(path, pagina=i, grupo="carteira/paginada", **args)
        for chave in ("informe", "totaisPorTipo", "coberturaCriCra", "lacunas"):
            assert proxima[chave] == pagina[chave], (ticker, chave)
        pagina = proxima
    assert itens == ficha["ativos"], f"{ticker}: ficha e paginação divergem"
    assert len({p["ordem"] for p in itens}) == len(itens)
    assert [p["ordem"] for p in itens] == sorted(p["ordem"] for p in itens)
    assert sum(p["valor"] for p in itens) == informe["valorTotal"]
    totais = defaultdict(lambda: [0, Decimal(0)])
    for posicao in itens:
        tot = totais[posicao["tipo"]]
        tot[0] += 1
        tot[1] += posicao["valor"]
    assert {x["tipo"]: [x["posicoes"], x["valorReais"]] for x in pagina["totaisPorTipo"]} == totais
    credito = [p for p in itens if p["tipo"].upper() in CREDITO]
    com = [p for p in credito if p["codigoTitulo"] is not None]
    cobertura = pagina["coberturaCriCra"]
    assert cobertura["posicoes"] == len(credito) and cobertura["posicoesComCodigo"] == len(com)
    assert cobertura["valorReais"] == sum(p["valor"] for p in credito)
    assert cobertura["valorComCodigoReais"] == sum(p["valor"] for p in com)
    assert cobertura["valorSemCodigoReais"] == cobertura["valorReais"] - cobertura["valorComCodigoReais"]
    # Filtro preserva totais gerais, e página vazia não troca o total filtrado por zero.
    tipo = itens[0]["tipo"]
    filtrado = api.get(path, pagina=0, tipo=tipo, grupo="carteira/filtrada", **args)
    assert filtrado["totaisPorTipo"] == pagina["totaisPorTipo"]
    assert filtrado["coberturaCriCra"] == cobertura
    assert filtrado["ativos"]["totalItens"] == totais[tipo][0]
    assert all(p["tipo"] == tipo for p in filtrado["ativos"]["itens"])
    vazio = api.get(path, pagina=2147483647, tipo=tipo, grupo="carteira/filtrada", **args)
    assert vazio["ativos"]["itens"] == [] and vazio["ativos"]["totalItens"] == totais[tipo][0]
    return cobertura


def validar(api, repeticoes):
    catalogo = api.get(RAIZ)
    assert [f["ticker"] for f in catalogo] == list(TICKERS)
    assert len({f["cnpjClasse"] for f in catalogo}) == 9
    fichas = {f["ticker"]: api.get(f"{RAIZ}/{f['ticker']}") for f in catalogo}
    assert fichas["HCTR11"]["mensal"]["cotasEmitidasTexto"] == "22084202.904"
    assert any(a["ticker"] == "CVBI11" for a in fichas["PCIP11"]["identidade"]["aliases"])
    assert fichas["MXRF11"]["cnpjClasse"] == "97521225000125"
    for ticker in ("KNIP11", "KNHY11", "CVBI11", "RURA11", "NAOTESTE"):
        api.get(f"{RAIZ}/{ticker}", status=404)
    api.get("/api/fundos/rura11/serie-longa")  # contrato antigo separado permanece disponível
    contagem = {}
    for ticker, ficha in fichas.items():
        assert ficha["ticker"] == ticker and ficha["trimestral"]["dataReferencia"] == DATA
        assert ficha["mensal"]["competencia"] == "2026-11-01"
        fonte_valida(ficha["mensal"])
        contagem[ticker] = posicoes(api, ticker, ficha)["posicoes"]
        radar = api.get(f"{RAIZ}/{ticker}/radar-credito", dataReferencia=DATA, grupo="radar")
        assert radar["ticker"] == ticker and radar["fonteFii"]["dataReferencia"] == DATA
        assert radar["situacaoFundo"] == "NAO_VERIFICADO"
        assert radar["cobertura"]["posicoesCriCra"] == contagem[ticker]
        assert radar["cobertura"]["valorCriCra"] == sum(p["valorFii"] for p in radar["posicoes"])
        vinculadas = [p for p in radar["posicoes"] if p["evidencia"] is not None]
        assert radar["cobertura"]["posicoesLigadas"] == len(vinculadas)
        assert radar["cobertura"]["valorLigado"] == sum(p["valorFii"] for p in vinculadas)
        page = api.get(f"{RAIZ}/{ticker}/radar-credito", dataReferencia=DATA, pagina=1,
                       tamanhoPagina=10, grupo="radar/paginado")
        assert page["cobertura"] == radar["cobertura"]
        assert page["posicoes"] == radar["posicoes"][:10]
        evento = api.get(f"{RAIZ}/{ticker}/radar-credito/eventos", dataReferencia=DATA, grupo="eventos")
        assert evento["ticker"] == ticker and evento["totalEventos"] == 0 and evento["eventos"] == []
        trimestres = api.get(f"{V1}/{ticker}/dividendos/trimestral", de="2026-03", ate="2026-09",
                            grupo="resultado-trimestral")
        assert trimestres["ticker"] == ticker and len(trimestres["trimestres"]) == 3
    assert contagem["MXRF11"] == 98 and contagem["KNCR11"] == 153 and contagem["KNSC11"] == 149
    assert sum(contagem.values()) == 1330, contagem
    tickers = ",".join(TICKERS)
    cmp = api.get(f"{V1}/comparacao-carteira", tickers=tickers, dataReferencia=DATA, grupo="comparador")
    assert cmp["fundosComparaveis"] == 9 and cmp["comparacaoDisponivel"]
    for f in cmp["fundos"]:
        assert f["informe"] == fichas[f["ticker"]]["trimestral"]
        assert f["metricas"]["posicoesDeclaradas"] == f["informe"]["posicoes"]
        assert f["metricas"]["valorDeclaradoReais"] == f["informe"]["valorTotal"]
    antigo = api.get(f"{V1}/comparacao-carteira", tickers=tickers, dataReferencia="2016-12-31", grupo="comparador-2016")
    assert antigo["fundosComparaveis"] == 2 and antigo["comparacaoDisponivel"]
    ausente = api.get(f"{V1}/comparacao-carteira", tickers=tickers, dataReferencia="2016-09-30")
    assert ausente["fundosComparaveis"] == 0 and not ausente["comparacaoDisponivel"]
    for f in ausente["fundos"]:
        assert f["metricas"] is None and f["informe"] is None
    api.get(f"{V1}/comparacao-carteira", status=400, tickers="KNCR11,kncr11", dataReferencia=DATA)
    api.get(f"{V1}/KNCR11/carteira", status=400, dataReferencia=DATA, tamanho=201)
    api.get(f"{RAIZ}/KNCR11/radar-credito", status=400, dataReferencia=DATA, pagina=0)
    api.get(f"{RAIZ}/KNCR11/radar-credito/eventos", status=400, de="2026-09-30", ate="2026-09-01")
    # Comparações repetidas com fonte completa: medir sem alegar SLAs de produção.
    for _ in range(repeticoes):
        api.get(f"{V1}/comparacao-carteira", tickers=tickers, dataReferencia=DATA, grupo="comparador")
        api.get(f"{RAIZ}/KNCR11/radar-credito", dataReferencia=DATA, grupo="radar-kncr")
        api.get(f"{RAIZ}/RECR11/radar-credito", dataReferencia=DATA, pagina=1,
                tamanhoPagina=50, grupo="radar-recr/paginado")
    return {"nove_fundos": len(fichas), "posicoes_credito": contagem, "comparaveis_setembro": 9,
            "comparaveis_dezembro_2016": 2, "tempos_loopback_sem_tls": api.resumo_tempos()}


if __name__ == "__main__":
    if not __debug__:
        raise RuntimeError("Não execute QA com asserções desabilitadas")
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--api", required=True)
    parser.add_argument("--repeticoes", type=int, default=10, choices=range(1, 51))
    parser.add_argument("--fingerprints", action="store_true",
                        help="registra hashes de respostas para comparar recuperação local")
    parser.add_argument("--comparar-com", type=argparse.FileType("r", encoding="utf-8"),
                        help="relatório JSON gerado com --fingerprints no banco de origem")
    args = parser.parse_args()
    api = Api(args.api, fingerprints=args.fingerprints or args.comparar_com is not None)
    relatorio = validar(api, args.repeticoes)
    if api.fingerprints is not None:
        relatorio["fingerprints_respostas"] = api.fingerprints
    if args.comparar_com is not None:
        with args.comparar_com as arquivo:
            anterior = json.load(arquivo)
        comparar_respostas(anterior.get("fingerprints_respostas"), api.fingerprints)
        relatorio["recuperacao_consultas_identicas"] = len(api.fingerprints)
    print(json.dumps(relatorio, ensure_ascii=False, indent=2))
