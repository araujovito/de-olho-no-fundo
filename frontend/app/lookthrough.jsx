import Aviso from './componentes/Aviso';
import TabelaDados from './componentes/TabelaDados';
import { competencia, linkDocumento, pontos, reaisCda } from './devedores.mjs';

const partes = [
  ['direta', 'Direta', 'Posições da própria CDA do RURA11, exceto cotas de outros fundos'],
  ['indiretaDetalhada', 'Indireta detalhada', 'Cotas de Fiagros abertas pela CDA de cada fundo investido, na proporção da participação'],
  ['indiretaNaoDetalhada', 'Indireta não detalhada', 'Cotas que não puderam ser abertas (motivos abaixo)'],
];

function Fonte({ fonte }) {
  const docs = fonte?.documentos ?? [];
  if (docs.length === 0) return '–';
  if (docs.length === 1) return <a href={linkDocumento(docs[0])} target="_blank" rel="noreferrer">CDA {docs[0]}</a>;
  return docs.length + ' CDAs (Fundos.NET)';
}

export default function LookThrough({ estado, dados }) {
  return <section id="lookthrough" className="secao" aria-labelledby="titulo-lookthrough">
    <div className="secao-cab">
      <h2 id="titulo-lookthrough">Look-through: Fiagros dentro do Fiagro</h2>
      {dados && <span className="data-base">CDA <strong>{competencia(dados.competencia)}</strong> · cálculo versão {dados.versao?.versao}</span>}
    </div>
    {!dados ? <Aviso>{estado === 'sem-api' ? 'O look-through vem da API do projeto, que não está configurada aqui.'
      : estado === 'ausente' ? 'Não há look-through publicado para a competência da CDA usada acima.'
        : 'Não foi possível consultar o look-through agora.'}</Aviso> : <>
      <p className="muted">Patrimônio de {competencia(dados.competencia)} dividido sem contar nada duas vezes. A parte indireta
        é por emissor declarado nas CDAs dos fundos investidos, não por devedor.</p>
      <TabelaDados rotulo="Look-through do patrimônio" densa>
          <thead><tr><th scope="col" className="fixa">Parcela</th><th scope="col" className="numero">Valor (R$)</th>
            <th scope="col" className="numero">% do PL</th><th scope="col">Fonte</th></tr></thead>
          <tbody>{partes.map(([campo, nome, texto]) => <tr key={campo}>
            <th scope="row" className="fixa quebra">{nome}<small>{texto}</small></th>
            <td className="numero">{reaisCda(dados[campo]?.valor)}</td>
            <td className="numero">{pontos(dados[campo]?.percentualDoPl)}</td>
            <td><Fonte fonte={dados[campo]?.fonte} /></td>
          </tr>)}</tbody>
          <tfoot><tr><th scope="row" className="fixa">Soma</th><td className="numero">{reaisCda(dados.soma)}</td><td className="numero">100,0%</td>
            <td>{dados.somaIgualAoPl ? 'Igual ao PL da CDA' : 'Diferente do PL da CDA'} ({reaisCda(dados.patrimonioLiquido)})</td></tr></tfoot>
        </TabelaDados>
      {dados.naoDetalhadoPorMotivo?.length > 0 && <p className="legenda">Não detalhado, por motivo:{' '}
        {dados.naoDetalhadoPorMotivo.map(m => m.descricao + ' (' + pontos(m.percentualDoPl) + ' do PL)').join('; ')}.</p>}
      <p className="legenda"><a href={'/lookthrough?competencia=' + dados.competencia}>Detalhe do look-through de{' '}
        {competencia(dados.competencia)}</a>: maiores emissores declarados, cada parcela não detalhada com o nó do XML e os
        casos de recuperação com as evidências.</p>
    </>}
  </section>;
}
