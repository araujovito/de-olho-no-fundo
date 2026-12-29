#!/usr/bin/env python3
"""Guarda de release do HEAD atual da main. Só consulta metadados GitHub; não publica."""
import argparse
import json
import os
import re
import subprocess
import sys
from urllib.parse import urlencode

SHA = re.compile(r"[0-9a-f]{40}")
REPO = re.compile(r"[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")
WORKFLOW = ".github/workflows/ci.yml"


class Recusado(ValueError):
    """Não há evidência suficiente para autorizar publicação."""


def consultar(path):
    try:
        p = subprocess.run(
            ["gh", "api", path], capture_output=True, text=True, timeout=20, check=True
        )
        return json.loads(p.stdout)
    except (OSError, ValueError, subprocess.SubprocessError) as exc:
        raise Recusado("não foi possível verificar metadados GitHub") from exc


def main_head(api, repo):
    meta = api(f"repos/{repo}/git/ref/heads/main")
    if not isinstance(meta, dict):
        raise Recusado("resposta de main inválida")
    obj = meta.get("object")
    if (
        meta.get("ref") != "refs/heads/main"
        or not isinstance(obj, dict)
        or obj.get("type") != "commit"
        or not isinstance(obj.get("sha"), str)
        or not SHA.fullmatch(obj["sha"])
    ):
        raise Recusado("referência main inválida")
    return obj["sha"]


def autorizar(api, repo, evento, ref, sha, id_evento="", tentativa="", automatico=""):
    if not isinstance(repo, str) or not REPO.fullmatch(repo):
        raise Recusado("repositório inválido")
    if not isinstance(sha, str) or not SHA.fullmatch(sha):
        raise Recusado("SHA obrigatório: 40 caracteres hexadecimais")
    if ref != "refs/heads/main":
        raise Recusado("publicação apenas a partir da main")
    if evento == "workflow_run":
        if (automatico != "true" or not re.fullmatch(r"[1-9][0-9]*", id_evento)
                or not re.fullmatch(r"[1-9][0-9]*", tentativa)):
            raise Recusado("publicação automática não habilitada ou evento CI inválido")
    elif evento != "workflow_dispatch":
        raise Recusado("evento de publicação inválido")

    if main_head(api, repo) != sha:
        raise Recusado("SHA não é a ponta atual da main")

    # Não filtrar por sucesso: um sucesso antigo não supera uma execução
    # mais recente ainda pendente, cancelada ou reprovada para o mesmo SHA.
    query = urlencode({"branch": "main", "head_sha": sha, "event": "push", "per_page": 100})
    resposta = api(f"repos/{repo}/actions/workflows/ci.yml/runs?{query}")
    if not isinstance(resposta, dict):
        raise Recusado("resposta da CI inválida")
    runs = resposta.get("workflow_runs")
    total = resposta.get("total_count")
    if (
        not isinstance(runs, list)
        or not runs
        or type(total) is not int
        or total != len(runs)
        or not all(isinstance(r, dict) and type(r.get("id")) is int
                   and type(r.get("run_number")) is int
                   and type(r.get("run_attempt")) is int
                   and r["id"] > 0 and r["run_number"] > 0 and r["run_attempt"] > 0
                   for r in runs)
    ):
        raise Recusado("histórico da CI ausente, inválido ou incompleto")

    # run_number aumenta a cada nova execução do workflow; rerun mantém
    # número/ID e aumenta run_attempt. Conferir o estado corrente.
    mais_recente = max(runs, key=lambda r: r["run_number"])
    if (len({r["id"] for r in runs}) != len(runs)
            or len({r["run_number"] for r in runs}) != len(runs)):
        raise Recusado("resposta da CI ambígua")
    for r in runs:
        if not (
            r.get("head_sha") == sha
            and r.get("head_branch") == "main"
            and r.get("event") == "push"
            and r.get("path") == WORKFLOW
            and isinstance(r.get("head_repository"), dict)
            and r["head_repository"].get("full_name") == repo
            and isinstance(r.get("repository"), dict)
            and r["repository"].get("full_name") == repo
        ):
            raise Recusado("CI de origem incompatível")
    if evento == "workflow_run" and (str(mais_recente["id"]) != id_evento
                                     or str(mais_recente["run_attempt"]) != tentativa):
        raise Recusado("evento não corresponde à CI mais recente")
    if mais_recente.get("status") != "completed" or mais_recente.get("conclusion") != "success":
        raise Recusado("CI mais recente da main não foi aprovada")
    if main_head(api, repo) != sha:
        raise Recusado("main avançou durante a verificação")
    return sha


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--sha", required=True)
    args = p.parse_args()
    try:
        sha = autorizar(
            consultar,
            os.environ.get("GITHUB_REPOSITORY", ""),
            os.environ.get("GITHUB_EVENT_NAME", ""),
            os.environ.get("GITHUB_REF", ""),
            args.sha,
            os.environ.get("CI_RUN_ID", ""),
            os.environ.get("CI_RUN_ATTEMPT", ""),
            os.environ.get("DEPLOY_AUTOMATICO", ""),
        )
    except Recusado as exc:
        print(f"Release recusado: {exc}", file=sys.stderr)
        return 1
    print(sha)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
