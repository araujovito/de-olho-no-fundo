// Ficha de cada empresa da camada funda Itaúsa (fase I9): a holding e as sete investidas. O recorte do RI e do ITR que
// a página já tinha (balanço, 3T25 × 3T26, balanços anuais, vínculo) continua, rotulado como antes; entram as
// demonstrações completas da API (todas as contas, individual e consolidado, última versão × versão vigente numa data
// de corte, ponte entre publicações) e a ligação com a página de governança. A Copa Energia, sem registro na CVM,
// aparece como lacuna declarada. Funciona no visual atual e na direção Z (?direcao=z).
import { notFound } from 'next/navigation';
import Moldura from '../../moldura.jsx';
import { consultar } from '../../api.mjs';
import { CONFERIDOS_COMPANHIAS, ExplicaLista, Explica, primeiraOcorrencia } from '../../glossario.mjs';
import { direcaoDaPagina } from '../../ousado/direcao.mjs';
import { COLETA, fonteItausa, fonteNav } from '../dados.mjs';
import { ROTA } from '../modelo.mjs';
import { Abertura, Dados, HistoricoAnual, HistoricoEmpresa, Referencia, dinheiro, porcentagem } from '../blocos.jsx';
import { historicoDaEmpresa } from '../historico.mjs';
import { anualDaEmpresa } from '../anual.mjs';
import Demonstracoes from '../ficha-demonstracoes.jsx';
import { caminhoDemonstracoes, lerFiltros, procurarFicha, respostaDasDemonstracoes } from '../ficha-modelo.mjs';
import '../itausa.css';
import '../ficha.css';

export const dynamic = 'force-dynamic';

export async function generateMetadata({ params }) {
  const f = procurarFicha((await params).empresa);
  if (!f) return {};
  return { title: f.nome + (f.papel === 'holding' ? ' · Demonstrações da holding' : ' · Análise de investida'),
    description: f.tese, robots: { index: false, follow: false }, alternates: { canonical: `${ROTA}/${f.id}` } };
}

const cnpjFormatado = c => c.replace(/^(\d{2})(\d{3})(\d{3})(\d{4})(\d{2})$/, '$1.$2.$3/$4-$5');
const JA_EXPLICADOS = ['CVM', 'DFP', 'CNPJ'];

/** Termos do glossário que o texto fixo da ficha usa, além dos explicados na linha de leitura (CDI na NTS, por exemplo). */
function termosDoTexto(f) {
  const texto = JSON.stringify([f.tese, f.numeros, f.separacao, f.acompanhar, f.metodo]);
  return CONFERIDOS_COMPANHIAS.filter(t => !JA_EXPLICADOS.includes(t) && primeiraOcorrencia(texto, t) >= 0);
}

function ComoLer({ f }) {
  const extras = termosDoTexto(f);
  return <p className="ita-nota ita-ficha-como-ler">Os documentos oficiais vêm da <Explica t="CVM" />. A <Explica t="DFP" /> é
    o balanço anual; o ITR (Informações Trimestrais) é o formulário de cada trimestre. <Explica t="CNPJ" />:{' '}
    {cnpjFormatado(f.cnpj)}.{extras.length > 0 && <> Termos desta ficha. <ExplicaLista termos={extras} contexto="companhia" emFrases /></>}</p>;
}

function Governanca({ f }) {
  if (f.semRegistro) return null;
  return <section className="ita-secao" id="governanca" aria-labelledby="titulo-governanca">
    <h2 id="titulo-governanca">Governança e controle</h2>
    <p>Quem controla, partes relacionadas, remuneração por órgão, práticas de governança declaradas, movimento de ações
      de administradores e recompras, pelos formulários entregues à CVM.</p>
    <p><a href={`${ROTA}/governanca?companhia=${f.cnpj}`}>Ver a governança de {f.nome}</a></p>
  </section>;
}

