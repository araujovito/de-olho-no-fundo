// Peças das páginas da holding (/itausa e as quatro telas abaixo dela). Servidor, sem estado: funcionam sem
// JavaScript. O mesmo HTML serve ao visual atual e ao Z (?direcao=z); o Z muda só o CSS (holding.css) e as tabelas,
// que viram blocos no celular (TabelaDados com blocos).
import Aviso from '../componentes/Aviso';
import { ExplicaLista } from '../glossario.mjs';
import { ROTAS_HOLDING, descreverOrigem, rotuloDoEstado, valorEmTexto } from './holding-dados.mjs';

export const PAGINAS_HOLDING = Object.freeze([
  [ROTAS_HOLDING.inicio, 'Visão geral'], [ROTAS_HOLDING.cadeia, 'Cadeia societária'],
  [ROTAS_HOLDING.conciliacoes, 'Conciliações'], [ROTAS_HOLDING.somaDasPartes, 'Soma das partes'],
  [ROTAS_HOLDING.proventos, 'Proventos'], [ROTAS_HOLDING.riscoSetorial, 'Riscos por setor'],
  [ROTAS_HOLDING.governanca, 'Governança'],
]);

/** Navegação entre as páginas da holding, com a atual marcada. */
export function NavHolding({ atual }) {
  return <nav className="z-itausa-nav" aria-label="Páginas da Itaúsa">
    <ul>{PAGINAS_HOLDING.map(([href, rotulo]) => <li key={href}>
      <a href={href} aria-current={href === atual ? 'page' : undefined}>{rotulo}</a></li>)}</ul>
  </nav>;
}

/** Abertura: chapéu, título único da página (h1), resumo e a linha de datas das bases. */
export function AberturaHolding({ chapeu, titulo, resumo, datas, atual, children }) {
  return <header className="z-itausa-abertura">
    <p className="z-itausa-chapeu">{chapeu}</p>
    <h1>{titulo}</h1>
    {resumo && <p className="z-itausa-resumo">{resumo}</p>}
    {datas && <p className="z-itausa-datas">{datas}</p>}
    {children}
    <NavHolding atual={atual} />
  </header>;
}

/**
 * Um número da API com o estado: ausente aparece escrito ("Não localizado"), com o motivo; cálculo leva o rótulo
 * "cálculo" e a fórmula quando a API a manda. Nunca zero no lugar de ausente.
 */
export function Num({ n, casas = 3, comEstado = false }) {
  const t = valorEmTexto(n, { casas });
  if (t.ausente) return <span className="z-itausa-ausente">{t.texto}{t.motivo && <small data-origem="api">{t.motivo}</small>}</span>;
  return <span className="z-itausa-num">{t.texto}
    {(comEstado || t.calculado) && n.estado !== 'informado' && <small className="z-itausa-estado">{rotuloDoEstado(n.estado)}</small>}
  </span>;
}

/** Origem de um número: quem publicou, documento, página ou linha, SHA-256 e link. Número do RI leva o rótulo. */
export function Origem({ origem, prefixo = 'Fonte', comum = null }) {
  const o = descreverOrigem(origem, comum);
  if (!o) return null;
  return <small className={'z-itausa-origem' + (o.gerencial ? ' z-itausa-gerencial' : '')}>
    {o.curta ? 'Fonte' : prefixo}: {o.href ? <a href={o.href} target="_blank" rel="noreferrer">{o.texto}</a> : o.texto}</small>;
}

/** Valor e origem juntos, o padrão de cada célula com número. */
export function NumComOrigem({ n, casas, comEstado, comum }) {
  return <><Num n={n} casas={casas} comEstado={comEstado} />{n?.origem && <Origem origem={n.origem} comum={comum} />}
    {n?.formula && <small className="z-itausa-formula" data-origem="api">{n.formula}</small>}</>;
}

/**
 * Siglas e termos da página, explicados no alto, antes da primeira vez em que aparecem (docs/ROTEIRO-leitura.md,
 * princípio 3): uma frase por termo, com a explicação do glossário no contexto de companhia.
 */
export function TermosDaPagina({ termos }) {
  return <p className="z-itausa-legenda">Siglas e termos desta página. <ExplicaLista termos={termos} contexto="companhia" emFrases /></p>;
}

/** Aviso neutro quando a API não responde: diz o que falta e não põe número no lugar. */
export function AvisoDaApi({ modo, oque }) {
  const plural = /^(As|Os) /.test(oque);
  const texto = modo === 'data-invalida' ? 'A data informada não existe ou está fora do formato. Nenhum outro período foi usado.'
    : modo === 'sem-api' ? `${oque} ${plural ? 'vêm' : 'vem'} do servidor de dados do projeto, que não está configurado aqui.`
    : modo === 'ausente' ? `${oque} não ${plural ? 'têm' : 'tem'} dado publicado para esta consulta. Nenhum valor foi estimado.`
      : `Não foi possível consultar ${oque.toLowerCase()} agora. Nenhum valor foi estimado.`;
  return <Aviso>{texto}</Aviso>;
}

/** Selo do estado de uma conciliação: sempre texto, com textura para diferença e borda tracejada para ausência. */
export function SeloEstado({ estado, children }) {
  const classe = estado === 'conciliado' ? 'z-itausa-selo'
    : /^divergente/.test(estado ?? '') ? 'z-itausa-selo z-itausa-selo-diferenca' : 'z-itausa-selo z-itausa-selo-ausente';
  return <span className={classe}>{children}</span>;
}
