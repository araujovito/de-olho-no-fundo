import { notFound } from 'next/navigation';
import Moldura from '../../../moldura';
import Aviso from '../../../componentes/Aviso';
import { dataCurta, numeroFixo } from '../../../componentes/formato.mjs';
import { metadados } from '../../../metadados.mjs';
import { direcaoDaPagina } from '../../../ousado/direcao.mjs';
import { tickerDaRota } from '../../../fundos-papel.mjs';
import { CabecalhoBoletim, Caderno, Pontilhada } from '../../pecas';
import { acervoRastreio, caminhoRastreio, selecionarRastreio, FONTES_RASTREIO } from '../../rastreio.mjs';

export const dynamic = 'force-dynamic';
export async function generateMetadata({ params }) {
  const ticker = tickerDaRota((await params).ticker);
  if (!acervoRastreio(ticker)) return { title: 'Rastreio documental não disponível' };
  return metadados({ titulo: ticker + ': rastreio documental de crédito', descricao: 'Casos históricos com documentos da carteira, título e devedor.',
    caminho: '/fundos-papel/' + ticker + '/rastreio', imagem: 'sobre' });
}
const reais = valor => 'R$ ' + numeroFixo(valor, 0);
const milhoes = valor => 'R$ ' + numeroFixo(valor/1e6, 1) + ' milhões';
function Fonte({ fonte }) {
  return <p className="linha-fonte">Fonte: <a href={fonte.url}>{fonte.titulo}</a></p>;
}

