import csv
import io
import unittest
import zipfile
from decimal import Decimal

from catalogo_fiis_papel import CAMPOS, CHAVE, gerar

MES = '2026-11'
A = '11111111000111'
B = '22222222000122'
C = '33333333000133'


def linhas(cnpj, versao=1, pl='100', ativo='120', cri='60', antigo='', publico='Investidores em Geral', bolsa='S', cotistas='12'):
    chave = dict(zip(CHAVE, (cnpj, MES + '-01', str(versao))))
    return {
        'geral': {**chave, 'Tipo_Fundo_Classe': 'Classe', 'Nome_Fundo_Classe': 'Fundo ' + cnpj,
                  'Codigo_ISIN': 'BRXXXXCTF001', 'Publico_Alvo': publico, 'Mercado_Negociacao_Bolsa': bolsa,
                  'Data_Entrega': '2026-12-10'},
        'complemento': {**chave, 'Patrimonio_Liquido': pl, 'Valor_Ativo': ativo,
                        'Total_Numero_Cotistas': cotistas, 'Data_Informacao_Numero_Cotistas': '2026-11-30'},
        'ativo_passivo': {**chave, 'CRI': antigo, 'CRI_CRA': cri},
    }


def zipar(*conjuntos):
    out = io.BytesIO()
    with zipfile.ZipFile(out, 'w') as z:
        for parte, campos in CAMPOS.items():
            s = io.StringIO()
            w = csv.DictWriter(s, CHAVE + campos, delimiter=';', lineterminator='\n')
            w.writeheader()
            for conjunto in conjuntos:
                if parte in conjunto:
                    w.writerow(conjunto[parte])
            z.writestr(f'inf_mensal_fii_{parte}_2026.csv', s.getvalue())
    return out.getvalue()


class CatalogoTest(unittest.TestCase):
    def test_ordena_por_pl_e_publico_qualificado_nao_entra(self):
        r = gerar(zipar(linhas(A, pl='300', ativo='400', cri='200'),
                        linhas(B, pl='900', ativo='1000', cri='600', publico='Investidor Qualificado'),
                        linhas(C)), MES)
        self.assertEqual([x['cnpj'] for x in r['fundos']], [A, C])
        self.assertEqual(r['exclusoes']['fora_publico_geral'], 1)
        self.assertIsNone(r['fundos'][0]['ticker'])
        self.assertEqual(r['fundos'][0]['cri_percentual_ativo'], '50.00')
        self.assertEqual(r['fundos'][0]['cri_percentual_pl'], '66.67')

    def test_pl_nao_e_denominador_do_corte(self):
        r = gerar(zipar(linhas(A, pl='80', ativo='120', cri='50')), MES)
        self.assertEqual(r['candidatos'], 0)
        self.assertEqual(r['exclusoes']['cri_abaixo_metade_ativo'], 1)

    def test_versao_mais_nova_e_vigente(self):
        r = gerar(zipar(linhas(A), linhas(A, versao=2, pl='200', ativo='240', cri='160')), MES)
        self.assertEqual(r['candidatos'], 1)
        self.assertEqual(r['fundos'][0]['versao'], 2)
        self.assertEqual(r['fundos'][0]['patrimonio_liquido'], '200')

    def test_versao_mais_nova_parcial_nao_recua(self):
        v2 = linhas(A, versao=2)
        del v2['ativo_passivo']
        r = gerar(zipar(linhas(A), v2), MES)
        self.assertEqual(r['candidatos'], 0)
        self.assertEqual(r['pendencias'], [{'cnpj': A, 'versao': 2, 'motivo': 'versao_incompleta'}])

    def test_colunas_cri_sobrepostas_nao_somadas(self):
        r = gerar(zipar(linhas(A, cri='60', antigo='60'), linhas(B, cri='', antigo='60')), MES)
        self.assertEqual(r['candidatos'], 1)
        self.assertEqual(r['fundos'][0]['cnpj'], B)
        self.assertEqual(r['exclusoes']['campos_cri_conflitantes'], 1)

    def test_nao_informado_e_zero_sao_diferentes(self):
        r = gerar(zipar(linhas(A, cri=''), linhas(B, cri='0'), linhas(C, cotistas='')), MES)
        self.assertEqual(r['exclusoes']['cri_nao_informado'], 1)
        self.assertEqual(r['exclusoes']['cri_abaixo_metade_ativo'], 1)
        self.assertIsNone(r['fundos'][0]['cotistas'])

    def test_chave_duplicada_recusa_arquivo(self):
        with self.assertRaisesRegex(ValueError, 'Chave duplicada'):
            gerar(zipar(linhas(A), linhas(A)), MES)

    def test_sem_competencia_recusa_arquivo(self):
        with self.assertRaisesRegex(ValueError, 'Nenhum informe'):
            gerar(zipar(linhas(A)), '2026-10')

    def test_listagem_e_dados_invalidos_distintos(self):
        r = gerar(zipar(linhas(A, bolsa='N'), linhas(B, ativo='0'), linhas(C, cotistas='1.5')), MES)
        self.assertEqual(r['candidatos'], 0)
        self.assertEqual(r['exclusoes']['bolsa_nao_informada'], 1)
        self.assertEqual(r['exclusoes']['valores_invalidos'], 2)


if __name__ == '__main__':
    unittest.main()
