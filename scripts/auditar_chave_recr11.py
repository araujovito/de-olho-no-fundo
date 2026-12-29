#!/usr/bin/env python3
"""Auditoria documental RECR11 setembro/2026. Não publica links nem classifica risco."""
import argparse
import collections
import hashlib
import json
import pathlib
import re
import subprocess
import zipfile
from decimal import Decimal

from auditar_chave_mxrf11 import cnpj, numero, chave_completa, linhas_zip, registro_cri

CNPJ = "28152272000126"
REFERENCIA = "2026-09-30"
COMPETENCIA = "2026-09-01"
DOCUMENTO = 1342523
HASHES = {
    "fii_trimestral": "7da4019cd15f285e1ce58b94cabc38ef83fc86e5c612061e64a00e57f09a0cfe",
    "fii_mensal": "560adc15b4ac316057b70ec9200816fb4ffcc244004582e5ad9707fafd81c91d",
    "cri": "46358651f34e60f41ddeea6e5c32707f96a57edda5f3b3a6748a1ded9a832b0a",
    "cra": "f298d747f265f87db6dcd5f9aaf5e5063ca20fc266d8729ce06dd61b3fe0a96b",
    "pdf": "09a54da9b2127e0210324aaa810823e08ccd4ece6c10d0324654f8f57e59f294",
}
CODIGO = re.compile(r"(?<![0-9A-Z])([0-9]{2}[A-L][0-9]{7}|CRA[0-9A-Z]{8})(?![0-9A-Z])")
LINHA = re.compile(r"^\s*(\S.*?)\s{2,}([0-9]{2}[A-L][0-9]{7})\b")
VALOR = re.compile(r"(?<![\d.])(\d{1,3}(?:\.\d{3})*|\d+)\s+\d+,\d+%\s*$")
IMPRESSO = Decimal("2303826886")
SOMA_PDF = Decimal("2303826888")
TOTAL_MENSAL = Decimal("2303826886.37")
TOTAL_TRIMESTRAL = Decimal("2214069365.75")

# Mapeamento restrito à amostra. Cada nome e CNPJ é conferido no registro geral
# do certificado correspondente; não se usa o alias para criar ligação.
ALIASES_CONFERIDOS = {
    "Opea": ("02773542000122", "Opea Securtizadora"),
    "Riza": ("08769451000108", "RIZA SECURITIZADORA S.A."),
    "Província": ("04200649000107", "Companhia Província de Securitização"),
    "Habitasec": ("09304427000158", "HABITASEC SECURITIZADORA S.A."),
    "Canal": ("41811375000119", "CANAL COMPANHIA DE SECURITIZAÇÃO"),
    "Travessia": ("26609050000164", "Travessia Securitizadora S.A"),
    "Braz.Securities": ("03767538000114", "BSEC COMPANHIA DE SECURITIZAÇÃO"),
}


def parse_portfolio(paginas):
    """O perfil tem coluna IF e valor em R$ inteiros; não extrai texto de devedor."""
    if len(paginas) != 3:
        raise ValueError("páginas da carteira não conferidas")
    resultado = {}
    contagens = []
    for pagina, texto in enumerate(paginas, 5):
        if not all(t in texto for t in ["PORTFÓLIO", "Código ativo", "Valor", "setembro de 2026"]):
            raise ValueError(f"cabeçalho fora do perfil: página {pagina}")
        n = 0
        for i, linha in enumerate(texto.splitlines(), 1):
            if not CODIGO.search(linha):
                continue
            m, valor = LINHA.match(linha), VALOR.search(linha)
            if not m or not valor or CODIGO.findall(linha) != [m[2]]:
                raise ValueError(f"linha da carteira não lida: p.{pagina}/{i}")
            if m[2] in resultado:
                raise ValueError("código repetido no relatório")
            resultado[m[2]] = {"pagina": pagina, "linha": i, "alias_relatorio": m[1],
                                "valor_reais": Decimal(valor[1].replace(".", ""))}
            n += 1
        contagens.append(n)
    if contagens != [36, 39, 24] or sum(x["valor_reais"] for x in resultado.values()) != SOMA_PDF:
        raise ValueError("quantidade ou soma de linhas diferente da amostra")
    totais = [VALOR.search(linha) for linha in paginas[-1].splitlines() if re.match(r"^Total CRI\s{2,}", linha)]
    if len(totais) != 1 or not totais[0] or Decimal(totais[0][1].replace(".", "")) != IMPRESSO:
        raise ValueError("total impresso diferente da amostra")
    return resultado


