// Ficha do RURA11, a página de referência do site. Abre com análise e gráfico (docs/design/qualidade-visual.md: "falta
// um gráfico protagonista no topo"): o parágrafo factual com cada número ligado ao documento, as barras dos maiores
// devedores do relatório mais recente e a nota que põe essas posições ao lado da ressalva do auditor e da nota 21 da
// DF de junho, com as duas fontes e as duas datas separadas (app/abertura.mjs). Depois, as perguntas do briefing: quem deve, quanto está
// com os maiores, como o PL se divide, o que mudou, onde as fontes divergem e de onde vem cada número; a faixa do
// Informe Mensal fica no bloco do patrimônio. Por fim, "Sua posição".
import Devedores, { GraficoDosMaiores } from './devedores.jsx';
import Divergencias from './divergencias';
import Moldura, { ultimaColeta } from './moldura';
import Aviso from './componentes/Aviso';
import BotaoLista from './componentes/BotaoLista';
import LinhaDeFonte from './componentes/LinhaDeFonte';
import { competencia } from './componentes/formato.mjs';
import Posicao from './posicao.jsx';
import { ComoOPlSeDivide, Concentracao, DeOndeVem, OQueMudouSecao, ResumoHistorico } from './perguntas';
import { consultar } from './api.mjs';
import { mes } from './dados.mjs';
import { Analise, FontesDaAnalise, NotaAuditoria } from './abertura.mjs';
import { ordenar } from './devedores.mjs';
import { carregarCarteira, carregarDevedores, carregarInformes, parametro } from './carga.mjs';
import { metadados } from './metadados.mjs';
import { Sigla } from './glossario.mjs';
import { FUNDOS_COBERTOS } from './minha-lista.mjs';
import { direcaoDaPagina } from './ousado/direcao.mjs';
import { AberturaX, AberturaY } from './ousado/home';
import { AberturaZ, TITULOS_Z } from './ousado/relatorio-home';
import { ListaDeNotas, criarNotas } from './ousado/pecas';
import { selosPorDevedor } from './ousado/situacao.mjs';

const RURA11 = FUNDOS_COBERTOS.find(f => f.rotulo === 'RURA11');

export const dynamic = 'force-dynamic';

export const metadata = metadados({
  titulo: 'RURA11: quem deve ao fundo, com a fonte de cada número',
  descricao: 'Ficha do Fiagro RURA11: devedores, concentração, divisão do PL, mudanças entre trimestres e divergências entre o Relatório Gerencial e a CDA, cada número com o documento oficial de origem.',
  caminho: '/', imagem: 'ficha',
});

