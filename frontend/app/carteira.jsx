'use client';

import Aviso from './componentes/Aviso';
import LinhaDeFonte from './componentes/LinhaDeFonte';
import TabelaDados from './componentes/TabelaDados';
import { useState } from 'react';
import { brl, dia, fontes, percentual, mes, plCarteira, posicoes, selecionar } from './dados.mjs';

export default function Carteira({ carteira }) {
  const [busca, buscar] = useState('');
  const [ordem, ordenar] = useState('maior');
  const { modo, dados } = carteira;
  const amostra = modo === 'amostra';
  const disponivel = amostra || modo === 'api';
  const fonte = amostra ? fontes.cda : dados?.fonteUrl;
  const patrimonio = amostra ? plCarteira : dados?.patrimonioLiquido;
  const itens = amostra ? posicoes : (dados?.posicoes ?? []).map(p => ({
    id: dados.documentoId + ':' + p.ordem,
    nome: p.emissorNome || p.emissorCnpj || 'Emissor não informado',
    tipo: 'Crédito privado', papel: 'Emissor declarado na CDA',
    devedor: 'Não confirmado nesta ficha', vencimento: p.vencimento, valor: p.valor,
    caminhoXml: p.caminhoXml,
  }));
  const linhas = selecionar(itens, busca, ordem);
  return <section id="carteira" className="secao" aria-labelledby="titulo-carteira">
    <div className="secao-cab">
      <h2 id="titulo-carteira">Carteira: posições de crédito (CDA)</h2>
      {disponivel && <span className="data-base">{amostra ? 'Amostra oficial · 09/2026' : 'CDA importada · ' + mes(dados.competencia)}</span>}
    </div>
    <p className="muted">{amostra ? 'Amostra de três posições oficiais, não a carteira inteira.' : 'Recorte de crédito privado e agronegócio divulgado na CDA.'} Emissor não é devedor.</p>
    {!disponivel ? <Aviso>{modo === 'sem-cda' ? 'Nenhuma CDA vigente e validada disponível na base.' : 'Não foi possível consultar a carteira. Nenhuma amostra foi usada no lugar.'}</Aviso> : <>
    {(!amostra && dados.temRestricoes) && <Aviso>Posições com restrição não são exibidas no recorte.</Aviso>}
    <div className="tools">
      <div><label htmlFor="filtro">Filtrar posições</label><input id="filtro" type="search" placeholder="Ex.: VERT ou CRA" value={busca} onChange={e => buscar(e.target.value)} /></div>
      <div><label htmlFor="ordem">Ordenar por valor</label><select id="ordem" value={ordem} onChange={e => ordenar(e.target.value)}><option value="maior">Maior primeiro</option><option value="menor">Menor primeiro</option></select></div>
    </div>
    <p className="result" aria-live="polite">{linhas.length} de {itens.length} posições {amostra ? 'na amostra' : 'divulgadas neste recorte'}</p>
    {linhas.length === 0 ? <Aviso>{itens.length ? 'Nenhuma posição corresponde à busca.' : 'Sem posições divulgadas neste recorte.'}</Aviso> : <TabelaDados rotulo="Tabela de posições">
        <thead><tr><th scope="col">Emissor</th><th scope="col" className="detail-col">Devedor</th><th scope="col" className="detail-col">Vencimento</th><th scope="col" className="numero">Valor na CDA</th><th scope="col" className="numero">% do PL da CDA</th><th scope="col">Fonte</th></tr></thead>
        <tbody>{linhas.map(p => <tr key={p.id}>
          <th scope="row"><span>{p.nome}</span><small>{p.tipo} · {p.papel}</small></th>
          <td className="detail-col">{p.devedor}</td><td className="detail-col">{dia(p.vencimento)}</td><td className="numero">{brl.format(p.valor)}</td>
          <td className="numero">{percentual.format(p.valor / patrimonio)}</td>
          <td><a href={fonte} target="_blank" rel="noreferrer" aria-label={`Abrir CDA oficial, ${p.nome}, ${brl.format(p.valor)}`}>CDA</a>{p.caminhoXml && <small title={p.caminhoXml}>Linha {p.id.split(':').at(-1)}</small>}</td>
        </tr>)}</tbody>
      </TabelaDados>}
    <p className="muted legenda">Percentuais calculados com o patrimônio da própria CDA: {brl.format(patrimonio)}. O link abre o documento, não o trecho destacado.</p>
    <LinhaDeFonte documento={amostra ? 'CDA (amostra)' : 'CDA'} url={fonte} id={amostra ? undefined : dados.documentoId}
      competencia={amostra ? '2026-09' : dados.competencia} />
    </>}
  </section>;
}
