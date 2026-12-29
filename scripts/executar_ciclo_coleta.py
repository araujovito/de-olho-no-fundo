#!/usr/bin/env python3
"""Executor POSIX local e monitor independente para comandos de coleta já existentes."""
import argparse
from datetime import datetime, timedelta, timezone
import fcntl
import json
import os
from pathlib import Path
import signal
import subprocess
import sys
import stat
import uuid

VERSAO = 1
RESULTADOS = {"SUCESSO_PROCESSO", "FALHA_PROCESSO", "TIMEOUT", "INTERROMPIDO", "FALHA_INICIO"}
MAX_STATUS_BYTES = 64 * 1024
COD_CONCORRENTE = 75


class Interrupcao(Exception):
    pass


def instante(texto):
    dt = datetime.fromisoformat(texto)
    if dt.tzinfo is None:
        raise ValueError("Informe um instante com fuso")
    return dt.astimezone(timezone.utc)


def iso(dt):
    return dt.astimezone(timezone.utc).isoformat()


def agora_utc():
    return datetime.now(timezone.utc)


def inteiro_positivo(texto):
    valor = int(texto)
    if not 1 <= valor <= 86400:
        raise ValueError("Limite inválido")
    return valor


def conferir_privado(info, tipo):
    if (not tipo(info.st_mode) or info.st_uid != os.geteuid()
            or info.st_mode & 0o077):
        raise ValueError("Estado operacional deve ser privado")
    if tipo is stat.S_ISREG and info.st_nlink != 1:
        raise ValueError("Arquivo de estado não pode ter aliases")


def abrir_diretorio(diretorio):
    fd = os.open(diretorio, os.O_RDONLY | os.O_DIRECTORY | os.O_NOFOLLOW)
    try:
        conferir_privado(os.fstat(fd), stat.S_ISDIR)
        return fd
    except BaseException:
        os.close(fd)
        raise


def abrir_arquivo(diretorio, nome, flags):
    # O_NONBLOCK evita bloquear ao abrir um FIFO indevido; fstat exige arquivo regular.
    fd = os.open(nome, flags | os.O_NOFOLLOW | os.O_NONBLOCK, 0o600, dir_fd=diretorio)
    try:
        conferir_privado(os.fstat(fd), stat.S_ISREG)
        return fd
    except BaseException:
        os.close(fd)
        raise


def lock(diretorio, operacao):
    # Não remover o arquivo de lock: processos concorrentes precisam do mesmo inode.
    fd = abrir_arquivo(diretorio, "ciclo.lock", os.O_RDWR | os.O_CREAT)
    try:
        fcntl.flock(fd, operacao | fcntl.LOCK_NB)
    except BlockingIOError:
        os.close(fd)
        return None
    except BaseException:
        os.close(fd)
        raise
    return fd


def gravar(diretorio, nome, dados):
    # O temporário está no mesmo sistema de arquivos; o dirfd fixa o diretório já validado.
    try:
        existente = os.stat(nome, dir_fd=diretorio, follow_symlinks=False)
    except FileNotFoundError:
        pass
    else:
        conferir_privado(existente, stat.S_ISREG)
    tmp = ".ciclo-" + str(uuid.uuid4())
    fd = abrir_arquivo(diretorio, tmp, os.O_WRONLY | os.O_CREAT | os.O_EXCL)
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as arquivo:
            json.dump(dados, arquivo, ensure_ascii=True, sort_keys=True)
            arquivo.write("\n")
            arquivo.flush()
            os.fsync(arquivo.fileno())
        os.replace(tmp, nome, src_dir_fd=diretorio, dst_dir_fd=diretorio)
        os.fsync(diretorio)
    finally:
        try:
            os.unlink(tmp, dir_fd=diretorio)
        except FileNotFoundError:
            pass


def ler(diretorio, nome):
    try:
        fd = abrir_arquivo(diretorio, nome, os.O_RDONLY)
    except FileNotFoundError:
        return None
    with os.fdopen(fd, "rb") as f:
        conteudo = f.read(MAX_STATUS_BYTES + 1)
    if len(conteudo) > MAX_STATUS_BYTES:
        raise ValueError("Manifesto excede limite")
    return json.loads(conteudo)


def validar_registro(registro, estados):
    if not isinstance(registro, dict) or registro.get("versao") != VERSAO:
        raise ValueError("Manifesto inválido")
    if registro.get("estado") not in estados:
        raise ValueError("Estado inválido")
    if str(uuid.UUID(registro["id"])) != registro["id"]:
        raise ValueError("Identificador inválido")
    inicio = instante(registro["inicio"])
    esperado = instante(registro["previsto"])
    prazo = instante(registro["prazo"])
    if esperado > inicio or prazo <= inicio:
        raise ValueError("Intervalos inválidos")
    if registro["estado"] != "EM_EXECUCAO":
        if instante(registro["fim"]) < inicio:
            raise ValueError("Conclusão anterior ao início")
        codigo = registro["codigo_processo"]
        if codigo is not None and type(codigo) is not int:
            raise ValueError("Código inválido")
        if registro["estado"] == "SUCESSO_PROCESSO" and codigo != 0:
            raise ValueError("Sucesso sem código zero")
    # Reconstrução por whitelist: não republicar campos de origem inesperados.
    campos = ["versao", "id", "estado", "previsto", "inicio", "prazo"]
    if registro["estado"] != "EM_EXECUCAO":
        campos += ["fim", "codigo_processo"]
    return {campo: registro[campo] for campo in campos}


