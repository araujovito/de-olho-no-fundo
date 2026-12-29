#!/usr/bin/env python3
"""Adquire pares anuais CVM para staging local novo, sem importar ou ativar dados."""
import argparse
from contextlib import contextmanager
from datetime import datetime, timezone
from email.utils import parsedate_to_datetime
import hashlib
from http.client import HTTPException
import json
import os
from pathlib import Path
import re
import shutil
import signal
import ssl
import stat
import tempfile
import time
from urllib.error import HTTPError, URLError
from urllib.request import build_opener, HTTPRedirectHandler, ProxyHandler, Request
from zoneinfo import ZoneInfo
import zipfile
import zlib

from planejar_atualizacao_fii import LIMITE_ZIP, TIPOS, ler_catalogo, url_cvm

LIMITE_EXPANDIDO = 96 * 1024 * 1024
LIMITE_ENTRADAS = 128
LIMITE_ANOS = 4
TEMPO_RODADA = 180
TEMPO_CONEXAO = 15
TENTATIVAS = 3
TRANSITORIOS = {408, 429, 500, 502, 503, 504}


class Falha(ValueError):
    pass


class PrazoRodada(Falha):
    pass


class SemRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


def agora():
    return datetime.now(timezone.utc)


@contextmanager
def limite_rodada(segundos):
    """Deadline de parede inclusive DNS, corpo lento, backoff e CRC (CLI POSIX)."""
    def interromper(*_):
        raise PrazoRodada("PRAZO_RODADA_EXCEDIDO")
    anterior = signal.signal(signal.SIGALRM, interromper)
    signal.setitimer(signal.ITIMER_REAL, segundos)
    try:
        yield
    finally:
        signal.setitimer(signal.ITIMER_REAL, 0)
        signal.signal(signal.SIGALRM, anterior)


def nomes_selecionados(catalogo, anos, instante):
    verificado, listados = catalogo
    if verificado > instante:
        raise Falha("CATALOGO_FUTURO")
    ano_atual = instante.astimezone(ZoneInfo("America/Sao_Paulo")).year
    if (len(anos) > LIMITE_ANOS or not anos or len(set(anos)) != len(anos)
            or any(not 2016 <= a <= ano_atual for a in anos)):
        raise Falha("ANOS_FORA_ESCOPO")
    nomes = [f"inf_{tipo}_fii_{ano}.zip" for ano in sorted(anos) for tipo in TIPOS]
    if any(n not in listados for n in nomes):
        raise Falha("PAR_NAO_LISTADO; nenhum download iniciado")
    return nomes


def abrir_https(url, timeout):
    # Sem proxy de ambiente e sem redirecionamento. TLS verificado por padrão.
    opener = build_opener(ProxyHandler({}), SemRedirect())
    return opener.open(Request(url, headers={"Accept-Encoding": "identity",
                                            "User-Agent": "CarteiraAberta-coleta-local/1"}),
                       timeout=timeout)


def espera_transitoria(erro):
    valor = erro.headers.get("Retry-After") if erro.headers else None
    if valor is None:
        return 0
    try:
        segundos = int(valor) if valor.isdecimal() else (
            parsedate_to_datetime(valor) - agora()).total_seconds()
    except (ValueError, TypeError, OverflowError):
        raise Falha("RETRY_AFTER_INVALIDO") from None
    if segundos > 30:
        raise Falha("RETRY_AFTER_ACIMA_LIMITE")
    return max(0, segundos)


def copiar_limitado(fonte, destino, anunciado=None):
    if anunciado is not None and not 0 < anunciado <= LIMITE_ZIP:
        raise Falha("TAMANHO_ANUNCIADO_INVALIDO")
    n = 0
    digest = hashlib.sha256()
    with destino.open("wb") as out:
        for bloco in iter(lambda: fonte.read(256 * 1024), b""):
            n += len(bloco)
            if n > LIMITE_ZIP:
                raise Falha("ZIP_ACIMA_LIMITE")
            digest.update(bloco)
            out.write(bloco)
        if n == 0 or (anunciado is not None and n != anunciado):
            raise Falha("CORPO_INCOMPLETO")
        out.flush()
        os.fsync(out.fileno())
    return n, digest.hexdigest()


