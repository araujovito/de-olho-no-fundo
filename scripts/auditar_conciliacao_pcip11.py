#!/usr/bin/env python3
"""Diagnóstico local, não publicável: dois perfis fixados do PCIP11, junho e setembro/2026."""
import argparse
import collections
import dataclasses
from decimal import Decimal
import hashlib
import json
import pathlib
import re
import subprocess
import zipfile

from auditar_chave_mxrf11 import linhas_zip, registro_cri

CNPJ = "28729197000113"
DATA = "2026-09-30"
COMPETENCIA_CRI = "2026-09-01"
HASHES = {
    "fii": "7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe",
    "cri": "46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a",
    "pdf": "318c1db5ad10c6923ee80e270cfdcfc5c5bfdc9de46cb2f437db41c05b121a03",
}
CODIGO = re.compile(r"(?<![A-Z0-9])\d{2}[A-L]\d{7}(?![A-Z0-9])")
ANCORA = re.compile(r"^\s*(\d+)\s+(.*?)\s+(\d+[,\.]\d)\s+(\d+[,\.]\d)%")
MARGEM = Decimal("50000")  # Uma casa decimal de R$ milhões no relatório, não aproximação de identidade.
# Alias documentado por Companhia_Emissora no CSV geral CRI de setembro.
# A última coluna é o registro lógico usado como referência de identidade institucional.
ALIASES = {
    "Opea": ("02773542000122", 335),
    "Província": ("04200649000107", 11160),
    "Riza": ("08769451000108", 12630),
    "Habitasec": ("09304427000158", 16349),
    "Bari": ("10608405000160", 17910),
    "Vert": ("25005683000109", 20285),
    "Canal": ("41811375000119", 22741),
    "Leverage": ("48415978000140", 24134),
}


@dataclasses.dataclass(frozen=True)
class Perfil:
    referencia: str
    competencia_cri: str
    mes_pdf: str
    documento: int
    hash_pdf: str
    primeira_pagina: int
    ultima_pagina: int
    codigos_pdf: int
    estruturadas_pdf: int
    mtm_cri_milhoes: Decimal
    mtm_estruturadas_milhoes: Decimal
    lotes_cri_fii: int
    linhas_fii: int
    valor_cri_fii: Decimal
    valor_carteira_fii: Decimal
    registros_alias: dict[str, int]


PERFIS = {
    "2026-09": Perfil(
        DATA, COMPETENCIA_CRI, "Setembro 2026", 1356052, HASHES["pdf"],
        13, 18, 88, 5, Decimal("1223.0"), Decimal("218.6"),
        165, 179, Decimal("1212530594.59"), Decimal("1599599903.24"),
        {a: r for a, (_, r) in ALIASES.items()},
    ),
    "2026-06": Perfil(
        "2026-06-30", "2026-06-01", "Junho 2026", 1261593,
        "407bd082f9035f108afbef306bc45929dd8723d176a1da1cc9535e8fac22115c",
        11, 16, 81, 5, Decimal("1140.0"), Decimal("212.4"),
        144, 158, Decimal("1130104109.78"), Decimal("1571734160.00"),
        {"Opea": 332, "Província": 11157, "Riza": 12627, "Habitasec": 16346,
         "Bari": 17907, "Vert": 20282, "Canal": 22738, "Leverage": 24131},
    ),
}
PADRAO = PERFIS["2026-09"]


@dataclasses.dataclass(frozen=True)
class Lote:
    registro: int
    codigo: str | None
    cnpj_informado: str
    chave: tuple[str, int, int] | None
    valor: Decimal


@dataclasses.dataclass(frozen=True)
class Declaracao:
    pagina: int
    linha_texto: int
    numero_tabela: int
    codigo: str
    alias: str
    valor_milhoes: Decimal


def cnpj_validado(texto):
    if not re.fullmatch(r"(?:\d{1,14}|\d{2}\.\d{3}\.\d{3}/\d{4}-\d{2})", texto):
        return None
    d = re.sub(r"\D", "", texto).zfill(14)
    if len(set(d)) == 1:
        return None
    base = d[:12]
    for pesos in ([5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2],
                  [6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2]):
        resto = sum(int(a)*b for a, b in zip(base, pesos)) % 11
        base += str(0 if resto < 2 else 11-resto)
    return d if d == base else None


