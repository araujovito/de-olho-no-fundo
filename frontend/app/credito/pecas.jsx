// Peças da ficha de crédito usadas pela página padrão e pelas direções visuais (app/ousado/).
import Aviso from '../componentes/Aviso';
import Selo from '../componentes/Selo';
import TabelaDados, { atributosDeBloco } from '../componentes/TabelaDados';
import { brl, dia } from '../dados.mjs';
import { milhoes, pontos } from '../devedores.mjs';

export const Fonte = ({ f, children }) => f?.fonte
  ? <a href={f.fonte} target="_blank" rel="noreferrer">{children ?? f.documento + ' (Fundos.NET ' + f.documentoId + ')'}</a>
  : 'Fonte não informada';

const rotulosVinculo = {
  POR_CODIGO: 'Pelo código', NOME_NO_RELATORIO: 'Nome no relatório', PROVAVEL: 'Provável (conciliação)',
  NAO_SERVIDO: 'Não informado',
};
const rotulosOrigem = { DF: 'Demonstração financeira', CDA: 'CDA', RELATORIO: 'Relatório gerencial' };
const confiancas = { ALTA: 'alta', MEDIA: 'média', BAIXA: 'baixa' };
export const garantias = {
  SEM_DETALHE: 'A nota informa que há garantias, sem descrever quais',
  SEM_GARANTIA_DECLARADA: 'A nota declara que a operação não conta com garantias',
  NAO_RECONHECIDA: 'A nota fala de garantia em termos que a leitura não reconhece: ver o texto',
};

function valorDaLinha(l) {
  if (Number.isFinite(l.valor)) return brl.format(l.valor);
  if (Number.isFinite(l.valorMilhoes)) return milhoes(l.valorMilhoes);
  if (l.impresso === '-') return '-';
  return 'Não informado';
}

function detalheDaLinha(l) {
  if (l.origem === 'CDA' && l.vinculo === 'PROVAVEL') {
    return ['Confiança ' + (confiancas[l.confianca] ?? 'não informada') + ' do par na conciliação, etapa ' + (l.etapa ?? '?')
      + (l.motivoHistorico ? ' (histórico não confirma a continuidade: ' + l.motivoHistorico + ')' : ''),
      l.remuneracao && 'remuneração na CDA ' + l.remuneracao, l.detalhe].filter(Boolean).join(' · ');
  }
  if (l.origem === 'RELATORIO' && l.vinculo === 'NOME_NO_RELATORIO') {
    return [l.detalhe, l.indexador && Number.isFinite(l.taxa) ? l.indexador + ' ' + pontos(l.taxa) : null].filter(Boolean).join(' · ');
  }
  return l.detalhe;
}

export const porCento = n => n.toLocaleString('pt-BR') + '%';

