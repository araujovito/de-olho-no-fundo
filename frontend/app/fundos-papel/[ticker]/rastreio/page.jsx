import { notFound } from 'next/navigation';
import Moldura from '../../../moldura';
import Aviso from '../../../componentes/Aviso';
import { competencia, dataCurta, numeroFixo } from '../../../componentes/formato.mjs';
import { metadados } from '../../../metadados.mjs';
import { direcaoDaPagina } from '../../../ousado/direcao.mjs';
import { tickerDaRota } from '../../../fundos-papel.mjs';
import { CabecalhoBoletim, Caderno, Pontilhada } from '../../pecas';
import { acervoRastreio, caminhoRastreio, selecionarRastreio } from '../../rastreio.mjs';

export const dynamic = 'force-dynamic';
export async function generateMetadata({ params }) {
  const ticker = tickerDaRota((await params).ticker);
  if (acervoRastreio(ticker).status!==200) return { title: 'Rastreio documental não disponível' };
  return metadados({ titulo: ticker + ': rastreio documental de crédito', descricao: 'Casos históricos com documentos da carteira, título e devedor.',
    caminho: '/fundos-papel/' + ticker + '/rastreio', imagem: 'sobre' });
}
const reais = valor => 'R$ ' + numeroFixo(valor, 0);
const milhoes = valor => 'R$ ' + numeroFixo(valor, 1) + ' milhões';
function Fonte({ fonte, localizador }) {
  return <p className="linha-fonte">Fonte: <a href={fonte.url}>{fonte.titulo}</a>{localizador && ' · ' + localizador}</p>;
}

