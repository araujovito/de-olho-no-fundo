import unittest
from io import BytesIO
from zipfile import ZipFile

from scripts.itausa.extrair_dfp import DOCUMENTOS, IDENTIDADE, extrair_ano
from scripts.itausa.test_extrair_itr import csv_bytes

EXERCICIOS = {
    2024: [(2024, "ÚLTIMO", (2396851, 773875, 1622976))],
    2025: [(2024, "PENÚLTIMO", (1803468, 104025, 1699443)),
           (2025, "ÚLTIMO", (1280100, 712952, 567148))],
}


def documentos(ano):
    versao, id_doc = DOCUMENTOS[ano]
    return dict(CD_CVM=IDENTIDADE[0], CNPJ_CIA=IDENTIDADE[1], DT_REFER=f"{ano}-12-31",
                VERSAO=str(versao), ID_DOC=str(id_doc), CATEG_DOC="DFP",
                DT_RECEB={2024: "2025-09-19", 2025: "2026-04-13"}[ano])


def contas(ano):
    doc = documentos(ano)
    for exercicio, ordem, valores in EXERCICIOS[ano]:
        for conta, valor in zip(("3.11", "3.11.01", "3.11.02"), valores):
            yield dict(CD_CVM=doc["CD_CVM"], CNPJ_CIA=doc["CNPJ_CIA"],
                       DT_REFER=doc["DT_REFER"], VERSAO=doc["VERSAO"],
                       GRUPO_DFP="DF Consolidado - Demonstração do Resultado",
                       DT_INI_EXERC=f"{exercicio}-01-01", DT_FIM_EXERC=f"{exercicio}-12-31",
                       ORDEM_EXERC=ordem, CD_CONTA=conta, MOEDA="REAL",
                       ESCALA_MOEDA="MIL", VL_CONTA=str(valor))


def montar(ano, docs, linhas):
    b = BytesIO()
    with ZipFile(b, "w") as z:
        z.writestr(f"dfp_cia_aberta_{ano}.csv", csv_bytes(docs))
        z.writestr(f"dfp_cia_aberta_DRE_con_{ano}.csv", csv_bytes(linhas))
    return ZipFile(b)


class TestAnualAegea(unittest.TestCase):
    def test_2024_na_entrega_de_setembro_e_2024_comparativo_nao_sao_o_mesmo(self):
        with montar(2024, [documentos(2024)], list(contas(2024))) as z:
            anterior = extrair_ano(z, 2024)["entregaAnterior24"]
        with montar(2025, [documentos(2025)], list(contas(2025))) as z:
            dados = extrair_ano(z, 2025)
        p = dados["comparativo24"]["lucroConsolidado"]
        self.assertEqual((p["valor"], p["fim"], p["dataBaseDocumento"], p["documento"], p["versao"]),
                         (1803.468, "2024-12-31", "2025-12-31", 156163, 2))
        self.assertEqual(anterior["lucroConsolidado"]["valor"], 2396.851)
        self.assertEqual(dados["fechamento25"]["atribuidoControladores"]["valor"], 712.952)

    def test_ignora_escopo_errado_outros_periodos_e_versoes(self):
        doc = documentos(2025)
        linhas = list(contas(2025))
        r = linhas[-3]
        falsos = [dict(r, VERSAO="3"), dict(r, VERSAO="1"),
                  dict(r, DT_INI_EXERC="2025-07-01"), dict(r, CNPJ_CIA="00.000.000/0000-00"),
                  dict(r, GRUPO_DFP="DF Individual - Demonstração do Resultado"),
                  dict(r, CD_CVM="999999"), dict(r, ORDEM_EXERC="PENÚLTIMO")]
        with montar(2025, [dict(doc, VERSAO="3", ID_DOC="99999"), doc], linhas + falsos) as z:
            self.assertEqual(extrair_ano(z, 2025)["fechamento25"]["lucroConsolidado"]["valor"], 1280.100)

    def test_nao_substitui_se_versao_escolhida_sumiu_do_zip(self):
        with montar(2025, [dict(documentos(2025), VERSAO="1")], list(contas(2025))) as z:
            with self.assertRaisesRegex(ValueError, "Esperado um DFP 2025 v2"):
                extrair_ano(z, 2025)

    def test_id_duplicado_e_id_incorreto_falham(self):
        doc = documentos(2025)
        for lista in ([doc, doc], [dict(doc, ID_DOC="156154")]):
            with montar(2025, lista, list(contas(2025))) as z:
                with self.assertRaisesRegex(ValueError, "Esperado um DFP"):
                    extrair_ano(z, 2025)

    def test_valores_sem_conciliacao_e_linhas_ausentes_ou_duplicadas_falham(self):
        doc, linhas = documentos(2025), list(contas(2025))
        for lista, motivo in [(linhas[:-1], "ausentes"), (linhas + [linhas[0]], "duplicada"),
                              (linhas[:-1] + [dict(linhas[-1], VL_CONTA="0")], "não concilia")]:
            with montar(2025, [doc], lista) as z:
                with self.assertRaisesRegex(ValueError, motivo):
                    extrair_ano(z, 2025)