def baixar(nome, destino, abrir=abrir_https, dormir=time.sleep):
    url = url_cvm(nome)
    for tentativa in range(1, TENTATIVAS + 1):
        demora = 0
        try:
            with abrir(url, TEMPO_CONEXAO) as resposta:
                if resposta.status != 200:
                    raise Falha("STATUS_INESPERADO")
                if resposta.geturl() != url:
                    raise Falha("URL_FINAL_INCOMPATIVEL")
                if resposta.headers.get("Content-Encoding", "identity").lower() != "identity":
                    raise Falha("CODIFICACAO_HTTP_INESPERADA")
                comprimentos = resposta.headers.get_all("Content-Length", [])
                if len(comprimentos) > 1 or (comprimentos and not re.fullmatch(r"[0-9]+", comprimentos[0])):
                    raise Falha("CONTENT_LENGTH_INVALIDO")
                anunciado = int(comprimentos[0]) if comprimentos else None
                bytes_, sha = copiar_limitado(resposta, destino, anunciado)
                return {"bytes": bytes_, "sha256": sha, "tentativas": tentativa}
        except HTTPError as erro:
            try:
                if erro.code not in TRANSITORIOS:
                    raise Falha(f"HTTP_{erro.code}") from None
                demora = espera_transitoria(erro)
            finally:
                erro.close()
        except URLError as erro:
            if isinstance(erro.reason, ssl.SSLError):
                raise Falha("TLS_INVALIDO") from None
        except ssl.SSLError:
            raise Falha("TLS_INVALIDO") from None
        except (TimeoutError, ConnectionError, HTTPException):
            pass
        if tentativa == TENTATIVAS:
            raise Falha("TENTATIVAS_ESGOTADAS")
        dormir(max(demora, 2 ** tentativa))
    raise AssertionError("Limite de tentativas violado")


def validar_zip(path, nome):
    tipo = "mensal" if nome.startswith("inf_mensal") else "trimestral"
    ano = nome[-8:-4]
    prefixo = f"inf_{tipo}_fii_"
    obrigatorios = {f"{prefixo}geral_{ano}.csv",
                   f"{prefixo}{'complemento' if tipo == 'mensal' else 'ativo'}_{ano}.csv"}
    try:
        with zipfile.ZipFile(path) as z:
            infos = z.infolist()
            nomes = [i.filename for i in infos]
            if (not 0 < len(infos) <= LIMITE_ENTRADAS or len(set(nomes)) != len(nomes)
                    or not obrigatorios.issubset(nomes)):
                raise Falha("ENTRADAS_ZIP_INCOMPATIVEIS")
            total = 0
            for info in infos:
                modo = stat.S_IFMT(info.external_attr >> 16)
                if (not re.fullmatch(re.escape(prefixo) + r"[a-z_]+_" + ano + r"\.csv", info.filename)
                        or modo not in {0, stat.S_IFREG} or info.flag_bits & 1
                        or info.compress_type not in {zipfile.ZIP_STORED, zipfile.ZIP_DEFLATED}):
                    raise Falha("ENTRADA_ZIP_NAO_PERMITIDA")
                if info.file_size < 0 or total + info.file_size > LIMITE_EXPANDIDO:
                    raise Falha("ZIP_EXPANDIDO_ACIMA_LIMITE")
                lido = 0
                # Nunca extrair, nem interpretar CSV. Ler até EOF confere CRC.
                with z.open(info) as membro:
                    for bloco in iter(lambda: membro.read(256 * 1024), b""):
                        lido += len(bloco)
                        if total + lido > LIMITE_EXPANDIDO:
                            raise Falha("ZIP_EXPANDIDO_ACIMA_LIMITE")
                if lido != info.file_size:
                    raise Falha("ENTRADA_TRUNCADA")
                total += lido
            return {"entradas": len(infos), "bytes_expandidos": total, "crc_validado": True}
    except (zipfile.BadZipFile, NotImplementedError, RuntimeError, EOFError, OSError, zlib.error) as exc:
        raise Falha("ZIP_INVALIDO_OU_TRUNCADO") from exc