def ler_pdf(path):
    bruto = subprocess.run(["pdftotext", "-f", "4", "-l", "7", "-layout", str(path), "-"],
                           capture_output=True, check=True).stdout.decode("utf-8")
    paginas = bruto.split("\f")
    if len(paginas) != 5 or paginas[-1].strip():
        raise ValueError("paginação inesperada")
    if not re.search(r"CRIs:\s*R\$\s*2\.303\.826\.886\b", paginas[0]):
        raise ValueError("total da alocação do relatório divergente")
    return parse_portfolio(paginas[1:4])


def linha_unica(z, nome, data):
    linhas = [(i, r) for i, r in linhas_zip(z, nome)
              if cnpj(r["CNPJ_Fundo_Classe"]) == CNPJ and r["Data_Referencia"] == data]
    if len(linhas) != 1 or linhas[0][1]["Versao"] != "1":
        raise ValueError(f"versão ou identidade não conferida: {nome}")
    return linhas[0]


def ler_trimestral(path, referencia=REFERENCIA):
    esperado = {
        "2026-06-30": (311, 100, Decimal("2143412181.65"), "2026-08-13"),
        REFERENCIA: (322, 99, TOTAL_TRIMESTRAL, "2026-11-13"),
    }[referencia]
    lotes = collections.defaultdict(list)
    with zipfile.ZipFile(path) as z:
        i, geral = linha_unica(z, "inf_trimestral_fii_geral_2026.csv", referencia)
        if geral["Codigo_ISIN"] != "BRRECRCTF004" or geral["Data_Entrega"] != esperado[3]:
            raise ValueError("cabeçalho trimestral não conferido")
        for n, r in linhas_zip(z, "inf_trimestral_fii_ativo_2026.csv"):
            if cnpj(r["CNPJ_Fundo_Classe"]) != CNPJ or r["Data_Referencia"] != referencia:
                continue
            if r["Versao"] != "1":
                raise ValueError("versão de posição não conferida")
            if r["Tipo"] != "CRI/CRA":
                continue
            codigos = CODIGO.findall(r["Emissor"])
            if len(codigos) != 1 or codigos[0].startswith("CRA"):
                raise ValueError("código literal ausente, ambíguo ou tipo fora da amostra")
            chave = (cnpj(r["CNPJ_Emissor"]), numero(r["Emissao"]), numero(r["Serie"]))
            lotes[codigos[0]].append({"registro_fii": n, "chave": chave,
                                     "quantidade": Decimal(r["Quantidade"]),
                                     "valor_reais": Decimal(r["Valor"])})
        if len(lotes) != esperado[1] or sum(map(len, lotes.values())) != esperado[0]:
            raise ValueError("contagem trimestral não conferida")
        if sum(l["valor_reais"] for ls in lotes.values() for l in ls) != esperado[2]:
            raise ValueError("total trimestral diferente da amostra")
    return i, geral["Data_Entrega"], lotes


def ler_mensal(path):
    with zipfile.ZipFile(path) as z:
        n, geral = linha_unica(z, "inf_mensal_fii_geral_2026.csv", COMPETENCIA)
        i, ativo = linha_unica(z, "inf_mensal_fii_ativo_passivo_2026.csv", COMPETENCIA)
        c, compl = linha_unica(z, "inf_mensal_fii_complemento_2026.csv", COMPETENCIA)
        valor = Decimal(ativo["CRI_CRA"])
        if geral["Codigo_ISIN"] != "BRRECRCTF004" or valor != TOTAL_MENSAL:
            raise ValueError("total ou identidade mensal diferente da amostra")
        return {"competencia": COMPETENCIA, "versao": 1, "entrega": geral["Data_Entrega"],
                "registro_geral": n, "registro_ativo_passivo": i, "registro_complemento": c,
                "cri_cra_reais": valor, "patrimonio_liquido_reais": Decimal(compl["Patrimonio_Liquido"]),
                "valor_ativo_reais": Decimal(compl["Valor_Ativo"])}


def comparar(codigo, lotes, linha, por_codigo, provas):
    chaves = por_codigo.get(codigo, set())
    evidencias = [{"chave": chave, **p} for chave in sorted(chaves)
                  for p in provas.get((chave, codigo), [])]
    encontrados = []
    for lote in lotes:
        if not chaves:
            estado = "sem_registro_cri"
        elif len(evidencias) != 1:
            estado = "codigo_ambiguo"
        elif lote["chave"] not in chaves or not chave_completa(lote["chave"]):
            estado = "chave_divergente"
        else:
            estado = "confirmado_codigo_chave"
        encontrados.append({**lote, "estado_registro": estado})
    saldo = sum(x["valor_reais"] for x in lotes)
    diferenca = linha["valor_reais"] - saldo
    return {"codigo": codigo, "relatorio": linha, "lotes": encontrados,
            "quantidade_cvm": sum(x["quantidade"] for x in lotes),
            "valor_cvm_reais": saldo, "diferenca_pdf_menos_cvm_reais": diferenca,
            "valor_compativel_arredondamento_real": abs(diferenca) <= Decimal("0.50"),
            "registros_cri_candidatos": evidencias}