export default async function Fundo({ searchParams }) {
  const parametros = await searchParams;
  const pedida = parametro(parametros?.competencia, null, 7);
  const direcao = await direcaoDaPagina(parametros);
  const [{ series, modo }, carteira, devedores, serieLonga] = await Promise.all([
    carregarInformes(), carregarCarteira(), carregarDevedores(pedida),
    consultar('/api/fundos/rura11/serie-longa')]);
  const atual = series[0];
  const { exposicao } = devedores;
  const ltResumo = devedores.lookthrough?.modo === 'api' ? devedores.lookthrough.dados : null;
  const lt = devedores.ltDevedores?.modo === 'api' ? devedores.ltDevedores.dados : null;
  const livro = devedores.livro?.modo === 'api' ? devedores.livro.dados : null;
  const atualizacao = ultimaColeta(atual?.coletadoEm, exposicao?.relatorio?.coletadoEm, exposicao?.ligacao?.cda?.coletadoEm);
  const secoes = [['#auditoria', 'Auditoria'], ['#devedores', 'Devedores'], ['#concentracao', 'Concentração'], ['#pl', 'PL'], ['#mudou', 'Mudanças'],
    ['#divergencias', 'Divergências'], ['#fontes', 'Fontes'], ['#historico', 'Histórico'], ['#posicao', 'Posição']];
  // Sem asOf na Moldura: as datas das três bases já estão ao lado do título (datas-ficha), com o nome de cada documento
  // e a sigla CDA explicada; a linha curta da Moldura repetiria as mesmas datas logo acima.
  const estadoLivro = devedores.livro?.modo ?? devedores.estado;
  // Só o que os componentes de cliente usam atravessa para o navegador (payload RSC): Posicao recebe a cota, os cinco
  // maiores (chave, nome, %PL) e a parcela não detalhada, nunca a exposição inteira.
  const item = { tipo: RURA11.tipo, cnpj: RURA11.cnpj, rotulo: RURA11.rotulo };
  const notas = criarNotas();
  const Abertura = { x: AberturaX, y: AberturaY, z: AberturaZ }[direcao] ?? null;
  const ousada = Abertura && exposicao;
  const z = ousada && direcao === 'z';
  const t = z ? TITULOS_Z : {};
  // Z numera as seções como um relatório; o número do índice é o mesmo que o CSS põe no título.
  const secoesZ = [['#informacoes', 'Informações gerais'], ['#devedores', 'Devedores'], ['#auditoria', 'Auditoria'], ['#uf', 'Exposição por UF'],
    ...secoes.filter(([h]) => h !== '#devedores' && h !== '#auditoria').map(([h, r]) => [h, TITULOS_Z[h.slice(1)] ?? r])].map(([h, r], i, l) => [h, h === '#auditoria' ? r
      : (l.slice(0, i + 1).filter(([x]) => x !== '#auditoria').length) + ' ' + r]);
  return <Moldura atualizacao={atualizacao} pagina="ficha" direcao={ousada ? direcao : null} secoes={!ousada ? secoes
    : direcao === 'z' ? secoesZ : [['#panorama', 'Quem deve'], ...secoes.filter(([h]) => h !== '#devedores'), ['#notas', 'Notas de fonte']]}>
    <section aria-label="Começar pelo Carteira Aberta" style={{paddingBlock:'1rem'}}>
      <p>Entenda onde um fundo investe, quem aparece como devedor e de onde veio cada informação. Teste suas próprias premissas.</p>
      <div style={{display:'flex',flexWrap:'wrap',gap:'0.5rem 1rem'}}>{[['/calculadora','Simular aportes e rendimentos'],['/devedor/fiagroquatrogeracoes','Abrir dossiê de Quatro Gerações'],['/como-foi-feito','Como foi feito'],['/fundos-papel','Explorar outros fundos']].map(([href,rotulo])=><a key={href} href={href} style={{display:'inline-flex',alignItems:'center',minHeight:44}}>{rotulo}</a>)}</div>
    </section>
    {ousada ? <Abertura exposicao={exposicao} informe={atual} modoInforme={modo} livro={livro} selos={selosPorDevedor(exposicao.competencia)}
      notas={notas} meses={devedores.meses} selecionada={devedores.selecionada} item={item} /> : <>
    <section id="panorama" className="produto" aria-labelledby="titulo-panorama">
      <p className="tipo"><Sigla s="Fiagro" />: fundo do agronegócio com cotas em bolsa</p>
      <h1 id="titulo-panorama">RURA11<small>Itaú Asset Rural Fiagro</small></h1>
      <BotaoLista item={{ tipo: RURA11.tipo, cnpj: RURA11.cnpj, rotulo: RURA11.rotulo }} />
      {atual && <p className="data-base datas-ficha">{modo === 'amostra' ? 'Amostra oficial' : 'Base importada'} · Informe
        Mensal <strong>{mes(atual.competencia)}</strong>
        {exposicao && <> · Relatório Gerencial <strong>{competencia(exposicao.competencia)}</strong></>}
        {exposicao?.ligacao && <> · Carteira declarada (CDA, trimestral) <strong>{competencia(exposicao.ligacao.competenciaCda)}</strong></>}</p>}
      {exposicao ? <>
        <div className="abertura">
          <div className="abertura-texto">
            <Analise exposicao={exposicao} informe={atual} />
            <FontesDaAnalise exposicao={exposicao} informe={atual} modoInforme={modo} />
          </div>
          <div className="abertura-grafico">
            <GraficoDosMaiores exposicao={exposicao} livro={livro} fonte={<LinhaDeFonte documento="Relatório Gerencial"
              url={exposicao.relatorio?.url} id={exposicao.relatorio?.documentoId} competencia={exposicao.competencia}
              coletadoEm={exposicao.relatorio?.coletadoEm} />} />
          </div>
        </div>
        <NotaAuditoria exposicao={exposicao} />
      </> : <Aviso>{devedores.estado === 'sem-api'
        ? 'A análise do topo vem da exposição por devedor, servida pela API do projeto, que não está configurada aqui. Nenhum número foi estimado.'
        : devedores.estado === 'ausente' ? 'Não há Relatório Gerencial aceito para analisar. Nenhum valor foi estimado.'
          : 'Não foi possível consultar a exposição por devedor agora. Nenhuma amostra foi usada no lugar.'}</Aviso>}
      <p className="mais"><a href="/risco#piloto-credito">Painel de crédito: o que acompanhar</a></p>
      <p className="legenda aviso-legal">Não é recomendação de investimento nem avaliação de crédito. O site mostra o que os
        documentos oficiais declaram, com a fonte; não dá nota de risco e não mostra preço de bolsa.</p>
    </section>
    <Devedores estado={devedores.estado} exposicao={exposicao} livro={livro}
      meses={devedores.meses} selecionada={devedores.selecionada} sparklines={null} grafico={false} /></>}
    <Concentracao estado={devedores.estado} exposicao={exposicao} titulo={t.concentracao} />
    <ComoOPlSeDivide estado={devedores.ltDevedores?.modo ?? devedores.estado} lt={lt} titulo={t.pl} papeis={z} />
    <OQueMudouSecao estado={devedores.estado} antes={devedores.comparar?.antes} depois={devedores.comparar?.depois} titulo={t.mudou} papeis={z} />
    <Divergencias estado={estadoLivro} livro={livro} competenciaExposicao={exposicao?.competencia}
      plMilhoes={Number.isFinite(ltResumo?.patrimonioLiquido) ? ltResumo.patrimonioLiquido / 1e6 : undefined} titulo={t.divergencias} papeis={z} />
    <DeOndeVem informe={atual} modoInforme={modo} exposicao={exposicao} carteira={carteira} lt={lt} titulo={t.fontes} papeis={z} />
    <ResumoHistorico estado={serieLonga.modo} serie={serieLonga.modo === 'api' ? serieLonga.dados : null}
      informe={atual} modoInforme={modo} faixa={!z} titulo={t.historico} />
    <Posicao cota={atual ? { valor: atual.valorPatrimonialCota, competencia: atual.competencia, fonteUrl: atual.fonteUrl } : null}
      devedores={exposicao ? ordenar(exposicao.devedores).slice(0, 5)
        .map(({ chave, nome, percentualPl }) => ({ chave, nome, percentualPl })) : []}
      relatorio={exposicao ? { competencia: exposicao.competencia, url: exposicao.relatorio?.url } : null}
      naoDetalhado={ltResumo?.indiretaNaoDetalhada
        ? { percentualDoPl: ltResumo.indiretaNaoDetalhada.percentualDoPl, competencia: ltResumo.competencia } : null} />
    {ousada && direcao !== 'z' && <ListaDeNotas notas={notas} titulo="Notas de fonte" />}
  </Moldura>;
}
