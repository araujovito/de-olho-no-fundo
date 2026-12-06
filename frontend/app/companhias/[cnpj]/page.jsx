import Moldura from '../../moldura';
import Aviso from '../../componentes/Aviso';
import TabelaDados from '../../componentes/TabelaDados';
import { consultar } from '../../api.mjs';
import { cnpjCompanhia, dataDfp, resumoDfp, urlCvm } from '../dados.mjs';

export const dynamic = 'force-dynamic';
export const metadata = { title: 'Ficha da companhia' };
const brl = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });

function Documento({ dados }) {
  if (!dados) return 'Não disponível nesta base';
  const link = urlCvm(dados.linkDocumento);
  const rotulo = `DFP de ${dataDfp(dados.dataReferencia)} · v${dados.versao}`;
  return <>{link ? <a href={link}>{rotulo}</a> : rotulo} · entregue em {dataDfp(dados.dataEntrega)}</>;
}

export default async function FichaCompanhia({ params }) {
  const { cnpj } = await params;
  const r = cnpjCompanhia(cnpj) ? await consultar('/api/companhias/' + cnpj) : { modo: 'ausente' };
  const d = r.dados;
  if (r.modo !== 'api' || !d?.companhia || !Array.isArray(d.exercicios)) return <Moldura pagina="companhias">
    <h1>Ficha da companhia</h1><Aviso>{r.modo === 'ausente' ? 'Companhia não encontrada na base.' : 'A ficha não está disponível nesta conexão.'}</Aviso>
    <p><a href="/companhias">Voltar para companhias</a></p>
  </Moldura>;

  const { entrega, numeros, pendente } = resumoDfp(d);
  return <Moldura pagina="companhias">
    <p><a href="/companhias">Voltar para companhias</a></p>
    <div className="produto">
      <p className="tipo">Demonstrações financeiras anuais · CVM</p>
      <h1>{d.companhia.denominacaoSocial}</h1>
      <p>CNPJ {d.companhia.cnpj}{d.companhia.setorAtividade ? ' · ' + d.companhia.setorAtividade : ''}</p>
    </div>
    <dl>
      <dt>DFP indexada mais recente, por exercício</dt><dd><Documento dados={entrega} /></dd>
      <dt>Origem dos números mais recentes importados</dt><dd><Documento dados={numeros} /></dd>
    </dl>
    {pendente && <Aviso>Há uma DFP mais nova no índice, mas os números dela ainda não estão disponíveis nesta base.</Aviso>}
    {!numeros ? <p>Nenhum número anual foi importado. Isso não significa que a companhia não tenha publicado demonstrações.</p>
      : <section className="secao" aria-label="Números anuais importados">
        <h2>Histórico anual importado</h2>
        {[...d.exercicios].reverse().map(e => <section key={e.dataReferencia} aria-label={'DFP de ' + dataDfp(e.dataReferencia)}>
          <h3>{dataDfp(e.dataReferencia)}</h3>
          <p><Documento dados={e} /> · demonstração {e.base === 'CONSOLIDADO' ? 'consolidada' : 'individual'}</p>
          {e.motivoBase && <p>{e.motivoBase}</p>}
          <TabelaDados rotulo={'Valores em reais, ' + dataDfp(e.dataReferencia)} densa>
            <thead><tr><th scope="col">Indicador</th><th scope="col">Valor</th><th scope="col">Origem ou motivo</th></tr></thead>
            <tbody>{[...(e.numeros ?? []), ...(e.calculos ?? [])].map(n => <tr key={n.indicador}>
              <th scope="row">{n.rotulo}</th>
              <td>{Number.isFinite(n.valorReais) ? brl.format(n.valorReais) : n.situacao === 'NAO_SE_APLICA' ? 'Não se aplica' : 'Não localizado'}</td>
              <td>{n.calculo ? ['Cálculo', n.formula, n.motivo].filter(Boolean).join(' · ') :
                [n.codigoConta, n.arquivo, n.linha && 'linha ' + n.linha, n.motivo].filter(Boolean).join(' · ') || '–'}</td>
            </tr>)}</tbody>
          </TabelaDados>
        </section>)}
      </section>}
  </Moldura>;
}
