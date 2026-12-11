// /itausa/governanca (fase I9 sobre as rotas de I1 e I5): controle com pessoa física agregada, classes de ação,
// partes relacionadas, remuneração por órgão, auditor, práticas do código de governança com a explicação da
// companhia, movimento de ações de controladores e administradores por cargo e classe, e recompras. Itaúsa por padrão;
// as outras seis companhias da camada funda com registro na CVM pelo seletor (?companhia=<CNPJ>).
// Nenhum CPF nem nome de pessoa física: a API não os serve e o modelo ainda barra (governanca/modelo.mjs).
import Moldura from '../../moldura.jsx';
import Aviso from '../../componentes/Aviso';
import { consultar } from '../../api.mjs';
import { Explica } from '../../glossario.mjs';
import { direcaoDaPagina } from '../../ousado/direcao.mjs';
import { COLETA } from '../dados.mjs';
import { ROTA } from '../modelo.mjs';
import { Abertura } from '../blocos.jsx';
import { NavHolding } from '../holding-blocos';
import { ROTAS_HOLDING } from '../holding-dados.mjs';
import { COMPANHIAS, caminhosGovernanca, lerFiltrosGovernanca, validarControle, validarGovernanca } from './modelo.mjs';
import {
  Auditores, Cgvn, ClassesDeAcao, Controle, PartesRelacionadas, Recompras, Remuneracao, Vlmo,
} from './secoes.jsx';
import '../itausa.css';
import '../ficha.css';
import '../holding.css';

export const dynamic = 'force-dynamic';

export const metadata = {
  title: 'Governança da Itaúsa e das investidas',
  description: 'Controle, partes relacionadas, remuneração por órgão, código de governança, movimento de ações da administração e recompras, pelos formulários entregues à CVM.',
  alternates: { canonical: ROTA + '/governanca' },
  robots: { index: false, follow: false },
};

const SECOES = [['#controle', 'Controle'], ['#classes', 'Classes de ação'], ['#partes-relacionadas', 'Partes relacionadas'],
  ['#remuneracao', 'Remuneração'], ['#auditor', 'Auditor'], ['#cgvn', 'Código de governança'],
  ['#vlmo', 'Ações da administração'], ['#recompras', 'Recompras']];

const AVISO = {
  ausente: 'O servidor de dados do projeto não tem este bloco para a companhia escolhida.',
  erro: 'Não foi possível consultar a governança agora.',
  'sem-api': 'A governança vem do servidor de dados do projeto, que não está configurado aqui.',
};
const resolver = (r, validar) => (r.modo === 'api' && validar(r.dados) ? { dados: r.dados }
  : { aviso: r.modo === 'api' ? 'A resposta do servidor de dados veio fora do formato que a página lê.' : AVISO[r.modo] ?? AVISO.erro });

function Seletor({ filtros, direcaoNaUrl }) {
  return <form className="ita-ficha-filtro" method="get" action={ROTA + '/governanca'}>
    <div><label htmlFor="gov-companhia">Companhia</label>
      <select id="gov-companhia" name="companhia" defaultValue={filtros.companhia.cnpj}>
        {COMPANHIAS.map(c => <option key={c.cnpj} value={c.cnpj}>{c.nome}</option>)}</select></div>
    <div><label htmlFor="gov-meses">Meses de movimento de ações</label>
      <select id="gov-meses" name="meses" defaultValue={String(filtros.meses)}>
        {[1, 3, 6, 12, 24].map(m => <option key={m} value={m}>{m}</option>)}</select></div>
    {direcaoNaUrl && <input type="hidden" name="direcao" value={direcaoNaUrl} />}
    <button className="botao" type="submit">Mostrar</button>
  </form>;
}

export default async function PaginaGovernanca({ searchParams }) {
  const busca = (await searchParams) ?? {};
  const filtros = lerFiltrosGovernanca(busca);
  const caminhos = caminhosGovernanca(filtros);
  const [g, c, direcao] = await Promise.all([consultar(caminhos.governanca, { tempo: 8000 }),
    consultar(caminhos.controle, { tempo: 8000 }), direcaoDaPagina(busca)]);
  const z = direcao === 'z';
  const direcaoNaUrl = typeof busca.direcao === 'string' && /^[xyz]$/.test(busca.direcao) ? busca.direcao : null;
  const gov = resolver(g, validarGovernanca);
  const ctl = resolver(c, validarControle);
  const nome = filtros.companhia.nome;
  return <Moldura atualizacao={COLETA} pagina="itausa" secoes={SECOES} direcao={direcao}>
    <article className="ita-piloto ita-gov">
      <Abertura titulo={'Governança: ' + nome} linha="Itaúsa e investidas · formulários oficiais"
        resumo="Quem controla, com quem a companhia contrata, quanto paga aos órgãos de administração e o que diz das práticas de governança."
        filhos={<p className="ita-voltar"><a href={ROTA}>← Itaúsa e investidas</a></p>} />
      <NavHolding atual={ROTAS_HOLDING.governanca} />
      <p className="ita-nota ita-ficha-como-ler">Fonte: os formulários que a companhia entrega à <Explica t="CVM" />. O
        FRE (Formulário de Referência) traz controle, partes relacionadas, remuneração e auditor. O CGVN (Informe do
        Código de Governança) diz que práticas a companhia adota e por quê. O VLMO (Valores Mobiliários Negociados e
        Detidos) traz as ações de controladores e administradores, somadas por cargo. Pessoas físicas aparecem só
        somadas, sem nome nem CPF. Pessoas jurídicas aparecem pelo nome e pelo <Explica t="CNPJ" />.</p>
      <Seletor filtros={filtros} direcaoNaUrl={direcaoNaUrl} />
      {filtros.ignorados.length > 0 && <Aviso>Parâmetros fora do formato ({filtros.ignorados.join(', ')}): a página usou
        o padrão.</Aviso>}
      {filtros.companhia.ficha && <p><a href={`${ROTA}/${filtros.companhia.ficha}`}>Ficha de {nome}, com as demonstrações</a></p>}
      <Controle resposta={ctl} z={z} />
      {gov.dados ? <>
        <ClassesDeAcao classes={gov.dados.classes} z={z} />
        <PartesRelacionadas partes={gov.dados.partesRelacionadas} z={z} />
        <Remuneracao remuneracao={gov.dados.remuneracao} z={z} />
        <Auditores auditores={gov.dados.auditores} z={z} />
        <Cgvn cgvn={gov.dados.cgvn} z={z} />
        <Vlmo vlmo={gov.dados.vlmo} z={z} />
        <Recompras recompras={gov.dados.recompras} z={z} />
        {gov.dados.lacunas?.length > 0 && <Aviso bloco titulo="Lacunas.">
          <ul>{gov.dados.lacunas.map(l => <li key={typeof l === 'string' ? l : JSON.stringify(l)} data-origem="api">
            {typeof l === 'string' ? l : l.motivo ?? l.descricao ?? JSON.stringify(l)}</li>)}</ul></Aviso>}
      </> : SECOES.slice(1).map(([id, titulo]) => <section key={id} className="ita-secao" id={id.slice(1)}
        aria-labelledby={'titulo-' + id.slice(1)}><h2 id={'titulo-' + id.slice(1)}>{titulo}</h2><Aviso>{gov.aviso}</Aviso></section>)}
    </article>
  </Moldura>;
}
