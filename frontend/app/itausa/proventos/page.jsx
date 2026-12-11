// Proventos da Itaúsa (fase I9): caixa e competência em blocos separados, nunca somados. Caixa: o que entrou das
// investidas e saiu para os acionistas no período, pela DFC individual da CVM e pelo relatório do RI (API, conciliação
// da fase I3). Competência: o que foi declarado no período, pago ou a pagar, pelo quadro do Relatório da Administração
// (transcrição com página em holding-competencia.mjs, porque a API ainda não serve esse lado).
import Moldura from '../../moldura';
import TabelaDados, { atributosDeBloco } from '../../componentes/TabelaDados';
import { consultar } from '../../api.mjs';
import { direcaoDaPagina } from '../../ousado/direcao.mjs';
import { API, ROTAS_HOLDING, ancoraDe, conciliacoesValidas, data, etapa, proventosEmCaixa, textoDoEstado,
  valorEmTexto } from '../holding-dados.mjs';
import { COMPETENCIA, ORIGEM_COMPETENCIA, conferirCompetencia } from '../holding-competencia.mjs';
import { AberturaHolding, AvisoDaApi, Num, NumComOrigem, Origem, SeloEstado } from '../holding-blocos';
import '../holding.css';

export const dynamic = 'force-dynamic';
export const metadata = {
  title: 'Proventos da Itaúsa: caixa e competência',
  description: 'Proventos recebidos das investidas e pagos aos acionistas da Itaúsa, pelo caixa e pela competência, em blocos separados e com a origem de cada número.',
  alternates: { canonical: ROTAS_HOLDING.proventos },
  robots: { index: false, follow: false },
};

const SECOES = [['#caixa', 'Caixa'], ['#competencia', 'Competência'], ['#lado-a-lado', 'Lado a lado']];

function LadoCaixa({ titulo, c }) {
  if (!c) return <div className="z-itausa-lado"><h3>{titulo}</h3><p>Sem comparação publicada para este lado.</p></div>;
  const cvm = etapa(c, 1), ri = etapa(c, 2);
  return <div className="z-itausa-lado">
    <h3>{titulo}</h3>
    <dl className="z-itausa-pares">
      <div><dt><span data-origem="api">{cvm?.descricao ?? 'CVM'}</span></dt><dd><NumComOrigem n={cvm?.valor} /></dd></div>
      <div><dt><span data-origem="api">{ri?.descricao ?? 'Relatório do RI'}</span></dt><dd><NumComOrigem n={ri?.valor} /></dd></div>
      <div><dt>Diferença (cálculo)</dt><dd><Num n={c.diferenca} />
        <small><SeloEstado estado={c.estado}>{textoDoEstado(c.estado)}</SeloEstado> Tolerância: {valorEmTexto(c.tolerancia).texto}.</small></dd></div>
    </dl>
    <p className="z-itausa-nota z-itausa-mais"><a href={ROTAS_HOLDING.conciliacoes + '#' + ancoraDe(c)}>Ver as etapas desta comparação</a></p>
  </div>;
}

function Competencia({ z }) {
  const b = atributosDeBloco(z);
  const [atual, anterior] = [COMPETENCIA.periodo, COMPETENCIA.periodoAnterior];
  const r = COMPETENCIA.recebidos;
  const linha = (l, nivel) => <tr key={l.rotulo} {...b.linha}>
    <th scope="row" className={nivel > 1 ? 'z-itausa-recuo' : undefined} {...b.cab}>{l.rotulo}</th>
    <td className="numero" {...b.cel(atual)}><Num n={l.valores[0]} /></td>
    <td className="numero" {...b.cel(anterior)}><Num n={l.valores[1]} /></td>
  </tr>;
  return <TabelaDados rotulo="Proventos por competência, gerencial, RI" blocos={z}>
    <caption className="so-leitor">{COMPETENCIA.quadro}, R$ milhões líquidos, gerencial, RI</caption>
    <thead {...b.grupo}><tr {...b.linha}><th scope="col" {...b.col}>Linha do quadro</th>
      <th scope="col" className="numero" {...b.col}>{atual}</th><th scope="col" className="numero" {...b.col}>{anterior}</th></tr></thead>
    <tbody {...b.grupo}>
      {linha({ rotulo: r.rotulo, valores: r.total }, 1)}
      {r.linhas.flatMap(l => [linha(l, 2), ...(l.parcelas ?? []).map(p => linha({ ...p, rotulo: '— ' + p.rotulo }, 3))])}
      {linha({ rotulo: COMPETENCIA.pagos.rotulo, valores: COMPETENCIA.pagos.total }, 1)}
    </tbody>
  </TabelaDados>;
}