export default async function Rastreio({ params, searchParams }) {
  const ticker = tickerDaRota((await params).ticker);
  const resultado = acervoRastreio(ticker);
  if (resultado.status===404 || resultado.status===400) notFound();
  if (resultado.status!==200) return <Moldura pagina="fundos-papel"><div className="papel catalogo">
    <CabecalhoBoletim titulo="Rastreio documental indisponível" subtitulo="Acervo não confirmado" />
    <Aviso>Não foi possível confirmar o acervo de evidências. Nenhum caso ou valor anterior foi usado como substituto.</Aviso>
    <p><a href="/fundos-papel">Voltar ao catálogo de fundos</a></p></div></Moldura>;
  const acervo=resultado.corpo;
  const p = (await searchParams) ?? {};
  const direcao = await direcaoDaPagina(p);
  const consulta = selecionarRastreio(ticker, p.codigo);
  const r=consulta.corpo;
  const fonte=id=>r.fontes?.[id];
  const rota = caminhoRastreio(ticker, acervo.fundo.cnpjClasse);
  const ficha = '/fundos-papel/' + ticker;
  const l = r.relato;
  return <Moldura pagina="fundos-papel" direcao={direcao}>
    <div className="papel catalogo">
      <CabecalhoBoletim expediente={<><a href={ficha}>Ficha de {ticker}</a> · rastreio histórico</>}
        titulo={'Quem está por trás do crédito do ' + ticker + '?'} subtitulo="Do fundo ao título e aos documentos"
        olho="Exemplos históricos conferidos manualmente. Esta investigação não prova a carteira atual nem cobre todos os títulos do fundo.">
        <p>Um certificado de recebíveis imobiliários (CRI) é um título de dívida. A securitizadora é a empresa que emite o título. O devedor responde por uma obrigação que o sustenta.</p>
        <p>Os valores abaixo vieram de documentos do fundo, não do saldo devedor de cada emissão. Não foram conciliados aqui com o informe trimestral importado.</p>
        <p>Não é uma análise de risco ou recomendação de investimento. Não há monitoramento em tempo real nesta página.</p>
        <p className="linha-fonte">Acervo manual v{acervo.versaoAcervo} · Conferido em {dataCurta(acervo.conferidoEm)}.</p>
      </CabecalhoBoletim>
      <Caderno id="escolha" titulo="Escolher um título" lado={<span className="data-base">{acervo.relatos.length} exemplos</span>}>
        <ul>{acervo.relatos.map(a => <li key={a.codigo}><a className="rastreio-link" href={rota + '?codigo=' + a.codigo + '#trilha'}>{a.codigo} — {a.rotulo}</a></li>)}</ul>
        <form action={rota + '#trilha'} method="get" className="tools recorte" aria-label="Consultar código do título">
          {p.direcao === 'z' && <input type="hidden" name="direcao" value="z" />}
          <div><label htmlFor="rastreio-codigo">Código do título</label><input id="rastreio-codigo" name="codigo" maxLength={10} defaultValue={l?.codigo??r.codigo??''} /></div>
          <button type="submit" className="botao">Consultar</button>
        </form>
      </Caderno>
      <Caderno id="trilha" titulo={l ? l.codigo + ' — ' + l.rotulo : 'Resultado da consulta'}>
        {!l ? <Aviso>{r.estado === 'indisponivel' ? 'Acervo indisponível. Nenhum dado anterior substituiu a fonte.' : r.estado === 'entrada-invalida' ? 'Informe um único código de 10 letras ou algarismos.' : 'Nenhum registro documental conferido neste recorte para o código ' + (r.codigo ?? '') + '.'} Isso não prova que o título esteja fora da carteira ou sem eventos.</Aviso> : <>
          <h3>1. O que o fundo declarou</h3>
          {[...l.observacoes].sort((a,b)=>(a.dataReferencia??a.periodo).localeCompare(b.dataReferencia??b.periodo)).map(o=><div key={o.fonte}>
            {o.tipo==='demonstracao-financeira' ? <Pontilhada itens={[
              {rotulo:'Valor em '+dataCurta(o.dataReferencia),valor:reais(o.valor*1000),nota:'Tabela original em milhares de reais.'},
              {rotulo:'Emissor informado na demonstração financeira',valor:o.emissor},
            ]}/> : <Pontilhada itens={[
              {rotulo:'Valor marcado a mercado no relatório de '+competencia(o.periodo),valor:milhoes(o.valor),nota:'Valor que o gestor marcou a mercado, em milhões na fonte.'},
              {rotulo:'Percentual da carteira no relatório',valor:numeroFixo(o.percentual,1)+'%',nota:'Percentual da carteira conforme o gestor; não recalculado sobre o patrimônio líquido.'},
              {rotulo:'Emissor informado no relatório',valor:o.emissor},
            ]}/>}
            <Fonte fonte={fonte(o.fonte)} localizador={'linha ' + o.linha} />
            {o.ressalva && <><p>{o.ressalva}</p><Fonte fonte={fonte(o.fonteRessalva)} /></>}
          </div>)}
          <p>Estes são os documentos conferidos neste recorte, não a posição atual. Esses valores não permitem calcular compras, vendas, recebimentos ou perda do fundo.</p>
          <p>Não inferimos o motivo da variação nem efeito da assembleia.</p>

          <h3>2. Identidade do instrumento</h3>
          {l.sucessao
            ? <Aviso bloco titulo="Mudança de emissor documentada."><p>Ata de {dataCurta(l.sucessao.dataDocumento)}. {l.sucessao.descricao}</p>
              <p>{l.sucessao.limite}</p><Fonte fonte={fonte(l.sucessao.fonte)} /></Aviso>
            : <p>Identidade documentada para este código. A empresa emissora e a sociedade devedora têm papéis diferentes.</p>}
          <Pontilhada itens={[
            { rotulo: 'Código do título', valor: l.codigo },
            { rotulo: 'Emissão / série informadas', valor: l.instrumento.emissao },
            { rotulo: 'Identificador internacional do título (ISIN)', valor: l.instrumento.isin, ausente: 'não confirmado' },
            { rotulo: 'Emissão em', valor: dataCurta(l.instrumento.emitidoEm) },
            { rotulo: 'Vencimento previsto no documento', valor: dataCurta(l.instrumento.vencimento) },
          ]} />
          <Fonte fonte={fonte(l.instrumento.fonte)} localizador={'nota ' + l.instrumento.nota} />
          {l.instrumento.registro && <Fonte fonte={fonte(l.instrumento.registro)} />}
          {l.instrumento.fiduciario && <Fonte fonte={fonte(l.instrumento.fiduciario)} />}

          <h3>3. Quem deve</h3>
          <Pontilhada itens={[{ rotulo: 'Sociedade citada como devedora', valor: l.devedor.nome }]} />
          <p>{l.devedor.descricao}</p>
          <Fonte fonte={fonte(l.devedor.fonte)} localizador={'nota ' + l.devedor.nota} />
          <p>Não somamos este título ao outro por semelhança do nome. A nota não comprova saldo atual, pagamento ou recuperação do crédito.</p>

          <h3>4. Atos e comunicados</h3>
          {l.eventos.estado==='documentado' ? l.eventos.registros.map(e=><div key={e.fonte}>
            <h4>{dataCurta(e.data)} — {e.titulo}</h4>
            <p><strong>Aprovação documentada; eficácia e implementação não verificadas.</strong></p>
            <p>{e.descricao}</p><p>{e.condicoes}</p><p>{e.ressalva}</p>
            <p>Não verificamos a aprovação das demais séries, a assinatura ou a execução da liberação. Não é confirmação de inadimplência nem de perda.</p>
            <Fonte fonte={fonte(e.fonte)} />
            <p>No portal da emissão, procure a ata da assembleia da data acima. A fonte registra a decisão do título, não uma movimentação de caixa do fundo.</p>
          </div>) : <>
            <p><strong>Eventos próprios posteriores não verificados neste recorte.</strong></p>
            {l.eventos.referenciaRelacionada && <><p>{l.eventos.referenciaRelacionada.descricao}</p>
              <Fonte fonte={fonte(l.eventos.referenciaRelacionada.fonte)} /></>}
          </>}
          <p>Este recorte não comprova ausência de outros eventos, atraso ou pagamento.</p>
          <p>Consulte separadamente os atos e comunicados importados no <a href={ficha + '#credito'}>radar de crédito da ficha</a>. A cobertura depende dos documentos coletados e da carteira considerada ali.</p>
        </>}
      </Caderno>
      <Caderno id="limites" titulo="O que falta investigar">
        <ul><li>Conferir a execução da decisão e documentos posteriores de cada código, incluindo a data exata da sucessão.</li>
          <li>Conferir o informe trimestral do fundo da data selecionada antes de vincular qualquer valor declarado aqui à posição importada.</li>
          <li>Ampliar a investigação para os demais títulos, sem estimar vínculos ausentes.</li></ul>
        <p><a href={ficha}>Voltar à ficha do fundo</a> · <a href="/fundos-papel/ranking">Descobrir carteiras por composição</a> · <a href="/fundos-papel/raio-x">Raio-X entre fundos</a></p>
      </Caderno>
    </div>
  </Moldura>;
}