/** Documentos novos do Fundos.NET que citam o código. Mostra o trecho e o link; não diz se o título foi pago. */
export function SecaoAlertas({ codigo, a }) {
  return <section className="secao" id="alertas" aria-labelledby="titulo-alertas">
    <h2 id="titulo-alertas">Documentos novos que citam o código</h2>
    <p className="muted">Uma verificação periódica procura {codigo} nos documentos entregues ao Fundos.NET
      {a.origens?.length ? ' (' + a.origens.join('; ') + ')' : ''}{a.desde ? ' a partir de ' + dia(a.desde) : ''}. Cada aviso
      diz só que o documento cita o código, com o trecho literal: o que o documento afirma é leitura de quem abre o link.</p>
    {a.estado === 'sem-api' && <Aviso>A API do projeto não está configurada aqui: os avisos de documentos novos não aparecem.</Aviso>}
    {a.estado === 'erro' && <Aviso>Não foi possível consultar os avisos de documentos novos agora.</Aviso>}
    {a.estado === 'fora-da-lista' && <Aviso>Este código não está na lista de acompanhamento.</Aviso>}
    {a.estado === 'nada-verificado' && <Aviso>O código está na lista de acompanhamento, mas nenhum documento foi verificado ainda.</Aviso>}
    {a.estado === 'sem-citacao' && <Aviso>Nenhum dos {a.documentosVerificados} documentos verificados até {a.ultimaVerificacao} cita o código.</Aviso>}
    {a.estado === 'com-citacao' && <ul className="lista-alertas">{a.alertas.map(x => <li key={x.documentoId}>
      <p><strong>Documento novo cita o código:</strong> <a href={x.fonte} target="_blank" rel="noreferrer">{x.documento} (Fundos.NET {x.documentoId})</a>,
        entregue em {x.entrega}, versão {x.versao}{x.substituida ? ' ' : ''}{x.substituida && <Selo tipo="ausente">{x.status}</Selo>}.
        {x.ocorrencias > 1 ? ' O código aparece ' + x.ocorrencias + ' vezes; o trecho é o da primeira.' : ''}</p>
      <blockquote><p>{x.trecho}</p></blockquote>
    </li>)}</ul>}
    {a.criterios?.length > 0 && <p className="muted legenda">Na lista por: {a.criterios.join('; ')}. {a.criterio}
      {a.ultimaVerificacao ? ' Última verificação em ' + a.ultimaVerificacao + '.' : ''}</p>}
  </section>;
}


/** Histórico do título por data-base: de onde vem cada linha e como se liga ao código. */
export function SecaoHistorico({ linhas, papeis = false }) {
  const b = atributosDeBloco(papeis);
  return <>
    <section className="secao" id="historico" aria-labelledby="titulo-historico">
      <h2 id="titulo-historico">Histórico por data-base</h2>
      <p className="muted">Cada linha diz de onde vem e como se liga ao título. A CDA e o relatório gerencial não trazem o
        código. Por isso, a posição da CDA aparece como vínculo provável: mesmo vencimento e valor da DF na data-base; nos
        outros trimestres, mesmo vencimento e emissor. A linha do relatório é a que a conciliação ligou a essa posição.
        Valores de fontes diferentes não são somados nem substituídos.</p>
      <TabelaDados rotulo="Histórico do título por data-base" densa blocos={papeis}>
        <thead {...b.grupo}><tr {...b.linha}><th scope="col" className="fixa" {...b.col}>Data-base</th><th scope="col" {...b.col}>Fonte</th>
          <th scope="col" {...b.col}>Vínculo com o código</th><th scope="col" className="numero" {...b.col}>Valor</th>
          <th scope="col" {...b.col}>Detalhe</th><th scope="col" {...b.col}>Documento</th></tr></thead>
        <tbody {...b.grupo}>{linhas.map((l, i) => <tr key={i} {...b.linha}>
          <th scope="row" className="fixa" {...b.cab}>{dia(l.dataBase)}</th>
          <td {...b.cel('Fonte')}>{rotulosOrigem[l.origem]}</td>
          <td {...b.cel('Vínculo')}><Selo tipo={l.vinculo === 'POR_CODIGO' ? 'marca' : l.vinculo === 'NAO_SERVIDO' ? 'ausente' : 'neutro'}>{rotulosVinculo[l.vinculo]}</Selo></td>
          <td className="numero" {...b.cel('Valor')}>{valorDaLinha(l)}</td>
          <td className="quebra" {...b.cel('Detalhe')}>{detalheDaLinha(l)}</td>
          <td {...b.cel('Documento')}>{l.fonte ? <a href={l.fonte} target="_blank" rel="noreferrer">{l.documentoId ? 'Fundos.NET ' + l.documentoId : 'Abrir'}</a> : 'Não informado'}</td>
        </tr>)}</tbody>
      </TabelaDados>
      <p className="muted legenda">Valor da posição do fundo, não saldo da emissão. O relatório gerencial imprime R$ milhões com uma casa; a DF, R$ mil; a CDA, reais.
        CDA só das competências com conciliação liberada para publicação.</p>
    </section>
  </>;
}