def classificar_alias(grupo, gerais):
    alias = grupo["relatorio"]["alias_relatorio"]
    esperado = ALIASES_CONFERIDOS.get(alias)
    provas = grupo["registros_cri_candidatos"]
    if esperado is None or len(provas) != 1:
        return {"estado": "nao_validado"}
    p = provas[0]
    g = gerais.get(p["registro_geral"])
    if g is None or g["Data_Referencia"] != COMPETENCIA:
        return {"estado": "nao_validado"}
    c = cnpj(g["CNPJ_Emissora"])
    if (c, g["Companhia_Emissora"]) != esperado:
        return {"estado": "divergente", "cnpj_cadastro": c, "nome_cadastro": g["Companhia_Emissora"]}
    if g["Codigo_Identificacao_Certificado"] != p["certificado"] or numero(g["Versao"]) != p["versao"]:
        return {"estado": "nao_validado"}
    evidencia = {"estado": "conferido", "cnpj_cadastro": c,
                 "nome_cadastro": g["Companhia_Emissora"], "registro_geral": p["registro_geral"]}
    if alias == "Braz.Securities":
        # O nome histórico explícito é comprovado no MESMO certificado e CNPJ,
        # não presumido a partir do acrônimo BSEC ou de uma sucessão de emissor.
        antigos = [(i, r) for i, r in gerais.items()
                   if r["Data_Referencia"] == "2026-06-01" and cnpj(r["CNPJ_Emissora"]) == c
                   and r["Codigo_Identificacao_Certificado"] == p["certificado"]]
        if not antigos:
            return {"estado": "nao_validado"}
        maior = max(numero(r["Versao"]) for _, r in antigos)
        vigentes = [(i, r) for i, r in antigos if numero(r["Versao"]) == maior]
        if len(vigentes) != 1 or vigentes[0][1]["Companhia_Emissora"] != "BRAZILIAN SECURITIES CIA SECURITIZAÇÃO":
            return {"estado": "nao_validado"}
        i, r = vigentes[0]
        evidencia["nome_historico"] = {"competencia": r["Data_Referencia"], "registro_geral": i,
                                     "versao": maior, "nome": r["Companhia_Emissora"]}
    return evidencia


def intersecao(grupos, exigir_alias):
    aprovaveis = [g for g in grupos if g["valor_compativel_arredondamento_real"]
                  and all(l["estado_registro"] == "confirmado_codigo_chave" for l in g["lotes"])
                  and (not exigir_alias or g["alias"]["estado"] == "conferido")]
    total = sum(g["valor_cvm_reais"] for g in aprovaveis)
    return {"grupos": len(aprovaveis), "lotes": sum(len(g["lotes"]) for g in aprovaveis),
            "valor_cvm_reais": total, "valor_pdf_reais": sum(g["relatorio"]["valor_reais"] for g in aprovaveis),
            "fracao_total_trimestral": total / TOTAL_TRIMESTRAL,
            "codigos": [g["codigo"] for g in aprovaveis],
            "escopo": "Somente candidato de reconciliação documental de grupo completo; sem publicação."}


def comparar_periodos(anterior, atual):
    """Mudança de saldos do mesmo código; ausência não é prova de compra ou venda."""
    def saldo(lotes):
        return sum(l["valor_reais"] for l in lotes)
    comuns = sorted(set(anterior) & set(atual))
    entradas = sorted(set(atual) - set(anterior))
    saidas = sorted(set(anterior) - set(atual))
    chaves_divergentes = [c for c in comuns
                          if {x["chave"] for x in anterior[c]} != {x["chave"] for x in atual[c]}]
    return {"de": "2026-06-30", "ate": REFERENCIA,
            "total_anterior_reais": sum(saldo(ls) for ls in anterior.values()),
            "total_atual_reais": sum(saldo(ls) for ls in atual.values()),
            "codigos_comuns": len(comuns),
            "codigos_com_chave_declarada_diferente": chaves_divergentes,
            "variacao_saldo_comuns_reais": sum(saldo(atual[c]) - saldo(anterior[c]) for c in comuns),
            "entradas_no_conjunto": [{"codigo": c, "valor_atual_reais": saldo(atual[c])} for c in entradas],
            "saidas_do_conjunto": [{"codigo": c, "valor_anterior_reais": saldo(anterior[c])} for c in saidas],
            "aviso": "Variações de saldo e presença no conjunto de códigos; não prova fluxo ou negociação."}


