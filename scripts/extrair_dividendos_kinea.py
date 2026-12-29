#!/usr/bin/env python3
"""Gera as séries por cota dos três relatórios Kinea de setembro/2026 conferidos."""
import argparse
import json
import pathlib
import re

from extrair_dividendos_mxrf11 import conferir, texto_pdf

PERFIS = {
    "KNCR11": (1345792, 5, "16.706.958/0001-32",
               "111a8eb1bab3062608732b77ed73bc8dd7fbded6d156f87c5a1f70a25cf3f4ea"),
    "KNSC11": (1345803, 4, "35.864.448/0001-38",
               "615a64551991cf578726f0bec3cde5cb4bac3f14fee56a91516c6996fd062158"),
    "KNUQ11": (1345808, 5, "42.754.362/0001-18",
               "d7a866d255e85209e42bfe5ba43c1ec8c5e0e6485ceec38633b12570d91ee4eb"),
}
MESES = ["out/25", "nov/25", "dez/25", "jan/26", "fev/26", "mar/26", "abr/26", "mai/26",
         "jun/26", "jul/26", "ago/26", "set/26"]
COMPETENCIAS = [f"2025-{m:02d}" for m in range(10, 13)] + [f"2026-{m:02d}" for m in range(1, 10)]


def unica(regex, texto):
    correspondencias = re.findall(regex, texto, flags=re.MULTILINE)
    if len(correspondencias) != 1:
        raise ValueError(f"Campo ausente ou ambíguo: {regex}")
    return correspondencias[0]


def extrair(pasta):
    saida = {}
    for ticker, (doc, pagina, cnpj, sha) in PERFIS.items():
        caminho = pasta / f"{doc}.pdf"
        conferir(caminho, sha)
        capa, tabela = texto_pdf(caminho, 1), texto_pdf(caminho, pagina)
        if not all(item in capa for item in (ticker, cnpj, "Setembro de 2026")):
            raise ValueError(f"Identidade divergente no PDF {doc}")
        meses = unica(r"^\s*DRE \(R\$ milhões\)\s+([^\n]+)$", tabela).split()
        if meses != MESES:
            raise ValueError(f"Competências fora da amostra em {doc}")
        resultado = unica(r"^\s*Resultado por cota \(R\$\)\s+([^\n]+)$", tabela).split()
        distribuido = unica(
            r"^[ \t]*Distribuição por cota(?:[ \t]+\(R\$\))?[ \t]*\n?[ \t]*([\d,* \t]+)$", tabela
        ).split()
        if len(resultado) != 12 or len(distribuido) != 12 or any(
            not re.fullmatch(r"\d+,\d{2}\*?", valor) for valor in resultado + distribuido
        ):
            raise ValueError(f"Tabela por cota divergente em {doc}")
        reserva = unica(
            r"Reserva Acumulada não distribuída[ \t]*\n\s*R\$ [\d,]+/cota[ \t]+R\$ [\d,]+/cota[ \t]*\*?"
            r"[ \t]+R\$ ([\d,]+)/cota", tabela
        )
        fonte = {"documentoId": doc, "versao": 1, "dataEntrega": "2026-10-09", "sha256": sha,
                 "pagina": pagina, "url": f"https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id={doc}#page={pagina}"}
        saida[ticker] = {"fonte": fonte, "meses": [
            {"competencia": mes, "resultadoPublicadoPorCota": r.replace(",", "."),
             "distribuicaoPublicadaPorCota": d.rstrip("*").replace(",", "."),
             "distribuicaoRestritaAoGrupoDaNota": d.endswith("*"),
             "reservaAcumuladaPublicadaPorCota": reserva.replace(",", ".") if mes == "2026-09" else None}
            for mes, r, d in zip(COMPETENCIAS, resultado, distribuido, strict=True)
        ]}
    return saida


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--relatorios", type=pathlib.Path, required=True)
    args = parser.parse_args()
    print(json.dumps(extrair(args.relatorios), ensure_ascii=False, indent=2))
