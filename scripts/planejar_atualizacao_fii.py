#!/usr/bin/env python3
"""Planeja a revisão de pares CVM FII locais, sem executar importações."""
import argparse
import hashlib
import json
from pathlib import Path
import re
from zoneinfo import ZoneInfo

from monitorar_coleta_fii import instante, ler as ler_manifestos

NOME = re.compile(r"inf_(mensal|trimestral)_fii_(\d{4})\.zip")
SHA = re.compile(r"[0-9a-f]{64}")
TIPOS = ("mensal", "trimestral")
LIMITE_ZIP = 16 * 1024 * 1024  # Igual ao limite do importador Java.
LIMITE_CATALOGO = 1024 * 1024


def url_cvm(nome):
    match = NOME.fullmatch(nome)
    if not match:
        raise ValueError("Nome de ZIP CVM inválido")
    tipo = match.group(1).upper()
    return f"https://dados.cvm.gov.br/dados/FII/DOC/INF_{tipo}/DADOS/{nome}"


def ler_catalogo(path):
    with path.open("rb") as f:
        raw = f.read(LIMITE_CATALOGO + 1)
    if len(raw) > LIMITE_CATALOGO:
        raise ValueError("Catálogo acima do limite")
    d = json.loads(raw)
    if d["formato"] != 1 or not isinstance(d["arquivos"], list):
        raise ValueError("Contrato do catálogo incompatível")
    verificado = instante(d["verificado_em"])
    arquivos = {}
    for item in d["arquivos"]:
        nome, mtime = item["nome"], item.get("modificado_em")
        if not NOME.fullmatch(nome) or nome in arquivos:
            raise ValueError("Nome inválido ou duplicado")
        # Timestamp anunciado da última modificação é metadado, não competência.
        arquivos[nome] = instante(mtime).isoformat() if mtime is not None else None
    return verificado, arquivos


def ler_conferencia(path, catalogo_verificado, agora):
    """Registro explícito de bytes obtidos após a fotografia do catálogo."""
    with path.open("rb") as f:
        raw = f.read(LIMITE_CATALOGO + 1)
    if len(raw) > LIMITE_CATALOGO:
        raise ValueError("Conferência acima do limite")
    d = json.loads(raw)
    if (d["formato"] != 1 or instante(d["catalogo_verificado_em"]) != catalogo_verificado
            or not isinstance(d["arquivos"], list)):
        raise ValueError("Conferência não corresponde ao catálogo")
    registros = {}
    for item in d["arquivos"]:
        nome, sha = item["nome"], item["sha256"]
        observado = instante(item["conferido_em"])
        if (not NOME.fullmatch(nome) or nome in registros or not SHA.fullmatch(sha)
                or item["origem"] not in {"DOWNLOAD_MANUAL", "DOWNLOAD_CVM_HTTPS"}
                or not catalogo_verificado <= observado <= agora):
            raise ValueError("Registro de conferência inválido")
        if item["origem"] == "DOWNLOAD_CVM_HTTPS" and item.get("url") != url_cvm(nome):
            raise ValueError("URL da conferência incompatível com a fonte CVM")
        registros[nome] = {"sha256": sha, "conferido_em": observado.isoformat()}
    return registros


def hash_local(path):
    if path.is_symlink() or not path.is_file():
        return None
    h = hashlib.sha256()
    with path.open("rb") as f:
        tamanho = 0
        for bloco in iter(lambda: f.read(1024 * 1024), b""):
            tamanho += len(bloco)
            if tamanho > LIMITE_ZIP:
                raise ValueError("ZIP local acima do limite")
            h.update(bloco)
    if not tamanho:
        raise ValueError("ZIP local vazio")
    return h.hexdigest()


def hash_manifesto(linha, tipo):
    fonte = linha["detalhe"].get("fonte" + tipo.capitalize()) or {}
    valor = fonte.get("sha256")
    return valor if isinstance(valor, str) and SHA.fullmatch(valor) else None