def auditar(fii_trimestral, fii_mensal, cri, cra, pdf):
    for nome, arquivo in (("fii_trimestral", fii_trimestral), ("fii_mensal", fii_mensal),
                          ("cri", cri), ("cra", cra), ("pdf", pdf)):
        if hashlib.sha256(arquivo.read_bytes()).hexdigest() != HASHES[nome]:
            raise ValueError(f"fonte {nome} diferente da amostra conferida; revalidar")
    g, entrega, lotes = ler_trimestral(fii_trimestral)
    geral_anterior, entrega_anterior, anterior = ler_trimestral(fii_trimestral, "2026-06-30")
    historico = comparar_periodos(anterior, lotes)
    historico.update(registro_geral_anterior=geral_anterior, entrega_anterior=entrega_anterior)
    mensal = ler_mensal(fii_mensal)
    declaracoes = ler_pdf(pdf)
    if set(lotes) != set(declaracoes):
        raise ValueError("códigos PDF/CVM não coincidem na amostra")
    por_codigo, _, provas = registro_cri(cri, COMPETENCIA)
    with zipfile.ZipFile(cra) as z:
        registrados_cra = [r["Codigo_CETIP"] for _, r in
                           linhas_zip(z, "inf_mensal_cra_classe_2026.csv", literal=True)
                           if r["Data_Referencia"] == COMPETENCIA]
    if set(registrados_cra) & set(lotes):
        raise ValueError("código homônimo em cadastro CRA exige revisão")
    grupos = [comparar(c, lotes[c], declaracoes[c], por_codigo, provas) for c in sorted(lotes)]
    with zipfile.ZipFile(cri) as z:
        gerais = {i: r for i, r in linhas_zip(z, "inf_mensal_cri_geral_2026.csv", literal=True)
                  if r["Data_Referencia"] in ["2026-06-01", COMPETENCIA]}
    for grupo in grupos:
        grupo["alias"] = classificar_alias(grupo, gerais)
    contagem, valores = collections.Counter(), collections.Counter()
    grupos_estados = collections.Counter()
    for grupo in grupos:
        estados = set()
        for lote in grupo["lotes"]:
            estado = lote["estado_registro"]
            contagem[estado] += 1
            valores[estado] += lote["valor_reais"]
            estados.add(estado)
        grupos_estados[next(iter(estados)) if len(estados) == 1 else "misto"] += 1
    return {"cnpj_classe": CNPJ, "data_referencia": REFERENCIA, "versao_trimestral": 1,
            "registro_geral_trimestral": g, "entrega_trimestral": entrega,
            "relatorio_id": DOCUMENTO, "relatorio_referencia": REFERENCIA, "relatorio_versao": 1,
            "relatorio_entrega_fnet": "2026-10-07 19:10", "relatorio_status_observado": "AC",
            "sha256": HASHES, "mensal": mensal, "lotes_cvm": 322, "codigos_comuns": 99,
            "codigos_valor_compativel": sum(g["valor_compativel_arredondamento_real"] for g in grupos),
            "soma_linhas_pdf_reais": SOMA_PDF, "total_impresso_pdf_reais": IMPRESSO,
            "total_trimestral_reais": TOTAL_TRIMESTRAL,
            "diferenca_mensal_menos_trimestral_reais": TOTAL_MENSAL - TOTAL_TRIMESTRAL,
            "diferenca_soma_pdf_menos_trimestral_reais": SOMA_PDF - TOTAL_TRIMESTRAL,
            "contagem_lotes_por_registro": dict(contagem), "valor_lotes_por_registro_reais": dict(valores),
            "contagem_codigos_por_registro": dict(grupos_estados),
            "fracao_valor_codigo_chave": valores["confirmado_codigo_chave"] / TOTAL_TRIMESTRAL,
            "cra_linhas_mes_todas_versoes": len(registrados_cra), "cra_codigos_encontrados": 0,
            "intersecao_codigo_chave_valor": intersecao(grupos, False),
            "intersecao_com_alias_conferido": intersecao(grupos, True),
            "historico_trimestral": historico, "grupos_codigo": grupos,
            "aviso": "Identidade literal por código e comparação de saldos. Não prova equivalência de valores, "
                     "devedor, transferência de emissora, compra/venda, risco ou perda."}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for nome in ("fii-trimestral", "fii-mensal", "cri", "cra", "pdf"):
        parser.add_argument("--" + nome, required=True, type=pathlib.Path)
    a = parser.parse_args()
    print(json.dumps(auditar(a.fii_trimestral, a.fii_mensal, a.cri, a.cra, a.pdf),
                     default=str, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