export default async function FichaEmpresa({ params, searchParams }) {
  const f = procurarFicha((await params).empresa);
  if (!f) notFound();
  const busca = (await searchParams) ?? {};
  const filtros = lerFiltros(busca, f);
  const [resposta, direcao] = await Promise.all([
    consultar(caminhoDemonstracoes(f.cnpj, filtros), { tempo: 8000 }), direcaoDaPagina(busca)]);
  const z = direcao === 'z';
  const direcaoNaUrl = typeof busca.direcao === 'string' && /^[xyz]$/.test(busca.direcao) ? busca.direcao : null;
  const holding = f.papel === 'holding';
  const anual = holding ? [] : anualDaEmpresa(f.id);
  const historico = holding ? [] : historicoDaEmpresa(f.id);
  const secoes = holding
    ? [['#demonstracoes', 'Demonstrações'], ['#governanca', 'Governança']]
    : [['#balanco', 'Balanço'], ['#historico', '3T25 × 3T26'], ...(anual.length ? [['#exercicios', 'Balanços anuais']] : []),
      ['#demonstracoes', 'Demonstrações'], ['#vinculo', 'Vínculo com a Itaúsa'],
      ...(f.semRegistro ? [] : [['#governanca', 'Governança']]), ['#acompanhamento', 'O que acompanhar']];
  return <Moldura atualizacao={COLETA} pagina="itausa" secoes={secoes} direcao={direcao}>
    <article className="ita-piloto ita-ficha">
      <Abertura titulo={f.nome} linha={f.setor + ' · ' + f.codigo} resumo={f.tese}
        semFonte="tese: resume a lista de números abaixo, cada um com a fonte; número de comparação sem fonte própria fica como pendência em docs/ROTEIRO-itausa.md"
        filhos={<p className="ita-voltar"><a href={ROTA + (holding ? '' : '#portfolio')}>← Itaúsa e investidas</a></p>} />
      <ComoLer f={f} />
      {!holding && <>
        <section className="ita-secao" id="balanco" aria-labelledby="titulo-balanco">
          <h2 id="titulo-balanco">Balanço e operação da empresa</h2>
          <Dados numeros={f.numeros} />
          <p className="ita-destaque">{f.separacao}</p>
        </section>
        <HistoricoEmpresa linhas={historico} />
        <HistoricoAnual linhas={anual} />
      </>}
      <Demonstracoes ficha={f} filtros={filtros} resposta={respostaDasDemonstracoes(resposta, f, filtros)} z={z} direcaoNaUrl={direcaoNaUrl} />
      {!holding && <section className="ita-secao" id="vinculo" aria-labelledby="titulo-vinculo">
        <h2 id="titulo-vinculo">Vínculo com a Itaúsa</h2>
        <dl className="ita-resumo">
          <div><dt>Capital total detido, direto e indireto</dt><dd>{porcentagem(f.participacao)}
            <small>Posição utilizada no quadro de 30/10/2026</small><Referencia fonte={fonteNav} /></dd></div>
          <div><dt>Valor da participação no quadro de 30/10/2026</dt><dd>{dinheiro(f.valor)}
            <small>{f.metodo}</small><Referencia fonte={fonteNav} /></dd></div>
          <div><dt>Contribuição no recorrente divulgado da Itaúsa</dt><dd>{dinheiro(f.rep)}
            <small>3T26 · não é o lucro próprio nem caixa recebido</small><Referencia fonte={fonteItausa(3)} /></dd></div>
        </dl>
      </section>}
      <Governanca f={f} />
      {!holding && <section className="ita-secao" id="acompanhamento" aria-labelledby="titulo-acompanhamento">
        <h2 id="titulo-acompanhamento">O que acompanhar</h2>
        <ul className="ita-acompanhar">{f.acompanhar.map(p => <li key={p}>{p}</li>)}</ul>
        <p className="ita-nota">O comparativo cobre apenas os períodos documentados. {anual.length ? 'O histórico anual é um piloto de dois exercícios.' : 'O histórico anual ainda não está disponível nesta ficha.'}</p>
      </section>}
    </article>
  </Moldura>;
}