def args_importador(ticker, ano, diretorio):
    return ["--spring.main.web-application-type=none", "--fundo.importar-fiis-papel=true",
            f"--fiis-papel.ticker={ticker}", f"--fiis-papel.ano={ano}", f"--fiis-papel.dir={diretorio}"]


def plano(catalogo, anterior, manifestos, diretorio, tickers, inicio, agora, conferencia=None):
    verificado, listados = catalogo
    local_agora = agora.astimezone(ZoneInfo("America/Sao_Paulo"))
    ano_atual, mes_atual = local_agora.year, local_agora.strftime("%Y-%m")
    if not 2016 <= inicio <= ano_atual - 1 or ano_atual - inicio > 30:
        raise ValueError("Escopo deve incluir o ano anterior")
    if verificado > agora or (anterior and anterior[0] > verificado):
        raise ValueError("Cronologia do catálogo inválida")
    if not diretorio.is_dir():
        raise ValueError("Diretório local não encontrado")
    registros = []
    for ano in range(inicio, ano_atual + 1):
        arquivos = {}
        for tipo in TIPOS:
            nome = f"inf_{tipo}_fii_{ano}.zip"
            presente = nome in listados
            mudou = None
            if anterior and presente and nome in anterior[1]:
                atual_mtime, antes_mtime = listados[nome], anterior[1][nome]
                if atual_mtime is not None and antes_mtime is not None:
                    mudou = atual_mtime != antes_mtime
            sha_local = hash_local(diretorio / nome) if presente else None
            observacao = (conferencia or {}).get(nome)
            confirmado = bool(sha_local and observacao and observacao["sha256"] == sha_local)
            arquivos[tipo] = {"nome": nome, "listado": presente, "modificado_em": listados.get(nome),
                               "mtime_diferente_do_catalogo_anterior": mudou,
                               "sha256_local": sha_local,
                               "bytes_conferidos_apos_catalogo": confirmado,
                               "conferido_em": observacao["conferido_em"] if confirmado else None}
        for ticker in tickers:
            linhas = [l for l in manifestos if l["ano"] == ano and l["ticker"] == ticker
                      and instante(l["iniciado_em"]) <= agora]
            if len({l["cnpj_classe"] for l in linhas}) > 1:
                raise ValueError("Ticker/ano com identidade ambígua")
            anuais = sorted((l for l in linhas if "recorte" not in l["detalhe"]),
                             key=lambda l: (instante(l["iniciado_em"]), l["id"]), reverse=True)
            ultima = anuais[0] if anuais else None
            # Um resultado CLASSE_AUSENTE valida os ZIPs, mas não representa aplicação.
            base = next((l for l in anuais if l["resultado"] in {"APLICADA", "CLASSE_AUSENTE"}
                         and all(hash_manifesto(l, t) for t in TIPOS)), None)
            ausentes_catalogo = [t for t in TIPOS if not arquivos[t]["listado"]]
            ausentes_local = [t for t in TIPOS if arquivos[t]["sha256_local"] is None]
            mudou_hash = [t for t in TIPOS if base and arquivos[t]["sha256_local"] and
                          arquivos[t]["sha256_local"] != hash_manifesto(base, t)]
            reconferir = [t for t in TIPOS if arquivos[t]["mtime_diferente_do_catalogo_anterior"]
                          and not arquivos[t]["bytes_conferidos_apos_catalogo"]]
            if ausentes_catalogo:
                # Na virada do ano ainda não terminou uma competência daquele ano;
                # ausência de ambos os ZIPs atuais não é atraso confirmado.
                situacao = ("AINDA_NAO_LISTADO_ANO_INICIADO" if ano == ano_atual
                            and local_agora.month == 1 and len(ausentes_catalogo) == 2
                            else "PAR_NAO_LISTADO")
            elif reconferir:
                situacao = "RECONFERIR_BYTES_APOS_CATALOGO"
            elif ausentes_local:
                situacao = "CONFERIR_BYTES_LOCAIS"
            elif base is None:
                situacao = "CARGA_ANUAL_SEM_BASE_COMPARAVEL"
            elif mudou_hash:
                situacao = "REPROCESSAR_ANO_HASH_DIFERENTE"
            elif ultima is not None and ultima["id"] != base["id"]:
                situacao = ("REVISAR_TENTATIVA_ANUAL_SEM_BASE" if ultima["resultado"] in
                            {"APLICADA", "CLASSE_AUSENTE"} else "REVISAR_FALHA_ANUAL_POSTERIOR")
            elif (ano >= ano_atual - 1
                  and base["detalhe"]["dataAvaliacao"][:7] < mes_atual
                  and base["detalhe"]["dataAvaliacao"][:7] <= f"{ano}-12"):
                situacao = "REAVALIAR_COBERTURA_ANUAL_HASH_IGUAL"
            else:
                situacao = ("HASH_IGUAL_CLASSE_AUSENTE" if base["resultado"] == "CLASSE_AUSENTE"
                            else "HASH_IGUAL_NA_BASE_ANUAL")
            fila = situacao in {"CARGA_ANUAL_SEM_BASE_COMPARAVEL", "REPROCESSAR_ANO_HASH_DIFERENTE",
                                "REAVALIAR_COBERTURA_ANUAL_HASH_IGUAL", "REVISAR_FALHA_ANUAL_POSTERIOR",
                                "REVISAR_TENTATIVA_ANUAL_SEM_BASE"}
            registros.append({"ano": ano, "ticker": ticker, "situacao": situacao,
                              "arquivos": arquivos, "hashes_diferentes_da_base": mudou_hash,
                              "periodicidades_a_reconferir": reconferir,
                              "base_anual": {"id": base["id"], "resultado": base["resultado"],
                                             "data_avaliacao": base["detalhe"]["dataAvaliacao"],
                                             "sha256": {t: hash_manifesto(base, t) for t in TIPOS}} if base else None,
                              "ultima_tentativa_anual": {"id": ultima["id"], "resultado": ultima["resultado"]}
                              if ultima else None,
                              "fila_revisao": fila,
                              "argumentos_cli_local": args_importador(ticker, ano, diretorio) if fila else None})
    return {"formato": 1, "modo": "planejamento_offline_sem_execucao",
            "avaliado_em": agora.isoformat(), "mes_avaliacao_sao_paulo": mes_atual,
            "catalogo_verificado_em": verificado.isoformat(),
            "catalogo_anterior_verificado_em": anterior[0].isoformat() if anterior else None,
            "escopo": {"ano_inicial": inicio, "ano_final": ano_atual},
            "limite": "hash_local_nao_prova_bytes_remotos; competencia_e_retificacao_nao_verificadas",
            "registros": registros}


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--catalogo", required=True, type=Path)
    p.add_argument("--catalogo-anterior", type=Path)
    p.add_argument("--conferencia", type=Path, help="Registro de digest de arquivos obtidos após o catálogo")
    p.add_argument("--manifestos", required=True, type=Path)
    p.add_argument("--dir", required=True, type=Path)
    p.add_argument("--ticker", action="append", required=True)
    p.add_argument("--ano-inicial", required=True, type=int)
    p.add_argument("--avaliado-em", required=True)
    args = p.parse_args()
    if len(set(args.ticker)) != len(args.ticker) or any(
            not re.fullmatch(r"[A-Z]{4}\d{2}", t) for t in args.ticker):
        p.error("Seleção de ticker inválida")
    try:
        catalogo, agora = ler_catalogo(args.catalogo), instante(args.avaliado_em)
        resultado = plano(catalogo,
                          ler_catalogo(args.catalogo_anterior) if args.catalogo_anterior else None,
                          ler_manifestos(args.manifestos), args.dir.resolve(), args.ticker, args.ano_inicial,
                          agora, ler_conferencia(args.conferencia, catalogo[0], agora) if args.conferencia else None)
    except (ValueError, TypeError, KeyError, AttributeError, OverflowError, OSError) as exc:
        p.exit(2, f"Entrada/seleção inválida ({type(exc).__name__}); nenhum planejamento emitido\n")
    print(json.dumps(resultado, indent=2, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
