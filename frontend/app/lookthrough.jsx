import { competencia, linkDocumento, pontos, reaisCda } from './devedores.mjs';

const partes = [
  ['direta', 'Direta', 'Posições da própria CDA do RURA11, exceto cotas de outros fundos.'],
  ['indiretaDetalhada', 'Indireta detalhada', 'Parte das cotas de Fiagros aberta pela CDA de cada fundo investido, na proporção da participação.'],
  ['indiretaNaoDetalhada', 'Indireta não detalhada', 'Cotas que não puderam ser abertas; o motivo de cada parcela vem abaixo.'],
];

export default function LookThrough({ estado, dados }) {
  return <section id="lookthrough" className="secao" aria-labelledby="titulo-lookthrough">
    <div className="section-head">
      <div><div className="rotulo">04 / Look-through</div><h2 id="titulo-lookthrough">Fiagros dentro do Fiagro</h2></div>
      {dados && <span className="selo">CDA {competencia(dados.competencia)} · versão {dados.versao?.versao}</span>}
    </div>
    {!dados ? <p className="notice">{estado === 'sem-api' ? 'O look-through vem da API do projeto, que não está configurada aqui.'
      : estado === 'ausente' ? 'Não há look-through gravado para a competência da CDA usada acima.'
        : 'Não foi possível consultar o look-through agora.'}</p> : <>
      <p className="muted">O patrimônio de {competencia(dados.competencia)} dividido sem contar nada duas vezes. A parte indireta é por
        emissor declarado nas CDAs dos fundos investidos, não por devedor.</p>
      <dl className="lt">
        {partes.map(([campo, nome, texto]) => <div key={campo}>
          <dt>{nome}</dt>
          <dd>{reaisCda(dados[campo]?.valor)} <span>{pontos(dados[campo]?.percentualDoPl)} do PL</span></dd>
          <dd className="nota">{texto} {dados[campo]?.fonte?.documentos?.length > 0 && <>Fonte:{' '}
            {dados[campo].fonte.documentos.length === 1
              ? <a href={linkDocumento(dados[campo].fonte.documentos[0])} target="_blank" rel="noreferrer">CDA {dados[campo].fonte.documentos[0]}</a>
              : dados[campo].fonte.documentos.length + ' CDAs no Fundos.NET'}.</>}</dd>
        </div>)}
      </dl>
      <p className="muted legenda">Soma: {reaisCda(dados.soma)}; PL da CDA: {reaisCda(dados.patrimonioLiquido)}
        {dados.somaIgualAoPl ? ' (iguais).' : ' (diferentes: ver a fonte).'}
        {dados.naoDetalhadoPorMotivo?.length > 0 && <> Não detalhado por motivo:{' '}
          {dados.naoDetalhadoPorMotivo.map(m => m.descricao + ' ' + pontos(m.percentualDoPl)).join('; ')}.</>}</p>
    </>}
  </section>;
}
