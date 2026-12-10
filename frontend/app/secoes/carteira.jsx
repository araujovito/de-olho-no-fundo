// Carteira da CDA: o recorte de crédito privado, com filtro e ordem num formulário GET renderizado no servidor. Sem
// JavaScript no navegador: a busca vira ?busca=…&ordem=… e a página volta já filtrada (o link pode ser compartilhado).
// Posição com prazo de confidencialidade nunca chega aqui: adaptarCarteira recusa a resposta inteira.
import Aviso from '../componentes/Aviso';
import LinhaDeFonte from '../componentes/LinhaDeFonte';
import TabelaDados, { atributosDeBloco } from '../componentes/TabelaDados';
import { brl, dia, fontes, percentual, mes, plCarteira, posicoes, selecionar } from '../dados.mjs';

/**
 * carteira: { modo, dados } de carregarCarteira; busca, ordem: parâmetros da URL; codigo: o da consulta de CRA; papeis:
 * a tabela vira blocos no celular da direção Z.
 */
export default function Carteira({ carteira, busca = '', ordem = 'maior', codigo, papeis = false }) {
  const b = atributosDeBloco(papeis);
  const { modo, dados } = carteira;
  const amostra = modo === 'amostra';
  const disponivel = amostra || modo === 'api';
  const fonte = amostra ? fontes.cda : dados?.fonteUrl;
  const patrimonio = amostra ? plCarteira : dados?.patrimonioLiquido;
  const itens = amostra ? posicoes : (dados?.posicoes ?? []).map(p => ({
    id: dados.documentoId + ':' + p.ordem,
    nome: p.emissorNome || p.emissorCnpj || 'Emissor não informado',
    tipo: p.tipo ?? 'Tipo não informado', papel: 'Emissor declarado na CDA',
    devedor: 'Não confirmado nesta ficha', vencimento: p.vencimento, valor: p.valor,
    caminhoXml: p.caminhoXml,
  }));
  const ordemValida = ordem === 'menor' ? 'menor' : 'maior';
  const linhas = selecionar(itens, busca, ordemValida);
  return <section id="carteira" className="secao" aria-labelledby="titulo-carteira">
    <div className="secao-cab">
      <h2 id="titulo-carteira">Posições de crédito na CDA</h2>
      {disponivel && <span className="data-base">{amostra ? 'Amostra oficial · 09/2026' : <>CDA importada · <strong>{mes(dados.competencia)}</strong></>}</span>}
    </div>
    <p className="muted">{amostra ? 'Amostra de três posições oficiais, não a carteira inteira.' : 'Recorte de crédito privado e agronegócio divulgado na CDA, trimestral: não é a carteira de hoje.'} Emissor não é devedor.</p>
    {!disponivel ? <Aviso>{modo === 'sem-cda' ? 'Nenhuma CDA vigente e validada disponível na base.' : 'Não foi possível consultar a carteira. Nenhuma amostra foi usada no lugar.'}</Aviso> : <>
    {(!amostra && dados.temRestricoes) && <Aviso>Posições com prazo de confidencialidade não são exibidas no recorte.</Aviso>}
    <form className="tools" method="get" action="/carteira#carteira" role="search" aria-label="Filtrar posições da CDA">
      <div><label htmlFor="filtro">Filtrar posições</label>
        <input id="filtro" name="busca" type="search" placeholder="Ex.: VERT ou CRA" defaultValue={busca} maxLength={64} /></div>
      <div><label htmlFor="ordem">Ordenar por valor</label>
        <select id="ordem" name="ordem" defaultValue={ordemValida}>
          <option value="maior">Maior primeiro</option><option value="menor">Menor primeiro</option></select></div>
      {codigo && <input type="hidden" name="codigo" value={codigo} />}
      <button type="submit" className="botao">Filtrar</button>
      {busca && <a className="limpar" href="/carteira#carteira">Limpar filtro</a>}
    </form>
    <p className="result">{linhas.length} de {itens.length} posições {amostra ? 'na amostra' : 'divulgadas neste recorte'}{busca && <> com &quot;{busca}&quot;</>}</p>
    {linhas.length === 0 ? <Aviso>{itens.length ? 'Nenhuma posição corresponde à busca.' : 'Sem posições divulgadas neste recorte.'}</Aviso> : <TabelaDados rotulo="Tabela das posições, com emissor, vencimento, valor e % do PL"
        blocos={papeis}>
        <thead {...b.grupo}><tr {...b.linha}><th scope="col" {...b.col}>Emissor declarado</th><th scope="col" className="detail-col" {...b.col}>Devedor</th>
          <th scope="col" className="detail-col" {...b.col}>Vencimento</th><th scope="col" className="numero" {...b.col}>Valor na CDA (R$)</th>
          <th scope="col" className="numero" {...b.col}>% do PL da CDA</th><th scope="col" {...b.col}>Fonte</th></tr></thead>
        <tbody {...b.grupo}>{linhas.map(p => <tr key={p.id} {...b.linha}>
          <th scope="row" {...b.cab}><span>{p.nome}</span><small>{p.tipo} · {p.papel}</small></th>
          <td className="detail-col" {...b.cel('Devedor')}>{p.devedor}</td><td className="detail-col" {...b.cel('Vencimento')}>{dia(p.vencimento)}</td>
          <td className="numero" {...b.cel('Valor na CDA (R$)')}>{brl.format(p.valor).replace(/^R\$\s/, '')}</td>
          <td className="numero" {...b.cel('% do PL da CDA')}>{percentual.format(p.valor / patrimonio)}</td>
          <td {...b.cel('Fonte')}><a href={fonte} target="_blank" rel="noreferrer" aria-label={`Abrir a CDA oficial, ${p.nome}, ${brl.format(p.valor)}`}>CDA</a>{p.caminhoXml && <small title={p.caminhoXml}>Linha {p.id.split(':').at(-1)}</small>}</td>
        </tr>)}</tbody>
      </TabelaDados>}
    <p className="muted legenda">Percentuais calculados com o patrimônio da própria CDA: {brl.format(patrimonio)}. O link abre o documento, não o trecho destacado.</p>
    <LinhaDeFonte documento={amostra ? 'CDA (amostra)' : 'CDA'} url={fonte} id={amostra ? undefined : dados.documentoId}
      competencia={amostra ? '2026-09' : dados.competencia} />
    </>}
  </section>;
}
