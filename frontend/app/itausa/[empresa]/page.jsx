import { notFound } from 'next/navigation';
import Moldura from '../../moldura.jsx';
import { COLETA, EMPRESAS, fonteItausa, fonteNav } from '../dados.mjs';
import { ROTA, procurarEmpresa, urlDaEmpresa } from '../modelo.mjs';
import { Abertura, Dados, HistoricoAnual, HistoricoEmpresa, Referencia, dinheiro, porcentagem } from '../blocos.jsx';
import { historicoDaEmpresa } from '../historico.mjs';
import { anualDaEmpresa } from '../anual.mjs';
import '../itausa.css';

export const dynamicParams = false;
export const generateStaticParams = () => EMPRESAS.map(({ id }) => ({ empresa: id }));

export async function generateMetadata({ params }) {
  const e = procurarEmpresa((await params).empresa);
  if (!e) return {};
  return { title: e.nome + ' · Análise de investida',
    description: e.tese, robots: { index: false, follow: false }, alternates: { canonical: urlDaEmpresa(e.id) } };
}

export default async function FichaInvestida({ params }) {
  const e = procurarEmpresa((await params).empresa);
  if (!e) notFound();
  const anual = anualDaEmpresa(e.id);
  return <Moldura atualizacao={COLETA} pagina="itausa"
    secoes={[['#balanco', 'Balanço'], ['#historico', '3T25 × 3T26'],
      ...(anual.length ? [['#exercicios', 'Balanços anuais']] : []), ['#vinculo', 'Vínculo com a Itaúsa'], ['#acompanhamento', 'O que acompanhar']]}>
    <article className="ita-piloto">
      <Abertura titulo={e.nome} linha={e.setor + ' · ' + e.codigo} resumo={e.tese}
        filhos={<p className="ita-voltar"><a href={ROTA + '#portfolio'}>← Itaúsa e investidas</a></p>} />
      <section className="ita-secao" id="balanco" aria-labelledby="titulo-balanco">
        <h2 id="titulo-balanco">Balanço e operação da empresa</h2>
        <Dados numeros={e.numeros} />
        <p className="ita-destaque">{e.separacao}</p>
      </section>
      <HistoricoEmpresa linhas={historicoDaEmpresa(e.id)} />
      <HistoricoAnual linhas={anual} />
      <section className="ita-secao" id="vinculo" aria-labelledby="titulo-vinculo">
        <h2 id="titulo-vinculo">Vínculo com a Itaúsa</h2>
        <dl className="ita-resumo">
          <div><dt>Capital total detido, direto e indireto</dt><dd>{porcentagem(e.participacao)}
            <small>Posição utilizada no quadro de 30/10/2026</small><Referencia fonte={fonteNav} /></dd></div>
          <div><dt>Valor da participação no quadro de 30/10/2026</dt><dd>{dinheiro(e.valor)}
            <small>{e.metodo}</small><Referencia fonte={fonteNav} /></dd></div>
          <div><dt>Contribuição no recorrente divulgado da Itaúsa</dt><dd>{dinheiro(e.rep)}
            <small>3T26 · não é o lucro próprio nem caixa recebido</small><Referencia fonte={fonteItausa(3)} /></dd></div>
        </dl>
      </section>
      <section className="ita-secao" id="acompanhamento" aria-labelledby="titulo-acompanhamento">
        <h2 id="titulo-acompanhamento">O que acompanhar</h2>
        <ul className="ita-acompanhar">{e.acompanhar.map(p => <li key={p}>{p}</li>)}</ul>
        <p className="ita-nota">O comparativo cobre apenas os períodos documentados. {anual.length ? 'O histórico anual é um piloto de dois exercícios.' : 'O histórico anual ainda não está disponível nesta ficha.'}</p>
      </section>
    </article>
  </Moldura>;
}