def estado(diretorio):
    bruto = ler(diretorio, "status.json")
    if bruto is None:
        return {"versao": VERSAO, "ultima_tentativa": None, "ultimo_sucesso": None}
    if bruto.get("versao") != VERSAO:
        raise ValueError("Versão inválida")
    tentativa = validar_registro(bruto["ultima_tentativa"], RESULTADOS | {"EM_EXECUCAO"})
    sucesso = bruto["ultimo_sucesso"]
    if sucesso is not None:
        sucesso = validar_registro(sucesso, {"SUCESSO_PROCESSO"})
    if tentativa["estado"] == "EM_EXECUCAO":
        # Recupera conclusão persistida se o processo caiu antes de atualizar status.json.
        fim = ler(diretorio, tentativa["id"] + ".fim.json")
        if fim is not None:
            fim = validar_registro(fim, RESULTADOS)
            if any(fim[c] != tentativa[c] for c in ("id", "inicio", "previsto", "prazo")):
                raise ValueError("Conclusão incompatível")
            tentativa = fim
    if tentativa["estado"] == "SUCESSO_PROCESSO":
        sucesso = tentativa
    return {"versao": VERSAO, "ultima_tentativa": tentativa, "ultimo_sucesso": sucesso}


def sinal_grupo(processo, sinal):
    try:
        os.killpg(processo.pid, sinal)
    except ProcessLookupError:
        pass


def encerrar_grupo(processo, tolerancia):
    sinal_grupo(processo, signal.SIGTERM)
    try:
        processo.wait(timeout=tolerancia)
    except subprocess.TimeoutExpired:
        pass
    finally:
        # Mesmo se o líder saiu, seus descendentes ainda podem estar no grupo.
        sinal_grupo(processo, signal.SIGKILL)
        processo.wait(timeout=tolerancia)


def interromper(_sinal, _frame):
    raise Interrupcao()


def executar(diretorio, previsto, timeout, tolerancia, comando):
    diretorio.mkdir(mode=0o700, parents=True, exist_ok=True)
    dirfd = abrir_diretorio(diretorio)
    try:
        return executar_no_diretorio(dirfd, previsto, timeout, tolerancia, comando)
    finally:
        os.close(dirfd)


def executar_no_diretorio(diretorio, previsto, timeout, tolerancia, comando):
    fd = lock(diretorio, fcntl.LOCK_EX)
    if fd is None:
        return COD_CONCORRENTE, {"estado": "CONCORRENTE_RECUSADO"}
    anteriores = {}
    processo = None
    try:
        anterior = estado(diretorio)
        inicio = agora_utc()
        if previsto > inicio:
            raise ValueError("Ciclo futuro")
        # Evitar que uma execução atrasada mais antiga oculte o ciclo mais recente.
        anterior_tentativa = anterior["ultima_tentativa"]
        if anterior_tentativa and previsto < instante(anterior_tentativa["previsto"]):
            raise ValueError("Ciclo anterior ao último registrado")
        tentativa = {"versao": VERSAO, "id": str(uuid.uuid4()), "estado": "EM_EXECUCAO",
                     "previsto": iso(previsto), "inicio": iso(inicio),
                     "prazo": iso(inicio + timedelta(seconds=timeout))}
        status = {"versao": VERSAO, "ultima_tentativa": tentativa,
                  "ultimo_sucesso": anterior["ultimo_sucesso"]}
        gravar(diretorio, "status.json", status)
        gravar(diretorio, tentativa["id"] + ".inicio.json", tentativa)
        for sinal in (signal.SIGTERM, signal.SIGINT):
            anteriores[sinal] = signal.signal(sinal, interromper)
        codigo = None
        resultado = "FALHA_INICIO"
        try:
            # Nenhum argumento, stderr/stdout ou mensagem do processo entra nos manifestos.
            # O filho direto herda o lock para proteger contra SIGKILL do executor.
            processo = subprocess.Popen(comando, shell=False, stdin=subprocess.DEVNULL,
                                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
                                       start_new_session=True, pass_fds=(fd,))
            codigo = processo.wait(timeout=timeout)
            resultado = "SUCESSO_PROCESSO" if codigo == 0 else "FALHA_PROCESSO"
        except subprocess.TimeoutExpired:
            resultado = "TIMEOUT"
        except Interrupcao:
            resultado = "INTERROMPIDO"
        except OSError:
            resultado = "FALHA_INICIO"
        finally:
            # Evita que um segundo TERM/INT interrompa a limpeza e deixe filhos ativos.
            for sinal in anteriores:
                signal.signal(sinal, signal.SIG_IGN)
            if processo is not None:
                encerrar_grupo(processo, tolerancia)
                if resultado in {"TIMEOUT", "INTERROMPIDO"}:
                    codigo = processo.returncode
        fim = {**tentativa, "estado": resultado, "fim": iso(agora_utc()), "codigo_processo": codigo}
        validar_registro(fim, RESULTADOS)
        gravar(diretorio, tentativa["id"] + ".fim.json", fim)
        status["ultima_tentativa"] = fim
        if resultado == "SUCESSO_PROCESSO":
            status["ultimo_sucesso"] = fim
        gravar(diretorio, "status.json", status)
        return (0 if resultado == "SUCESSO_PROCESSO" else 1), {"estado": resultado, "id": tentativa["id"]}
    finally:
        for sinal, handler in anteriores.items():
            signal.signal(sinal, handler)
        # close, não LOCK_UN: um filho órfão que ainda herdou o descritor preserva a exclusão.
        os.close(fd)