export default async function Rastreio({ params, searchParams }) {
  const ticker = tickerDaRota((await params).ticker);
  const acervo = acervoRastreio(ticker);
  if (!acervo) notFound();
  const p = (await searchParams) ?? {};
  const direcao = await direcaoDaPagina(p);
  const r = selecionarRastreio(ticker, p.codigo);
  const rota = caminhoRastreio(ticker, acervo.fundo.cnpjClasse);
  const ficha = '/fundos-papel/' + ticker;
  const l = r.relato;
  return <Moldura pagina="fundos-papel" direcao={direcao}>
    <div className="papel catalogo">
      <CabecalhoBoletim expediente={<><a href={ficha}>Ficha de {ticker}</a> · rastreio histórico</>}
        titulo={'Quem está por trás do crédito do ' + ticker + '?'} subtitulo="Do fundo ao título e aos documentos"
        olho="Dois exemplos históricos conferidos manualmente. Esta investigação não prova a carteira atual nem cobre todos os títulos do fundo.">
        <p>Um certificado de recebíveis imobiliários (CRI) é um título de dívida. A securitizadora é a empresa que emite o título. O devedor responde por uma obrigação que o sustenta.</p>
        <p>Os valores abaixo vieram de documentos do fundo, não do saldo devedor de cada emissão. Não foram conciliados aqui com o informe trimestral importado.</p>
        <p>Não é uma análise de risco ou recomendação de investimento. Não há monitoramento em tempo real nesta página.</p>
      </CabecalhoBoletim>
      <Caderno id="escolha" titulo="Escolher um título" lado={<span className="data-base">{acervo.relatos.length} exemplos</span>}>
        <ul>{acervo.relatos.map(a => <li key={a.codigo}><a className="rastreio-link" href={rota + '?codigo=' + a.codigo + '#trilha'}>{a.codigo} — {a.rotulo}</a></li>)}</ul>
        <form action={rota + '#trilha'} method="get" className="tools recorte" aria-label="Consultar código do título">
          {p.direcao === 'z' && <input type="hidden" name="direcao" value="z" />}
          <div><label htmlFor="rastreio-codigo">Código do título</label><input id="rastreio-codigo" name="codigo" maxLength={10} defaultValue={r.codigo} /></div>
          <button type="submit" className="botao">Consultar</button>
        </form>
      </Caderno>
      <Caderno id="trilha" titulo={l ? l.codigo + ' — ' + l.rotulo : 'Resultado da consulta'}>
        {!l ? <Aviso>{r.estado === 'entrada-invalida' ? 'Informe um único código de 10 letras ou algarismos.' : 'Nenhum registro documental conferido neste recorte para o código ' + r.codigo + '.'} Isso não prova que o título esteja fora da carteira ou sem eventos.</Aviso> : <>
          <h3>1. O que o fundo declarou</h3>
          <Pontilhada itens={[
            { rotulo: 'Valor em 30/06/2026', valor: reais(l.junho.valor), nota: 'Tabela original em milhares de reais.' },
            { rotulo: 'Emissor informado em junho', valor: l.junho.emissor },
          ]} />
          <Fonte fonte={l.junho.fonte} />
          <Pontilhada itens={[
            { rotulo: 'Valor marcado a mercado no relatório de setembro', valor: milhoes(l.setembro.valor), nota: 'Valor que o gestor marcou a mercado, em milhões na fonte.' },
            { rotulo: 'Percentual da carteira no relatório', valor: numeroFixo(l.setembro.percentualCarteira,1) + '%', nota: 'Percentual da carteira conforme o gestor; não recalculado sobre o patrimônio líquido.' },
            { rotulo: 'Emissor informado em setembro', valor: l.setembro.emissor },
          ]} />
          <Fonte fonte={l.setembro.fonte} />
          <p>Relatório de setembro/2026, divulgado em outubro. Inclui algumas aquisições dos dois primeiros dias úteis de outubro. Não é saldo exato de 30/09.</p>
          <Fonte fonte={FONTES_RASTREIO.escopoSetembro} />
          <Pontilhada itens={[
            { rotulo: 'Valor marcado a mercado no relatório de novembro/2026', valor: milhoes(l.novembro.valor) },
            { rotulo: 'Percentual da carteira em novembro', valor: numeroFixo(l.novembro.percentualCarteira,1) + '%', nota: 'Percentual da carteira conforme o gestor; não recalculado sobre o patrimônio líquido.' },
            { rotulo: 'Emissor informado em novembro', valor: l.novembro.emissor },
          ]} />
          <Fonte fonte={l.novembro.fonte} />
          <p>Novembro é o relatório mais recente conferido neste recorte, não a posição atual. Esses valores não permitem calcular compras, vendas, recebimentos ou perda do fundo.</p>
          <p>Não inferimos o motivo da variação nem efeito da assembleia.</p>

          <h3>2. Identidade do instrumento</h3>
          {l.sucessao
            ? <Aviso bloco titulo="Mudança de emissor documentada."><p>Junho informa True; setembro informa Opea. A ata de {dataCurta(l.sucessao.dataDocumento)} descreve a Opea como sucessora legal da True para as séries 181 a 183 da 1ª emissão.</p>
              <p>A nota de junho associa este código à série 181. Não identificamos a data exata da sucessão. Os dois códigos continuam sendo títulos distintos.</p>
              <Fonte fonte={l.sucessao.fonte} /></Aviso>
            : <p>Identidade documentada para este código. A empresa emissora e a sociedade devedora têm papéis diferentes.</p>}
          <Pontilhada itens={[
            { rotulo: 'Código do título', valor: l.codigo },
            { rotulo: 'Emissão / série informadas', valor: l.instrumento.emissao },
            { rotulo: 'Identificador internacional do título (ISIN)', valor: l.instrumento.isin, ausente: 'não confirmado' },
            { rotulo: 'Emissão em', valor: dataCurta(l.instrumento.emitidoEm) },
            { rotulo: 'Vencimento previsto no documento', valor: dataCurta(l.instrumento.vencimento) },
          ]} />
          <Fonte fonte={l.instrumento.fonte} />
          {l.instrumento.registro && <Fonte fonte={l.instrumento.registro} />}
          {l.instrumento.fiduciario && <Fonte fonte={l.instrumento.fiduciario} />}

          <h3>3. Quem deve</h3>
          <Pontilhada itens={[{ rotulo: 'Sociedade citada como devedora', valor: l.devedor.nome }]} />
          <p>{l.devedor.descricao}</p>
          <Fonte fonte={l.devedor.fonte} />
          <p>Não somamos este título ao outro por semelhança do nome. A nota não comprova saldo atual, pagamento ou recuperação do crédito.</p>

          <h3>4. Atos e comunicados</h3>
          {l.evento ? <>
            <h4>{dataCurta(l.evento.data)} — {l.evento.titulo}</h4>
            <p><strong>Aprovação documentada; eficácia e implementação não verificadas.</strong></p>
            <p>{l.evento.descricao}</p>
            <p>{l.evento.condicoes}</p>
            <p>{l.evento.ressalva}</p>
            <p>Não verificamos a aprovação das demais séries, a assinatura ou a execução da liberação. Não é confirmação de inadimplência nem de perda.</p>
            <Fonte fonte={l.evento.fonte} />
            <p>No portal da emissão, procure a ata da assembleia de 25/11/2026. A fonte registra a decisão do título, não uma movimentação de caixa do fundo.</p>
          </> : <>
            <p><strong>Eventos próprios posteriores não verificados neste recorte.</strong></p>
            <p>A ata do título 26B4409996 menciona a aprovação das séries 181 a 183 como condição. Não comprova uma deliberação desta série.</p>
            <Fonte fonte={FONTES_RASTREIO.ata584} />
          </>}
          <p>Este recorte não comprova ausência de outros eventos, atraso ou pagamento.</p>
          <p>Consulte separadamente os atos e comunicados importados no <a href={ficha + '#credito'}>radar de crédito da ficha</a>. A cobertura depende dos documentos coletados e da carteira considerada ali.</p>
        </>}
      </Caderno>
      <Caderno id="limites" titulo="O que falta investigar">
        <ul><li>Conferir a execução da decisão e documentos posteriores de cada código, incluindo a data exata da sucessão.</li>
          <li>Conferir o informe trimestral do fundo da data selecionada antes de vincular qualquer valor declarado aqui à posição importada.</li>
          <li>Ampliar a investigação para os demais títulos, sem estimar vínculos ausentes.</li></ul>
        <p><a href={ficha}>Voltar à ficha do fundo</a> · <a href="/fundos-papel/ranking">Descobrir carteiras por composição</a></p>
      </Caderno>
    </div>
  </Moldura>;
}
