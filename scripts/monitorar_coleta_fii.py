#!/usr/bin/env python3
"""Triagem offline de manifestos FII por competência; não consulta nem altera bancos."""
import argparse
from datetime import date, datetime, timezone
import json
from pathlib import Path
from zoneinfo import ZoneInfo
import re

RESULTADOS = {"APLICADA", "CLASSE_AUSENTE", "PAR_INCOMPLETO",
              "FALHA_COLETA", "FALHA_LEITURA", "FALHA_GRAVACAO"}
TIPOS = ("mensal", "trimestral")
MAX_BYTES = 64 * 1024 * 1024


def mes_valido(valor):
    if not isinstance(valor, str) or not re.fullmatch(r"\d{4}-(0[1-9]|1[0-2])", valor):
        raise ValueError("Competência inválida")
    date.fromisoformat(valor + "-01")
    return valor


def instante(valor):
    dt = datetime.fromisoformat(valor)
    if dt.tzinfo is None:
        raise ValueError("Data de tentativa sem fuso")
    return dt.astimezone(timezone.utc)


def validar(linha):
    if (type(linha["id"]) is not int or linha["id"] < 1
            or not re.fullmatch(r"[A-Z]{4}\d{2}", linha["ticker"])
            or not re.fullmatch(r"\d{14}", linha["cnpj_classe"])
            or type(linha["ano"]) is not int or not 2016 <= linha["ano"] <= 9999
            or linha["resultado"] not in RESULTADOS):
        raise ValueError("Identidade ou resultado inválido no manifesto")
    instante(linha["iniciado_em"])
    d = linha["detalhe"]
    if not isinstance(d, dict) or d.get("versao") != 2:
        raise ValueError("Versão do manifesto não suportada")
    date.fromisoformat(d["dataAvaliacao"])
    if "recorte" in d:
        for tipo in TIPOS:
            for mes in d["recorte"][tipo]:
                mes_valido(mes)
                if int(mes[:4]) != linha["ano"]:
                    raise ValueError("Recorte fora do ano")
    return linha


def ler(path):
    with path.open("rb") as f:
        conteudo = f.read(MAX_BYTES + 1)
    if len(conteudo) > MAX_BYTES:
        raise ValueError("Exportação excede o limite; reduza os anos")
    linhas = [validar(json.loads(linha)) for linha in conteudo.splitlines() if linha.strip()]
    if len({l["id"] for l in linhas}) != len(linhas):
        raise ValueError("Identificadores duplicados na exportação")
    return linhas


def cobertura(linha, competencia, tipo):
    """Observação da fonte desta tentativa, não vigência financeira."""
    d = linha["detalhe"]
    c = d.get("cobertura" + tipo.capitalize())
    if c is None:
        return {"situacao": "NAO_VERIFICADA", "versoes": []}
    versoes = sorted({i["versao"] for i in c["informes"]
                      if date.fromisoformat(i["competencia"]).isoformat()[:7] == competencia})
    lacunas = [mes_valido(m) for m in c["lacunas"]]
    if competencia in lacunas and versoes:
        raise ValueError("Cobertura contraditória")
    if any(type(v) is not int or v < 1 for v in versoes):
        raise ValueError("Versão de informe inválida")
    situacao = "INFORME_OBSERVADO" if versoes else (
        "LACUNA" if competencia in lacunas else "NAO_VERIFICADA")
    return {"situacao": situacao, "versoes": versoes}


def enquadra(linha, competencia, tipo):
    d = linha["detalhe"]
    if "recorte" in d:
        return competencia in d["recorte"][tipo]
    # Um arquivo anual falho anterior ao mês-alvo não prova uma tentativa
    # daquele recorte futuro. Informes já observados entram mesmo antes da virada.
    return d["dataAvaliacao"][:7] > competencia or (
        cobertura(linha, competencia, tipo)["situacao"] != "NAO_VERIFICADA")


def conflito(linha, competencia, tipo):
    d = linha["detalhe"]
    grupos = [("conflitosMensais", "competencia")] if tipo == "mensal" else [
        ("conflitosTrimestrais", "dataReferencia"), ("conflitosResultados", "dataReferencia")]
    encontrados = []
    for chave, campo in grupos:
        itens = d.get(chave, [])
        if chave == "conflitosTrimestrais" and not itens and d.get("conflitoTrimestral"):
            itens = [d["conflitoTrimestral"]]
        for item in itens:
            if date.fromisoformat(item[campo]).isoformat()[:7] == competencia:
                encontrados.append({"id_tentativa": linha["id"], "tipo": chave, "versao": item["versao"]})
    return encontrados