def chave_fii(r):
    cnpj = cnpj_validado(r["CNPJ_Emissor"])
    e, s = r["Emissao"], r["Serie"]
    if not cnpj or not e.isdecimal() or not s.isdecimal() or int(e) < 1 or int(s) < 1:
        return None
    return cnpj, int(e), int(s)


def ler_fii(path, perfil=PADRAO):
    with zipfile.ZipFile(path) as z:
        geral = [(i, r) for i, r in linhas_zip(z, "inf_trimestral_fii_geral_2026.csv")
                 if cnpj_validado(r["CNPJ_Fundo_Classe"]) == CNPJ and r["Data_Referencia"] == perfil.referencia]
        if len(geral) != 1 or geral[0][1]["Versao"] != "1":
            raise ValueError("informe trimestral não é a versão conferida")
        pos = []
        linhas = 0
        total = Decimal(0)
        for i, r in linhas_zip(z, "inf_trimestral_fii_ativo_2026.csv"):
            if cnpj_validado(r["CNPJ_Fundo_Classe"]) != CNPJ or r["Data_Referencia"] != perfil.referencia:
                continue
            if r["Versao"] != "1":
                raise ValueError("posição de versão inesperada")
            linhas += 1
            total += Decimal(r["Valor"])
            if r["Tipo"] != "CRI/CRA":
                continue
            codigos = CODIGO.findall(r["Emissor"])
            pos.append(Lote(i, codigos[0] if len(codigos) == 1 else None,
                            r["CNPJ_Emissor"], chave_fii(r), Decimal(r["Valor"])))
    if (len(pos), linhas, sum(x.valor for x in pos), total) != (
            perfil.lotes_cri_fii, perfil.linhas_fii, perfil.valor_cri_fii, perfil.valor_carteira_fii):
        raise ValueError("posição trimestral fora da amostra conferida")
    return pos, {"registro_geral": geral[0][0], "entrega": geral[0][1]["Data_Entrega"],
                 "total_carteira_reais": total, "linhas_carteira": linhas}


def ler_paginas(texto, perfil=PADRAO):
    paginas = texto.split("\f")
    if len(paginas) != perfil.ultima_pagina - perfil.primeira_pagina + 2 or paginas[-1].strip():
        raise ValueError(f"perfil documental exige as seis páginas {perfil.primeira_pagina} a {perfil.ultima_pagina}")
    declaracoes, estruturadas = [], []
    numeros = []
    for pagina, p in enumerate(paginas[:-1], perfil.primeira_pagina):
        if not all(t in p for t in ("Detalhamento de Ativos", "Código B3", "Montante", "MTM")):
            raise ValueError(f"cabeçalho inesperado na página {pagina}")
        linhas = p.splitlines()
        ancoras = [(i, ANCORA.match(l)) for i, l in enumerate(linhas) if ANCORA.match(l)]
        codigos_usados = []
        for j, (i, m) in enumerate(ancoras):
            n = ancoras[j+1][0] if j+1 < len(ancoras) else len(linhas)
            trecho = linhas[i:n]
            numero = int(m[1])
            numeros.append(numero)
            valor = Decimal(m[3].replace(",", "."))
            codigos = CODIGO.findall("\n".join(trecho))
            if numero > perfil.codigos_pdf:
                if codigos:
                    raise ValueError("código inesperado em operação estruturada")
                estruturadas.append({"numero_tabela": numero, "pagina": pagina, "valor_milhoes": valor})
                continue
            if len(codigos) != 1:
                raise ValueError(f"código ausente ou ambíguo na página {pagina}, linha {numero}")
            codigo = codigos[0]
            linha = next(l for l in trecho if codigo in l)
            alias = linha.split(codigo)[0].strip().split()[-1]
            if alias not in ALIASES:
                raise ValueError(f"alias não validado: {alias}")
            codigos_usados.append(codigo)
            declaracoes.append(Declaracao(pagina, i+1, numero, codigo, alias, valor))
        if collections.Counter(codigos_usados) != collections.Counter(CODIGO.findall(p)):
            raise ValueError(f"código fora de posição numerada na página {pagina}")
    if (numeros != list(range(1, perfil.codigos_pdf + perfil.estruturadas_pdf + 1))
            or len({r.codigo for r in declaracoes}) != perfil.codigos_pdf):
        raise ValueError("linhas numeradas ou códigos da amostra não conferem")
    if sum(x.valor_milhoes for x in declaracoes) != perfil.mtm_cri_milhoes:
        raise ValueError("total de CRI gerencial fora da amostra")
    if sum(x["valor_milhoes"] for x in estruturadas) != perfil.mtm_estruturadas_milhoes:
        raise ValueError("total de operações estruturadas fora da amostra")
    return declaracoes, estruturadas