function LadoALado({ caixa, z }) {
  const b = atributosDeBloco(z);
  const linhas = [
    ['Das investidas para a Itaúsa', caixa.recebidos, COMPETENCIA.recebidos.total[0]],
    ['Da Itaúsa para os acionistas', caixa.pagos, COMPETENCIA.pagos.total[0]],
  ];
  // resumo: os mesmos números dos blocos de caixa e de competência acima, cada um lá com a fonte completa
  return <div data-sem-fonte="resumo dos números acima, cada um com a fonte no próprio bloco"><TabelaDados rotulo="Caixa e competência lado a lado, sem soma" blocos={z}>
    <caption className="so-leitor">Caixa e competência em {COMPETENCIA.periodo}, R$ milhões; as colunas não se somam</caption>
    <thead {...b.grupo}><tr {...b.linha}><th scope="col" {...b.col}>Sentido</th>
      <th scope="col" className="numero" {...b.col}>Caixa, CVM</th><th scope="col" className="numero" {...b.col}>Caixa, RI</th>
      <th scope="col" className="numero" {...b.col}>Competência, RI</th></tr></thead>
    <tbody {...b.grupo}>{linhas.map(([rotulo, c, comp]) => <tr key={rotulo} {...b.linha}>
      <th scope="row" {...b.cab}>{rotulo}</th>
      <td className="numero" {...b.cel('Caixa, CVM')}><Num n={etapa(c, 1)?.valor} /></td>
      <td className="numero" {...b.cel('Caixa, RI')}><Num n={etapa(c, 2)?.valor} /></td>
      <td className="numero" {...b.cel('Competência, RI')}><Num n={comp} /></td>
    </tr>)}</tbody>
  </TabelaDados></div>;
}

export default async function PaginaProventos({ searchParams }) {
  const parametros = await searchParams;
  const [resposta, direcao] = await Promise.all([consultar(API.conciliacoes()), direcaoDaPagina(parametros)]);
  const z = direcao === 'z';
  const d = resposta.modo === 'api' && conciliacoesValidas(resposta.dados) ? resposta.dados : null;
  const caixa = d ? proventosEmCaixa(d) : null;
  const conferida = conferirCompetencia().every(x => x.total && x.naoFinanceiro);
  return <Moldura atualizacao={null} pagina="itausa" secoes={d ? SECOES : SECOES.slice(0, 2)} direcao={z ? 'z' : null}>
    <div className={'z-itausa' + (z ? ' z-itausa-z' : '')}>
      <AberturaHolding atual={ROTAS_HOLDING.proventos} chapeu="Itaúsa · proventos pelo caixa e pelos meses a que se referem" titulo="Proventos: caixa e competência"
        resumo="Dividendos e juros sobre capital próprio que a Itaúsa recebe das investidas e paga aos acionistas, contados de duas formas que não se somam."
        datas={`Nove meses até ${data(COMPETENCIA.dataBase)} (${COMPETENCIA.periodo})`} />
      <p className="z-itausa-legenda">Caixa conta o provento quando o dinheiro entra ou sai. Competência conta o provento
        pelos meses a que ele se refere, pago ou ainda a pagar. Os números da CVM (Comissão de Valores Mobiliários) vêm da
        DFC (demonstração dos fluxos de caixa) do ITR (Informações Trimestrais). Os do RI (relações com investidores) levam o rótulo &quot;gerencial, RI&quot;.</p>
      <section id="caixa" className="z-itausa-secao" aria-labelledby="titulo-caixa">
        <h2 id="titulo-caixa">Caixa em {COMPETENCIA.periodo}</h2>
        {!d ? <AvisoDaApi modo={resposta.modo === 'api' ? 'erro' : resposta.modo} oque="O lado de caixa" /> : <>
          <p>Cada lado compara a DFC individual da Itaúsa, entregue à CVM, com o fluxo de caixa do relatório do RI.</p>
          <div className="z-itausa-lados">
            <LadoCaixa titulo="Recebidos das investidas" c={caixa.recebidos} />
            <LadoCaixa titulo="Pagos aos acionistas" c={caixa.pagos} />
          </div>
        </>}
      </section>
      <section id="competencia" className="z-itausa-secao" aria-labelledby="titulo-competencia">
        <h2 id="titulo-competencia">Competência em {COMPETENCIA.periodo}</h2>
        <p>O quadro &quot;{COMPETENCIA.quadro}&quot; do Relatório da Administração, transcrito como impresso. Traço no
          documento continua traço aqui: não é zero.</p>
        <Competencia z={z} />
        <Origem origem={ORIGEM_COMPETENCIA} />
        <p className="z-itausa-nota">{conferida ? 'Conferido: as parcelas somam os totais impressos, nas duas colunas.'
          : 'As parcelas não somam os totais impressos: a transcrição precisa ser revista.'}{' '}
          Notas do quadro: {COMPETENCIA.notas.join(' ')}</p>
      </section>
      {d && <section id="lado-a-lado" className="z-itausa-secao" aria-labelledby="titulo-lado">
        <h2 id="titulo-lado">Lado a lado, sem soma</h2>
        <p>As colunas medem coisas diferentes e não se somam. Caixa de um período pode pagar provento declarado em outro.</p>
        <LadoALado caixa={caixa} z={z} />
        <p className="z-itausa-nota">No caixa, a saída vem com sinal negativo, como na DFC; na competência, o quadro imprime
          o valor sem sinal. Caixa do RI: página {etapa(caixa.recebidos, 2)?.valor?.origem?.pagina ?? 'não informada'}.
          Competência: página {ORIGEM_COMPETENCIA.pagina}. As duas estão no documento {ORIGEM_COMPETENCIA.documento}, versão {ORIGEM_COMPETENCIA.versao}.</p>
      </section>}
    </div>
  </Moldura>;
}