def resumo_tentativa(linha, competencia, tipo):
    d = linha["detalhe"]
    fonte = d.get("fonte" + tipo.capitalize()) or {}
    return {"id": linha["id"], "iniciada_em": instante(linha["iniciado_em"]).isoformat(),
            "resultado": linha["resultado"], "recorte": "seletivo" if "recorte" in d else "anual",
            "reutilizado_de": d.get("reutilizadoDe"), "hash_fonte": fonte.get("sha256"),
            "origem": fonte.get("origem"), "coletado_em": fonte.get("coletadoEm"),
            **cobertura(linha, competencia, tipo)}


def relatorio(linhas, tickers, competencia, tipo, agora, max_dias):
    mes_valido(competencia)
    if tipo == "trimestral" and int(competencia[-2:]) % 3:
        raise ValueError("Competência trimestral deve encerrar trimestre")
    if competencia >= agora.astimezone(ZoneInfo("America/Sao_Paulo")).strftime("%Y-%m"):
        raise ValueError("Selecione competência encerrada")
    registros = []
    for ticker in tickers:
        classe_ano = [l for l in linhas if l["ticker"] == ticker and l["ano"] == int(competencia[:4])]
        if len({l["cnpj_classe"] for l in classe_ano}) > 1:
            raise ValueError("Ticker/ano com mais de uma identidade")
        disponiveis = sorted((l for l in classe_ano if instante(l["iniciado_em"]) <= agora),
                             key=lambda l: (instante(l["iniciado_em"]), l["id"]), reverse=True)
        recortes = [l for l in disponiveis if enquadra(l, competencia, tipo)]
        aplicadas = [l for l in recortes if l["resultado"] == "APLICADA"
                     and cobertura(l, competencia, tipo)["situacao"] == "INFORME_OBSERVADO"]
        ultima = resumo_tentativa(recortes[0], competencia, tipo) if recortes else None
        sucesso = resumo_tentativa(aplicadas[0], competencia, tipo) if aplicadas else None
        idade = (agora - instante(aplicadas[0]["iniciado_em"])).total_seconds() / 86400 if aplicadas else None
        conflitos = [c for l in disponiveis for c in conflito(l, competencia, tipo)]
        alertas = []
        if ultima is None:
            alertas.append("SEM_TENTATIVA")
        elif ultima["resultado"] not in {"APLICADA", "CLASSE_AUSENTE"}:
            alertas.append("FALHA_NA_ULTIMA_TENTATIVA")
        elif ultima["resultado"] == "CLASSE_AUSENTE":
            alertas.append("CLASSE_AUSENTE_NA_ULTIMA_TENTATIVA")
        elif ultima["situacao"] != "INFORME_OBSERVADO":
            alertas.append(ultima["situacao"])
        if sucesso is None:
            alertas.append("SEM_APLICACAO_REGISTRADA_DO_RECORTE")
        elif idade > max_dias:
            alertas.append("APLICACAO_ACIMA_LIMITE_OPERACIONAL")
        if conflitos:
            alertas.append("CONFLITOS_REGISTRADOS_REQUEREM_TRIAGEM")
        registros.append({"ticker": ticker, "ultima_tentativa": ultima,
                          "ultima_aplicacao_com_informe": sucesso,
                          "idade_aplicacao_dias": round(idade, 2) if idade is not None else None,
                          "conflitos_registrados": conflitos, "alertas": alertas})
    return {"formato": 1, "avaliado_em": agora.isoformat(), "competencia": competencia,
            "periodicidade": tipo, "limite_dias_aplicacao": max_dias,
            "escopo": "exportacao_local; cobertura_integral_e_vigencia_nao_verificadas",
            "registros": registros}


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--manifestos", required=True, type=Path)
    p.add_argument("--ticker", action="append", required=True)
    p.add_argument("--competencia", required=True)
    p.add_argument("--periodicidade", choices=TIPOS, required=True)
    p.add_argument("--avaliado-em", required=True, help="ISO 8601 com fuso")
    p.add_argument("--limite-dias", required=True, type=int)
    args = p.parse_args()
    if not 1 <= args.limite_dias <= 3650 or len(set(args.ticker)) != len(args.ticker) or any(
            not re.fullmatch(r"[A-Z]{4}\d{2}", t) for t in args.ticker):
        p.error("Seleção de ticker ou limite de dias inválido")
    try:
        resultado = relatorio(ler(args.manifestos), args.ticker, args.competencia, args.periodicidade,
                             instante(args.avaliado_em), args.limite_dias)
    except (ValueError, TypeError, KeyError, AttributeError, OverflowError, OSError) as exc:
        p.exit(2, f"Exportação/seleção inválida ({type(exc).__name__}); nenhuma conclusão emitida\n")
    print(json.dumps(resultado, ensure_ascii=False, indent=2))
    return 1 if any(r["alertas"] for r in resultado["registros"]) else 0


if __name__ == "__main__":
    raise SystemExit(main())