def ler_pdf(path, perfil=PADRAO):
    def texto(inicio, fim):
        return subprocess.run(["pdftotext", "-f", str(inicio), "-l", str(fim), "-layout", str(path), "-"],
                              check=True, capture_output=True).stdout.decode("utf-8")
    capa = texto(1, 2)
    if not all(t in capa for t in ("PCIP11", perfil.mes_pdf, "28.729.197/0001-13")):
        raise ValueError("identidade ou data-base gerencial não conferida")
    return ler_paginas(texto(perfil.primeira_pagina, perfil.ultima_pagina), perfil)


def provas_aliases(path, perfil=PADRAO):
    saida = {}
    por_registro = {r: (alias, ALIASES[alias][0]) for alias, r in perfil.registros_alias.items()}
    with zipfile.ZipFile(path) as z:
        for i, r in linhas_zip(z, "inf_mensal_cri_geral_2026.csv", literal=True):
            if i not in por_registro:
                continue
            alias, cnpj = por_registro[i]
            if cnpj_validado(r["CNPJ_Emissora"]) != cnpj or r["Data_Referencia"] != perfil.competencia_cri:
                raise ValueError("prova de alias documental divergente")
            saida[alias] = {"cnpj": cnpj, "registro_geral": i, "nome_informado": r["Companhia_Emissora"]}
    if set(saida) != set(ALIASES):
        raise ValueError("prova de alias documental incompleta")
    return saida


def associar(posicoes, declaracoes, por_codigo, por_chave, provas):
    grupos = collections.defaultdict(list)
    op_pdf = collections.defaultdict(list)
    chaves_fii = collections.defaultdict(set)
    for p in posicoes:
        # Lotes sem código permanecem isolados; nunca agrupar por nome/chave parcial.
        grupo = p.codigo if p.codigo is not None else f"SEM_CODIGO_REGISTRO_{p.registro}"
        grupos[grupo].append(p)
        if p.chave is not None:
            chaves_fii[p.chave].add(grupo)
    for l in declaracoes:
        op_pdf[l.codigo].append(l)

    resultado = []
    for codigo, lotes in sorted(grupos.items()):
        valor = sum(p.valor for p in lotes)
        chaves = {p.chave for p in lotes}
        chave = next(iter(chaves)) if len(chaves) == 1 else None
        rel = op_pdf[codigo]
        chaves_cri = por_codigo.get(codigo, set())
        codigos_cri = por_chave.get(chave, set()) if chave else set()
        prova = provas.get((chave, codigo), [])
        diferenca = valor - rel[0].valor_milhoes * 1_000_000 if len(rel) == 1 else None
        problemas = []
        if lotes[0].codigo is None:
            problemas.append("sem_codigo_fii")
        if chave is None:
            problemas.append("chave_fii_incompleta_ou_divergente")
        elif chaves_fii[chave] != {codigo}:
            problemas.append("colisao_chave_fii")
        if not rel:
            problemas.append("sem_relatorio")
        elif len(rel) > 1:
            problemas.append("colisao_codigo_relatorio")
        elif chave and ALIASES[rel[0].alias][0] != chave[0]:
            problemas.append("divergencia_emissor_relatorio")
        if not chaves_cri or not codigos_cri:
            problemas.append("chave_ou_codigo_registro_ausente")
        elif chaves_cri != {chave} or codigos_cri != {codigo} or len(prova) != 1:
            problemas.append("divergencia_ou_colisao_registro")
        if diferenca is not None and abs(diferenca) > MARGEM:
            problemas.append("divergencia_valor")
        resultado.append({"codigo": lotes[0].codigo, "chave_fii": chave,
                          "valor_fii_reais": valor, "lotes": [dataclasses.asdict(x) for x in lotes],
                          "relatorio": [dataclasses.asdict(x) for x in rel],
                          "diferenca_fii_menos_mtm_reais": diferenca,
                          "chaves_cri_por_codigo": sorted(chaves_cri),
                          "codigos_cri_por_chave": sorted(codigos_cri),
                          "provas_cri_chave_codigo": prova,
                          "provas_cri_por_codigo": [
                              {"chave": k, "registros": provas.get((k, codigo), [])}
                              for k in sorted(chaves_cri)],
                          "provas_cri_por_chave": [
                              {"codigo": c, "registros": provas.get((chave, c), [])}
                              for c in sorted(codigos_cri)],
                          "problemas": problemas,
                          "estado": "candidato_estrito" if not problemas else "nao_conciliado"})
    return resultado