def monitorar(diretorio, previsto, tolerancia, agora):
    bloqueado = False
    fd = None
    try:
        dirfd = abrir_diretorio(diretorio)
    except FileNotFoundError:
        dados = {"versao": VERSAO, "ultima_tentativa": None, "ultimo_sucesso": None}
    else:
        try:
            fd = lock(dirfd, fcntl.LOCK_SH)
            bloqueado = fd is None
            dados = estado(dirfd)
        finally:
            if fd is not None:
                os.close(fd)
            os.close(dirfd)
    tentativa = dados["ultima_tentativa"]
    limite = previsto + timedelta(seconds=tolerancia)
    if tentativa is None or instante(tentativa["previsto"]) < previsto:
        situacao = "SEM_INICIO" if agora >= limite else "AGUARDANDO_INICIO"
    elif instante(tentativa["previsto"]) > previsto:
        # Este monitor verifica somente o ciclo esperado mais recente, não o histórico.
        situacao = "CICLO_ESPERADO_NAO_E_O_ULTIMO"
    elif instante(tentativa["inicio"]) > agora:
        situacao = "RELOGIO_INCONSISTENTE"
    elif tentativa["estado"] == "EM_EXECUCAO":
        if not bloqueado:
            situacao = "EXECUCAO_SEM_CONCLUSAO"
        elif agora >= instante(tentativa["prazo"]) + timedelta(seconds=tolerancia):
            situacao = "EXECUCAO_ACIMA_PRAZO"
        else:
            situacao = "EM_EXECUCAO"
    elif instante(tentativa["fim"]) > agora:
        situacao = "RELOGIO_INCONSISTENTE"
    else:
        situacao = tentativa["estado"]
    return {"versao": VERSAO, "estado": situacao, "previsto": iso(previsto),
            "avaliado_em": iso(agora), "lock_ocupado": bloqueado, **dados}


class Parser(argparse.ArgumentParser):
    def error(self, _message):
        # argparse normalmente imprime os argumentos inválidos; podem conter dados sensíveis.
        self.exit(2, "Argumentos inválidos; consulte --help.\n")


def main(argv=None):
    parser = Parser(description=__doc__)
    comandos = parser.add_subparsers(dest="acao", required=True)
    run = comandos.add_parser("executar", help="Executar comando local opt-in")
    watch = comandos.add_parser("monitorar", help="Verificar ciclo esperado sem executar coleta")
    for p in (run, watch):
        p.add_argument("--estado-dir", required=True, type=Path)
        p.add_argument("--previsto-em", required=True, type=instante)
    run.add_argument("--timeout-segundos", required=True, type=inteiro_positivo)
    run.add_argument("--graca-termino-segundos", default=3, type=inteiro_positivo)
    run.add_argument("comando", nargs=argparse.REMAINDER)
    watch.add_argument("--tolerancia-segundos", required=True, type=inteiro_positivo)
    watch.add_argument("--agora", type=instante, help="Relógio explícito para ensaio/replay")
    args = parser.parse_args(argv)
    try:
        if args.acao == "executar":
            if len(args.comando) < 2 or args.comando[0] != "--" or args.graca_termino_segundos > 30:
                parser.error("comando ausente")
            codigo, relatorio = executar(args.estado_dir, args.previsto_em, args.timeout_segundos,
                                         args.graca_termino_segundos, args.comando[1:])
        else:
            relatorio = monitorar(args.estado_dir, args.previsto_em, args.tolerancia_segundos,
                                  args.agora or agora_utc())
            codigo = 0 if relatorio["estado"] in {"SUCESSO_PROCESSO", "EM_EXECUCAO", "AGUARDANDO_INICIO"} else 1
    except (OSError, ValueError, TypeError, KeyError, AttributeError, subprocess.SubprocessError):
        codigo, relatorio = 2, {"estado": "ERRO_OPERACIONAL"}
    print(json.dumps(relatorio, ensure_ascii=True, sort_keys=True))
    return codigo


if __name__ == "__main__":
    sys.exit(main())