def fixture(nome, destino, diretorio):
    path = diretorio / nome
    if path.is_symlink() or not path.is_file():
        raise Falha("FIXTURE_NAO_REGULAR")
    with path.open("rb") as in_:
        n, sha = copiar_limitado(in_, destino)
    return {"bytes": n, "sha256": sha, "tentativas": 1}


def gravar_json(path, dados):
    with path.open("x", encoding="utf-8") as f:
        json.dump(dados, f, indent=2, ensure_ascii=False)
        f.write("\n")
        f.flush()
        os.fsync(f.fileno())


def adquirir(catalogo, anos, saida, fixtures=None, abrir=abrir_https, dormir=time.sleep):
    inicio = agora()
    nomes = nomes_selecionados(catalogo, anos, inicio)
    if not saida.parent.is_dir() or saida.exists() or saida.is_symlink():
        raise Falha("STAGING_DEVE_SER_NOVO_COM_PAI_EXISTENTE")
    lock = saida.parent / f".{saida.name}.lock"
    try:
        lock.mkdir(mode=0o700)
    except FileExistsError:
        raise Falha("STAGING_EM_USO") from None
    temporario = None
    try:
        temporario = Path(tempfile.mkdtemp(prefix=f".{saida.name}.", dir=saida.parent))
        arquivos = []
        for nome in nomes:
            dst = temporario / nome
            recibo = fixture(nome, dst, fixtures) if fixtures else baixar(nome, dst, abrir, dormir)
            integridade = validar_zip(dst, nome)
            arquivos.append({"nome": nome, "origem": "FIXTURE_LOCAL" if fixtures else "DOWNLOAD_CVM_HTTPS",
                             "url": None if fixtures else url_cvm(nome),
                             "conferido_em": agora().isoformat(), **recibo, **integridade})
        resumo = {"formato": 1, "modo": "fixture_local" if fixtures else "https_oficial",
                  "catalogo_verificado_em": catalogo[0].isoformat(), "iniciado_em": inicio.isoformat(),
                  "concluido_em": agora().isoformat(), "anos": sorted(anos), "arquivos": arquivos,
                  "limite": "integridade_zip_nao_prova_competencia_versao_ou_conteudo_csv"}
        gravar_json(temporario / "manifesto_aquisicao.json", resumo)
        if not fixtures:
            gravar_json(temporario / "conferencia.json",
                        {"formato": 1, "catalogo_verificado_em": catalogo[0].isoformat(), "arquivos": arquivos})
        if saida.exists() or saida.is_symlink():
            raise Falha("STAGING_JA_EXISTE")
        # Publicação local de um diretório completo; nenhum ZIP parcial visível.
        os.rename(temporario, saida)
        temporario = None
        return resumo
    finally:
        try:
            if temporario is not None:
                shutil.rmtree(temporario)
        finally:
            lock.rmdir()


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--catalogo", required=True, type=Path)
    p.add_argument("--ano", required=True, action="append", type=int)
    p.add_argument("--saida", required=True, type=Path)
    modos = p.add_mutually_exclusive_group(required=True)
    modos.add_argument("--baixar", action="store_true", help="Autoriza HTTPS explícito para a fonte oficial")
    modos.add_argument("--fixtures", type=Path, help="Somente arquivos locais; sem confirmação de download")
    args = p.parse_args()
    try:
        with limite_rodada(TEMPO_RODADA):
            resumo = adquirir(ler_catalogo(args.catalogo), args.ano, args.saida.absolute(), args.fixtures)
    except PrazoRodada as exc:
        p.exit(2, f"Rodada interrompida: {exc}; confira se o staging completo existe\n")
    except Falha as exc:
        p.exit(2, f"Rodada não publicada: {exc}\n")
    except (ValueError, TypeError, KeyError, AttributeError, OverflowError, OSError) as exc:
        p.exit(2, f"Rodada não publicada ({type(exc).__name__})\n")
    print(json.dumps(resumo, indent=2, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