def auditar(fii, cri, pdf, competencia="2026-09"):
    perfil = PERFIS[competencia]
    hashes = {**HASHES, "pdf": perfil.hash_pdf}
    for k, p in (("fii", fii), ("cri", cri), ("pdf", pdf)):
        if hashlib.sha256(p.read_bytes()).hexdigest() != hashes[k]:
            raise ValueError(f"hash da fonte {k} mudou; revisão obrigatória")
    posicoes, meta_fii = ler_fii(fii, perfil)
    declaracoes, estruturadas = ler_pdf(pdf, perfil)
    por_codigo, por_chave, provas = registro_cri(cri, perfil.competencia_cri)
    resultado = associar(posicoes, declaracoes, por_codigo, por_chave, provas)
    estritos = [r for r in resultado if r["estado"] == "candidato_estrito"]
    total = sum(x.valor for x in posicoes)
    valor_estrito = sum(x["valor_fii_reais"] for x in estritos)
    return {
        "escopo": "auditoria candidata sem publicação e sem inferência de devedor",
        "ticker": "PCIP11", "cnpj": CNPJ, "referencia_fii": perfil.referencia, "versao_fii": 1,
        "relatorio_fnet": perfil.documento, "competencia_cri": perfil.competencia_cri, "sha256": hashes,
        "metadados_fii": meta_fii, "provas_aliases": provas_aliases(cri, perfil),
        "lotes_cri_cra": len(posicoes), "grupos_fii": len(resultado),
        "codigos_relatorio_cri": len(declaracoes),
        "total_mtm_cri_milhoes": sum(x.valor_milhoes for x in declaracoes),
        "estruturadas_excluidas": estruturadas,
        "total_cri_cra_fii_reais": total,
        "quantidade_codigos_candidatos_estritos": len(estritos),
        "quantidade_lotes_candidatos_estritos": sum(len(x["lotes"]) for x in estritos),
        "valor_candidato_estrito_reais": valor_estrito,
        "fracao_valor_cri_cra_candidato": valor_estrito/total if total else None,
        "codigos_pdf_sem_lote": sorted({x.codigo for x in declaracoes} -
                                      {x.codigo for x in posicoes if x.codigo}),
        "problemas_nao_exclusivos": dict(collections.Counter(
            p for r in resultado for p in r["problemas"])),
        "grupos": resultado,
    }


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--competencia", choices=PERFIS, default="2026-09")
    for k in HASHES:
        cli.add_argument("--"+k, required=True, type=pathlib.Path)
    args = cli.parse_args()
    print(json.dumps(auditar(args.fii, args.cri, args.pdf, args.competencia), default=str, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
