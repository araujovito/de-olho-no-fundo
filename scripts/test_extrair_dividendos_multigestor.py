import json
import os
from pathlib import Path
import tempfile
import unittest
from decimal import Decimal

from extrair_dividendos_multigestor import extrair

REPO = Path(__file__).resolve().parents[1]
ARQUIVO = REPO / 'backend/src/main/resources/dividendos/multigestor-2026.json'


class DividendosMultigestor(unittest.TestCase):
    def test_recorte_versionado_preserva_ausencias_e_janelas(self):
        dados = json.loads(ARQUIVO.read_text())
        self.assertEqual(sum(len(p['meses']) for p in dados.values()), 7)
        pcip = dados['PCIP11']['meses'][0]
        self.assertEqual(Decimal(pcip['resultado']) - Decimal(pcip['distribuicao']), 701253)
        self.assertEqual(pcip['receitaExtraordinariaReais'], '-1125945')
        self.assertEqual(pcip['pagamentoReportadoEm'], '2026-07-15')
        self.assertEqual([p['competencia'] for p in dados['IRIM11']['meses']], ['2026-09'])
        self.assertEqual(dados['MCCI11']['meses'][0]['fonte']['dataReferenciaDocumento'], '2026-10-28')
        self.assertIsNone(dados['MCCI11']['meses'][0]['ganhoCapitalCreditoReais'])
        recr = dados['RECR11']['meses'][0]
        self.assertEqual(recr['situacaoDistribuicao'], 'DISTRIBUICAO_PREVISTA')
        self.assertIsNone(recr['resultado'])

    def test_pdfs_ausentes_ou_adulterados_nao_selecionam_dados(self):
        with tempfile.TemporaryDirectory() as d:
            pasta = Path(d)
            with self.assertRaisesRegex(ValueError, 'SHA divergente'):
                extrair([pasta])
            (pasta / '1261593.pdf').write_bytes(b'%PDF-teste-adulterado')
            with self.assertRaisesRegex(ValueError, 'SHA divergente'):
                extrair([pasta])

    @unittest.skipUnless(os.environ.get('FUNDO_FIXTURE_DIVIDENDOS_MULTIGESTOR_DIRS'),
                         'Os PDFs oficiais são opcionais no CI e não são versionados.')
    def test_reproducao_com_os_cinco_pdfs_oficiais(self):
        pastas = [Path(d) for d in os.environ['FUNDO_FIXTURE_DIVIDENDOS_MULTIGESTOR_DIRS'].split(os.pathsep)]
        self.assertEqual(extrair(pastas), json.loads(ARQUIVO.read_text()))


if __name__ == '__main__':
    unittest.main()
