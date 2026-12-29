"""Recorte editorial dos demonstrativos oficiais. Reproduz o JSON apenas dos PDFs fixados.
As rubricas e colunas são literais; não tenta adaptar layouts desconhecidos.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess


PERFIS = {
    1261593: ('407bd082f9035f108afbef306bc45929dd8723d176a1da1cc9535e8fac22115c', 'PCIP11', '2026-06-30', '2026-07-21', 8, 5),
    1356052: ('318c1db5ad10c6923ee80e270cfdcfc5c5bfdc9de46cb2f437db41c05b121a03', 'PCIP11', '2026-09-30', '2026-10-21', 10, 8),
    1349876: ('25e23a7cb1fba7b2a28c84d0f459783f189578d91f041555bbaebcaf1dbbc885', 'IRIM11', '2026-09-30', '2026-10-14', 2, 2),
    1360873: ('d9e63792d5053d5ffbdbc8117a8fc62b8f535f1506b1183cd236f159c2e6f1bf', 'MCCI11', '2026-10-28', '2026-10-28', 7, 7),
    1342523: ('09a54da9b2127e0210324aaa810823e08ccd4ece6c10d0324654f8f57e59f294', 'RECR11', '2026-09-30', '2026-10-07', 2, 2),
}
BASES = {
    'PCIP11': 'RESULTADO_DISTRIBUIVEL_PATRIA_REAIS',
    'IRIM11': 'RESULTADO_DISTRIBUIVEL_IRIDIUM_POR_COTA',
    'MCCI11': 'RENDIMENTO_FINAL_MAUA_REAIS',
    'RECR11': 'DISTRIBUICAO_PREVISTA_REC_POR_COTA',
}


def pagina(pdf, n):
    return subprocess.check_output(['pdftotext', '-f', str(n), '-l', str(n), '-layout', pdf, '-'], text=True)


def normalizar(text):
    return ' '.join(text.split())


def linha(text, rotulo):
    valores = [l.strip()[len(rotulo):].split() for l in text.splitlines()
               if re.match(re.escape(rotulo) + r'\s{2,}', l.strip())]
    if len(valores) != 1:
        raise ValueError(f'Rubrica não única: {rotulo}')
    return valores[0]


def br(numero):
    return numero.replace('.', '').replace(',', '.').replace('(', '-').replace(')', '')


def extrair(pastas):
    saida = {}
    for id_doc, (sha, ticker, ref, entrega, p, c) in PERFIS.items():
        arquivos = [pasta / f'{id_doc}.pdf' for pasta in pastas if (pasta / f'{id_doc}.pdf').is_file()]
        if not arquivos or any(hashlib.sha256(a.read_bytes()).hexdigest() != sha for a in arquivos):
            raise ValueError(f'PDF ausente ou SHA divergente: {id_doc}')
        pdf = arquivos[0]
        tab, relato = pagina(pdf, p), normalizar(pagina(pdf, c))
        identidade = normalizar(pagina(pdf, 2))
        if ticker not in identidade or ticker not in BASES:
            raise ValueError(f'Identidade divergente: {id_doc}')
        fonte = dict(documentoId=id_doc, versao=1, dataEntrega=entrega, dataReferenciaDocumento=ref,
                     sha256=sha, pagina=p, paginaContexto=c,
                     url=f'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id={id_doc}#page={p}',
                     urlContexto=f'https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id={id_doc}#page={c}')
        meses = []

        def fato(mes, resultado, distribuicao, estado, reserva=None, data=None, por_cota=None,
                 extraordinario=None, ganho_credito=None, ganho_fii=None, contexto=None):
            meses.append(dict(competencia=mes, resultado=resultado, distribuicao=distribuicao,
                              situacaoDistribuicao=estado, saldoResultadoPublicadoPorCota=reserva,
                              pagamentoReportadoEm=data, pagamentoReportadoPorCota=por_cota,
                              receitaExtraordinariaReais=extraordinario, ganhoCapitalCreditoReais=ganho_credito,
                              ganhoCapitalFiiReais=ganho_fii, contexto=contexto, fonte=fonte))

        if ticker == 'PCIP11':
            mes = ref[:7]
            junho = mes == '2026-06'
            if ('Jun-26' if junho else 'Set-26') not in tab:
                raise ValueError('Coluna mensal PCIP ausente')
            res, dist = linha(tab, 'Resultado Distribuível'), linha(tab, 'Resultado Distribuído')
            # Requer os valores por cota corroborados pelo texto, incluindo a data de distribuição.
            reserva = '0,61' if junho else '0,72'
            trecho = (f'R$ {res[1]}/cota' , f'R$ {dist[1]}/cota', f'R$ {reserva}/cota',
                      '15 de julho de 2026' if junho else '16 de outubro de 2026')
            if not all(t in relato for t in trecho):
                raise ValueError('Resultado, distribuição ou reserva sem corroboração')
            fato(mes, br(res[0]), br(dist[0]), 'PAGAMENTO_REPORTADO_GESTOR', br(reserva),
                 '2026-07-15' if junho else '2026-10-16', br(dist[1]),
                 extraordinario=br(linha(tab, 'Receita Extraordinária')[0]),
                 contexto='O gestor atribui impacto negativo de R$ 0,08 por cota à integralização com deságio da posição do CRI Cortel II A.' if junho
                 else 'O gestor atribui parte do resultado à menor correção monetária do mês.')
        elif ticker == 'IRIM11':
            if not all(t in relato for t in ('Em setembro, o fundo distribuiu um rendimento de R$ 0,75 por cota',
                    'foi de R$ 0,66 por cota', 'ganho de capital não recorrente registrado em agosto',
                    'R$ 0,10 por cota de resultado acumulado no semestre')):
                raise ValueError('Declaração IRIM não conferida')
            fato('2026-09', '0.66', '0.75', 'DISTRIBUICAO_REPORTADA_GESTOR',
                 '0.10', contexto='Segundo o gestor, parte do ganho de capital não recorrente de agosto sustentou a distribuição de setembro. O valor consumido não foi isolado.')
        elif ticker == 'MCCI11':
            if not all(cab in tab for cab in ('Jul26', 'Ago26', 'Set26', 'OUTUBRO | 2026')):
                raise ValueError('Colunas mensais ou edição MCCI não conferidas')
            rend = linha(tab, 'RENDIMENTO FINAL')
            dist = linha(tab, 'RENDIMENTO DISTRIBUÍDO')
            capital = linha(tab, 'Crédito – Ganho de Capital')
            fii = linha(tab, 'Ganho de Capital FIIs')
            if 'R$ 0,25 de resultado caixa já apurado e ainda não distribuído' not in relato:
                raise ValueError('Reserva MCCI não conferida')
            for i, mes in enumerate(('2026-07', '2026-08', '2026-09')):
                fato(mes, br(rend[i]), br(dist[i]), 'DISTRIBUICAO_TABELA',
                     '0.25' if i == 2 else None, ganho_credito=br(capital[i]) if capital[i] != '-' else None,
                     ganho_fii=br(fii[i]), contexto='Edição de outubro; os números são da coluna mensal explicitamente identificada. O traço de ganho de capital não vira zero.')
        else:
            if 'O Fundo distribuirá o valor de R$ 0,6182 por cota, referente ao resultado do mês de setembro.' not in relato:
                raise ValueError('Provento RECR não conferido')
            fato('2026-09', None, '0.6182', 'DISTRIBUICAO_PREVISTA',
                 contexto='Distribuição prevista no relatório. Não há resultado gerado separado e comparável nessa página; pagamento não confirmado.')
        saida.setdefault(ticker, dict(baseResultado=BASES[ticker], meses=[]))['meses'].extend(meses)
    return saida


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--relatorios', required=True, nargs='+', type=Path)
    args = parser.parse_args()
    print(json.dumps(extrair(args.relatorios), ensure_ascii=False, indent=2))
