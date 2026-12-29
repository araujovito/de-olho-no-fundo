#!/usr/bin/env python3
"""Conferência independente de um export TSV do banco descartável com os ZIPs CVM originais.
Não escreve no banco, não baixa arquivos e exige a proveniência do arquivo efetivamente importado.
"""
import argparse
import csv
import hashlib
import io
import re
import sys
import zipfile
from decimal import Decimal
from pathlib import Path

FUNDOS = {
    "42754362000118", "28152272000126", "35864448000138", "41076564000195",
    "23648935000184", "30248180000196", "28729197000113", "97521225000125", "16706958000132",
}
MODOS = {
    "mensal": ("mensal", "complemento", ["Patrimonio_Liquido", "Valor_Patrimonial_Cotas",
        "Total_Numero_Cotistas", "Cotas_Emitidas", "Valor_Ativo"], False),
    "ativos": ("trimestral", "ativo", ["Quantidade", "Valor"], True),
    "resultados": ("trimestral", "resultado_contabil_financeiro", [
        "Resultado_Trimestral_Liquido_Contabil", "Resultado_Trimestral_Liquido_Financeiro",
        "Resultado_Financeiro_Liquido_Acumulado", "Parcela_Rendimento_Retido", "Rendimentos_Declarados",
        "Rendimentos_Pagos_Antecipadamente", "Rendimento_Liquido_Pagar"], True),
}


def digitos(s):
    return re.sub(r"[^0-9]", "", s)


def num(s):
    return Decimal(s.strip()) if s.strip() else None


def conferir(diretorio, modo, export, fundos=FUNDOS):
    periodicidade, sufixo, campos, tem_registro = MODOS[modo]
    n_chave = 4 if tem_registro else 3
    banco = {}
    with export.open(encoding="utf-8", newline="") as f:
        for linha in csv.reader(f, delimiter="\t"):
            if len(linha) != n_chave + len(campos) + 1:
                raise ValueError("Layout TSV incompatível com o modo " + modo)
            chave = tuple(linha[:n_chave])
            if chave in banco:
                raise ValueError(f"Chave duplicada no banco: {chave}")
            banco[chave] = tuple(num(v) for v in linha[n_chave:-1]) + (linha[-1],)
    n_banco = len(banco)
    total = 0
    divergencias = []
    for ano in range(2016, 2027):
        path = diretorio / f"inf_{periodicidade}_fii_{ano}.zip"
        digest = hashlib.sha256(path.read_bytes()).hexdigest()
        with zipfile.ZipFile(path) as z, z.open(f"inf_{periodicidade}_fii_{sufixo}_{ano}.csv") as f:
            # CSV lógico (linha 1 = cabeçalho); versões são números, não ordem lexicográfica.
            for registro, linha in enumerate(csv.DictReader(io.TextIOWrapper(f, encoding="latin1"), delimiter=";"), 2):
                cnpj = digitos(linha.get("CNPJ_Fundo_Classe", linha.get("CNPJ_Fundo", "")))
                if cnpj not in fundos:
                    continue
                chave = (cnpj, linha["Data_Referencia"], str(int(linha["Versao"])))
                if tem_registro:
                    chave += (str(registro),)
                esperado = tuple(num(linha[campo]) for campo in campos) + (digest,)
                atual = banco.pop(chave, None)
                if atual != esperado:
                    divergencias.append((chave, esperado, atual))
                total += 1
    print(f"{modo}: fonte={total} banco={n_banco} campos={total * len(campos)} diferenças={len(divergencias)} sobras={len(banco)}")
    for d in divergencias[:20]:
        print("DIVERGÊNCIA", d)
    for chave in list(banco)[:20]:
        print("SEM FONTE", chave)
    return len(divergencias) + len(banco)


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--dir", type=Path, required=True)
    p.add_argument("--modo", choices=MODOS, required=True)
    p.add_argument("--tsv", type=Path, required=True)
    a = p.parse_args()
    return 1 if conferir(a.dir, a.modo, a.tsv) else 0


if __name__ == "__main__":
    sys.exit(main())
