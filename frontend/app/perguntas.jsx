// Blocos da narrativa da home (briefing, "Páginas"): uma pergunta por bloco, a resposta em número antes do gráfico,
// o gráfico antes da tabela e a tabela antes da nota. Todos são componentes de servidor; sem dado, cada bloco mostra
// o estado neutro do design system (Aviso), nunca um número vazio parecendo zero.
import Aviso from './componentes/Aviso';
import FichaChaveValor from './componentes/FichaChaveValor';
import FaixaIndicadores from './componentes/Indicadores';
import LinhaDeFonte, { FontesDoBloco } from './componentes/LinhaDeFonte';
import TabelaDados, { ColunaNumero, atributosDeBloco } from './componentes/TabelaDados';
import { casasDaColuna, numeroFixo } from './componentes/formato.mjs';
import { DecomposicaoPl, OQueMudou, SerieLonga, decomposicaoDoLookThrough } from './graficos/index.mjs';
import { mesesDaSerie } from './graficos/SerieLonga.mjs';
import { prepararComparacaoExposicoes } from './graficos/OQueMudou.mjs';
import { competencia, linkDocumento, pontos } from './devedores.mjs';
import { contarMudancas, frasesDoSlope, nomesQueMudaram, plural, respostaConcentracao, respostaDoPl } from './narrativa.mjs';
import { brl, dia, mes, ptInt } from './dados.mjs';

// Na frase-resposta, uma casa (como no look-through e na concentração); a tabela do gráfico guarda as duas casas.
const pct1 = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 });

function SemDado({ estado, sem, ausente, erro }) {
  return <Aviso>{estado === 'sem-api' ? sem : estado === 'ausente' ? ausente : erro}</Aviso>;
}

/** "Quanto está com os maiores?": a concentração que a API soma (top 5 e top 10) e a tabela. */
export function Concentracao({ estado, exposicao, titulo = 'Quanto está com os maiores?' }) {
  const r = respostaConcentracao(exposicao);
  return <section id="concentracao" className="secao pergunta" aria-labelledby="titulo-concentracao">
    <div className="secao-cab"><h2 id="titulo-concentracao">{titulo}</h2>
      {exposicao && <span className="data-base">Relatório Gerencial <strong>{competencia(exposicao.competencia)}</strong></span>}</div>
    {!r ? <SemDado estado={estado} sem="A concentração vem da API do projeto, que não está configurada aqui."
      ausente="Não há Relatório Gerencial aceito para somar os maiores devedores. Nenhum valor foi estimado."
      erro="Não foi possível consultar a concentração agora." /> : <>
      <div className="lado-a-lado">
      <p className="resposta"><strong className="num-resposta">{pontos(r.grupos[0].percentualPl)} do PL</strong>{' '}
        está com os 5 maiores devedores em {competencia(exposicao.competencia)}
        {r.grupos[1] && <>; os 10 maiores somam {pontos(r.grupos[1].percentualPl)}</>}.</p>
      <div>
      <TabelaDados rotulo="Concentração nos maiores devedores">
        <thead><tr><th scope="col">Grupo</th><th scope="col" className="numero">Valor (R$ mi)</th>
          <th scope="col" className="numero">% do PL</th><th scope="col" className="numero">% do total</th></tr></thead>
        {(() => {
          const casas = { valor: casasDaColuna([...r.grupos.map(c => c.valorMilhoes), exposicao.totalRelatorioMilhoes], { minimo: 1 }),
            pl: casasDaColuna(r.grupos.map(c => c.percentualPl), { minimo: 1 }),
            total: casasDaColuna(r.grupos.map(c => c.percentualDoTotal), { minimo: 1 }) };
          return <>
            <tbody>{r.grupos.map(c => <tr key={c.maiores}>
              <th scope="row">{c.maiores} maiores</th><td className="numero">{numeroFixo(c.valorMilhoes, casas.valor)}</td>
              <td className="numero">{numeroFixo(c.percentualPl, casas.pl)}</td>
              <td className="numero">{numeroFixo(c.percentualDoTotal, casas.total)}</td></tr>)}</tbody>
            <tfoot><tr><th scope="row">Total ({plural(r.total, 'devedor', 'devedores')})</th>
              <td className="numero">{numeroFixo(exposicao.totalRelatorioMilhoes, casas.valor)}</td><td></td>
              <td className="numero">{numeroFixo(100, casas.total)}</td></tr></tfoot>
          </>;
        })()}
      </TabelaDados>
      <p className="legenda">% do PL soma os percentuais impressos; % do total é R$ ÷ total da tabela. Concentração é a soma
        dos maiores valores; não é nota de risco.</p>
      </div>
      </div>
      <LinhaDeFonte documento="Relatório Gerencial" url={exposicao.relatorio?.url} id={exposicao.relatorio?.documentoId}
        competencia={exposicao.competencia} coletadoEm={exposicao.relatorio?.coletadoEm} />
    </>}
  </section>;
}

/** "Como o PL se divide?": a decomposição da última CDA, com a indireta que para no emissor explicada. */
export function ComoOPlSeDivide({ estado, lt, titulo = 'Como o PL se divide?', papeis = false }) {
  const item = lt ? decomposicaoDoLookThrough(lt) : null;
  const r = item ? respostaDoPl(lt) : null;
  return <section id="pl" className="secao pergunta" aria-labelledby="titulo-pl">
    <div className="secao-cab"><h2 id="titulo-pl">{titulo}</h2>
      {item && <span className="data-base">CDA <strong>{competencia(item.competencia)}</strong>
        {item.versao ? ' · versão ' + item.versao + ' do cálculo' : ''}</span>}</div>
    {!item || !r ? <SemDado estado={estado} sem="A divisão do PL vem da API do projeto, que não está configurada aqui."
      ausente="Não há look-through por devedor publicado para a CDA mais recente. Nenhum valor foi estimado."
      erro="Não foi possível consultar a divisão do PL agora." /> : <>
      <p className="resposta"><strong className="num-resposta">{pct1.format(r.percentual)}% do PL</strong>{' '}
        chega a um devedor com nome em {competencia(item.competencia)}
        {r.indiretaParaNoEmissor ? ', tudo pela carteira direta' : ''}. O resto fica no emissor declarado (quem a CDA aponta como emissor), em caixa e títulos
        sem devedor, ou não pôde ser aberto.{r.indiretaParaNoEmissor && <> A parte indireta
        {r.percentualAteEmissor !== null ? ' (' + pct1.format(r.percentualAteEmissor) + '% do PL)' : ''} para no emissor porque
        os documentos analisados não identificam o devedor final das posições indiretas.</>}</p>
      <DecomposicaoPl competencias={[item]} painelB={false} papeis={papeis} titulo={`Como o PL se divide em ${competencia(item.competencia)}`}
        fonte={<FontesDoBloco linhas={[
          { documento: 'CDA do RURA11', url: linkDocumento(lt.documentoCdaRaiz), id: lt.documentoCdaRaiz,
            competencia: lt.competencia, coletadoEm: lt.coletadoEmCdaRaiz },
          { documento: 'Relatório Gerencial', url: linkDocumento(lt.documentoRelatorioRaiz), id: lt.documentoRelatorioRaiz,
            competencia: lt.competencia },
        ]} />} />
      <p className="mais"><a href={'/lookthrough?competencia=' + item.competencia}>Look-through de {competencia(item.competencia)}</a>:
        abre a carteira de cada fundo investido até o devedor. Traz as competências anteriores, os maiores emissores
        declarados, cada parcela não detalhada com o nó do XML e os casos de recuperação.</p>
    </>}
  </section>;
}

/** "O que mudou desde o trimestre anterior?": slope entre os dois últimos trimestres com CDA. */
export function OQueMudouSecao({ estado, antes, depois, titulo = 'O que mudou desde o trimestre anterior?', papeis = false }) {
  const comparacao = prepararComparacaoExposicoes(antes, depois);
  const { itensA, itensD, linhas, lacunas } = comparacao;
  const conta = contarMudancas(linhas);
  const naTela = new Set(linhas.map(l => l.chave));
  const renomes = nomesQueMudaram(itensA, itensD).filter(p => naTela.has(p.chaveAntes) || naTela.has(p.chaveDepois));
  const ca = antes && competencia(antes.competencia), cd = depois && competencia(depois.competencia);
  const fontes = ca && cd ? <FontesDoBloco linhas={[
    { documento: 'Relatório Gerencial', url: antes.relatorio?.url, id: antes.relatorio?.documentoId,
      competencia: antes.competencia, coletadoEm: antes.relatorio?.coletadoEm },
    { documento: 'Relatório Gerencial', url: depois.relatorio?.url, id: depois.relatorio?.documentoId,
      competencia: depois.competencia, coletadoEm: depois.relatorio?.coletadoEm },
  ]} /> : null;
  return <section id="mudou" className="secao pergunta" aria-labelledby="titulo-mudou">
    <div className="secao-cab"><h2 id="titulo-mudou">{titulo}</h2>
      {(linhas.length > 0 || comparacao.estado === 'incompleta') && <span className="data-base">Relatórios Gerenciais de <strong>{ca}</strong> e <strong>{cd}</strong>,
        os dois últimos trimestres com CDA</span>}</div>
    {comparacao.estado === 'incompleta' ? <>
      <Aviso><strong>Comparação indisponível: percentual do PL incompleto.</strong>{' '}
        {lacunas.map(l => `${competencia(l.competencia)}: ${plural(l.quantidade, 'devedor', 'devedores')}`).join('; ')} sem percentual válido.
        Não é possível identificar os maiores nem confirmar entradas e saídas por esta comparação. Nenhum valor foi estimado.
        Consulte a carteira de <a href={'/devedores?competencia=' + antes.competencia}>{ca}</a> e de{' '}
        <a href={'/devedores?competencia=' + depois.competencia}>{cd}</a>.</Aviso>
      {fontes}
    </> : linhas.length === 0 ? <SemDado estado={estado} sem="A comparação vem da API do projeto, que não está configurada aqui."
      ausente="Ainda não há dois trimestres com CDA para comparar. Nenhum valor foi estimado."
      erro="Não foi possível consultar os relatórios dos dois trimestres agora." /> : <>
      <p className="resposta"><strong className="num-resposta">{plural(conta.entrou, 'entrada', 'entradas')} e{' '}
        {plural(conta.saiu, 'saída', 'saídas')}</strong> entre os 10 maiores devedores, de {ca} para {cd}.{' '}
        {frasesDoSlope(conta)}</p>
      <OQueMudou titulo={`Maiores devedores em ${ca} e ${cd}, em % do PL`} papeis={papeis} antes={{ competencia: antes.competencia, itens: itensA }}
        depois={{ competencia: depois.competencia, itens: itensD }}
        fonte={fontes} />
      {renomes.length > 0 && <p className="legenda"><strong>Nomes parecidos entre os dois relatórios:</strong>{' '}
        {renomes.map((p, i) => <span key={p.chaveAntes + p.chaveDepois}>{i > 0 && '; '}&quot;{p.antes}&quot; em {ca} e
          &quot;{p.depois}&quot; em {cd}</span>)}. O gráfico mostra cada nome como o relatório o escreve, sem juntar os dois.
          Crédito em recuperação que virou cota de fundo veículo:{' '}
          <a href={'/lookthrough?competencia=' + depois.competencia + '#recuperacao'}>casos de recuperação</a>.</p>}
    </>}
  </section>;
}

/** "De onde vem cada número?": os documentos desta página, a licença, a metodologia e a ficha técnica. */
export function DeOndeVem({ informe, modoInforme, exposicao, carteira, lt, titulo = 'De onde vem cada número?', papeis = false }) {
  const b = atributosDeBloco(papeis);
  const docs = [
    informe && { nome: 'Informe Mensal FIAGRO', href: informe.fonteUrl, quem: 'CVM, dados abertos',
      comp: mes(informe.competencia), detalhe: 'patrimônio, cota patrimonial (patrimônio dividido pelo número de cotas) e cotistas' + (informe.dataEntrega ? '; entregue em ' + dia(informe.dataEntrega) : '') },
    exposicao && { nome: 'Relatório Gerencial', href: exposicao.relatorio?.url, quem: 'Fundos.NET, documento ' + exposicao.relatorio?.documentoId,
      comp: competencia(exposicao.competencia), detalhe: 'devedores, valor e % do PL impressos, página e linha' },
    carteira?.dados && { nome: 'CDA (Composição e Diversificação das Aplicações)', href: carteira.dados.fonteUrl,
      quem: 'Fundos.NET, documento ' + carteira.dados.documentoId, comp: mes(carteira.dados.competencia),
      detalhe: 'posições, emissor declarado e nó do XML; trimestral' },
    lt && { nome: 'CDAs dos fundos investidos', href: '/lookthrough?competencia=' + lt.competencia, quem: 'Fundos.NET',
      comp: competencia(lt.competencia), detalhe: 'look-through: a parte do RURA11 na carteira de cada fundo investido' },
  ].filter(Boolean);
  return <section id="fontes" className="secao pergunta" aria-labelledby="titulo-fontes">
    <div className="secao-cab"><h2 id="titulo-fontes">{titulo}</h2>
      <span className="data-base">Documentos oficiais, com a competência de cada um</span></div>
    <p className="resposta">Todo número desta página sai de um documento público e leva o link, a competência e a data de
      coleta. A carteira (CDA) é trimestral e chega até 45 dias depois do fim do mês: ela nunca é a carteira de hoje.</p>
    <p className="legenda">O Informe Mensal é o formulário que o fundo entrega todo mês à CVM. O Relatório Gerencial e as
      CDAs ficam no Fundos.NET, sistema em que os fundos publicam os documentos.</p>
    {docs.length === 0 ? <Aviso>Nenhum documento importado nesta base.</Aviso> : <TabelaDados rotulo="Documentos usados nesta página" blocos={papeis}>
      <thead {...b.grupo}><tr {...b.linha}><th scope="col" {...b.col}>Documento</th><th scope="col" {...b.col}>Onde</th>
        <th scope="col" {...b.col}>Competência</th><th scope="col" {...b.col}>O que dá</th></tr></thead>
      <tbody {...b.grupo}>{docs.map(d => <tr key={d.nome} {...b.linha}><th scope="row" {...b.cab}>{d.href ? <a href={d.href} target={d.href.startsWith('/') ? undefined : '_blank'}
        rel="noreferrer">{d.nome}</a> : d.nome}</th><td {...b.cel('Onde')}>{d.quem}</td><td {...b.cel('Competência')}>{d.comp}</td>
        <td {...b.cel('O que dá')}>{d.detalhe}</td></tr>)}</tbody>
    </TabelaDados>}
    <p className="legenda">O método tem leitura com autoverificação, conciliação em cinco etapas, look-through e versões.
      Conciliação é a ligação de cada linha do relatório a uma posição da CDA. Detalhes e números conferidos:{' '}
      <a href="/sobre#metodo">Sobre o projeto</a>, <a href="https://github.com/araujovito/de-olho-no-fundo/blob/main/docs/conciliacao.md">conciliação</a>,{' '}
      <a href="https://github.com/araujovito/de-olho-no-fundo/blob/main/docs/lookthrough.md">look-through</a>,{' '}
      <a href="https://github.com/araujovito/de-olho-no-fundo/blob/main/docs/fontes.md">fontes e limites</a>. As posições
      da CDA, com filtro, e a consulta de CRA (certificado de recebíveis do agronegócio) por código estão em <a href="/carteira">Carteira</a>.</p>
    <details className="historico" id="ficha-tecnica">
      <summary>Ficha técnica do fundo</summary>
      <FichaChaveValor itens={[
        ['Nome', 'Itaú Asset Rural Fiagro'], ['Código de negociação', 'RURA11'], ['CNPJ da classe (número de registro na Receita Federal)', '42.479.593/0001-60'],
        ['ISIN informado', informe?.isinInformado ?? 'BRRURAR01M16'], ['Classe', 'Fiagro (Informe Mensal FIAGRO da CVM)'],
        ['Gestora', 'Itaú Asset'], ['Administrador', 'Não consta nos dados importados'],
        ['Data-base do informe', informe ? mes(informe.competencia) + (informe.dataEntrega ? ', entregue em ' + dia(informe.dataEntrega) : '') : 'Não informada'],
        ['Base', modoInforme === 'amostra' ? 'Amostra oficial' : 'Base importada'],
      ]} />
    </details>
  </section>;
}

/** Histórico: série longa do PL e da cota patrimonial, com a tabela mensal do Informe Mensal. */
export function Historico({ estado, serie, series, papeis = false }) {
  const b = atributosDeBloco(papeis);
  const pontos = serie?.serie?.flatMap(m => m.pontos ?? []) ?? [];
  const ultimo = [...pontos].reverse().find(p => p?.fonteUrl);
  const coletas = pontos.map(p => p.coletadoEm).filter(Boolean).sort();
  return <section id="historico" className="secao" aria-labelledby="titulo-historico">
    <div className="secao-cab"><h2 id="titulo-historico">Como o patrimônio evoluiu?</h2>
      {serie && <span className="data-base">Informes mensais da CVM · <strong>{competencia(serie.inicio)}</strong> a <strong>{competencia(serie.fim)}</strong></span>}</div>
    {!serie ? <SemDado estado={estado} sem="A série longa vem da API do projeto, que não está configurada aqui."
      ausente="A série longa ainda não foi importada. Nenhum valor foi estimado."
      erro="Não foi possível consultar a série longa agora." />
      : <SerieLonga serie={serie} papeis={papeis} titulo={`PL e cota patrimonial, ${competencia(serie.inicio)} a ${competencia(serie.fim)}`}
        nota="Cota patrimonial é o patrimônio dividido pelo número de cotas, informada à CVM; não é o preço de bolsa. Até 05/2025 o RURA11 entregava o informe como FII (fundo de investimento imobiliário); desde 06/2025, como Fiagro."
        fonte={<LinhaDeFonte documento="Informe Mensal FII (até 05/2025) e FIAGRO (desde 06/2025)" url={ultimo?.fonteUrl}
          origem="CVM" competencia={serie.fim} coletadoEm={coletas.at(-1)} />} />}
    {series?.length > 0 && <details className="historico"><summary>Informe Mensal FIAGRO mês a mês ({plural(series.length, 'mês', 'meses')})</summary>
      <TabelaDados rotulo="Histórico patrimonial" legenda="Histórico patrimonial por competência do Informe Mensal"
        blocos={papeis}>
        <thead {...b.grupo}><tr {...b.linha}><th scope="col" {...b.col}>Competência</th><ColunaNumero titulo="Patrimônio líquido" unidade="R$" {...b.col} />
          <ColunaNumero titulo="Cota patrimonial" unidade="R$" {...b.col} /><th scope="col" className="numero" {...b.col}>Cotistas</th></tr></thead>
        <tbody {...b.grupo}>{series.map(row => <tr key={row.competencia} {...b.linha}><th scope="row" {...b.cab}><a href={row.fonteUrl} target="_blank" rel="noreferrer">{mes(row.competencia)}</a></th>
          <td className="numero" {...b.cel('Patrimônio líquido (R$)')}>{numeroFixo(row.patrimonioLiquido, 2)}</td>
          <td className="numero" {...b.cel('Cota patrimonial (R$)')}>{numeroFixo(row.valorPatrimonialCota, 2)}</td>
          <td className="numero" {...b.cel('Cotistas')}>{ptInt.format(row.numeroCotistas)}</td></tr>)}</tbody>
      </TabelaDados>
    </details>}
  </section>;
}


const mi = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 });

/**
 * Faixa do Informe Mensal mais recente (PL, cota patrimonial, cotistas, competência). Na home, fica no bloco do
 * patrimônio, depois da análise e do gráfico do topo; sem informe, o aviso neutro, nunca zeros.
 */
export function FaixaDoInforme({ informe, modo }) {
  if (!informe) return <Aviso>{modo === 'erro' ? 'Não foi possível consultar a API patrimonial agora. Tente recarregar.'
    : 'Ainda não há informes importados. Nenhum valor foi estimado.'}</Aviso>;
  const em = 'em ' + mes(informe.competencia);
  const doc = { href: informe.fonteUrl, hrefTexto: 'Informe oficial' };
  return <>
    <FaixaIndicadores itens={[
      { rotulo: 'Patrimônio líquido', valor: brl.format(informe.patrimonioLiquido), asOf: em },
      { rotulo: 'Cota patrimonial', valor: brl.format(informe.valorPatrimonialCota), nota: 'Não é preço de bolsa', asOf: em },
      { rotulo: 'Cotistas', valor: ptInt.format(informe.numeroCotistas), asOf: em },
      { rotulo: 'Competência', valor: mes(informe.competencia), ...doc,
        asOf: informe.dataEntrega && 'entregue em ' + dia(informe.dataEntrega) },
    ]} />
    <LinhaDeFonte documento={modo === 'amostra' ? 'Informe Mensal FIAGRO (amostra)' : 'Informe Mensal FIAGRO'} url={informe.fonteUrl}
      origem="CVM" competencia={informe.competencia} coletadoEm={informe.coletadoEm} />
  </>;
}

/** Resumo da série longa na home: o primeiro e o último mês com PL, quantos meses e o link para /historico. */
export function ResumoHistorico({ estado, serie, informe, modoInforme, faixa = false, titulo = 'Como o patrimônio evoluiu?' }) {
  const meses = serie ? mesesDaSerie(serie) : [];
  const comPl = meses.map(m => ({ competencia: m.competencia, pl: m.regimes.FIAGRO?.pl ?? m.regimes.FII?.pl ?? null }))
    .filter(m => m.pl !== null);
  const [primeiro, ultimo] = [comPl[0], comPl.at(-1)];
  const semInforme = meses.length - comPl.length;
  return <section id="historico" className="secao" aria-labelledby="titulo-historico">
    <div className="secao-cab"><h2 id="titulo-historico">{titulo}</h2>
      {primeiro && <span className="data-base">Informes mensais da CVM · <strong>{competencia(primeiro.competencia.slice(0, 7))}</strong> a <strong>{competencia(ultimo.competencia.slice(0, 7))}</strong></span>}</div>
    {!primeiro ? <SemDado estado={estado} sem="A série longa vem da API do projeto, que não está configurada aqui."
      ausente="A série longa ainda não foi importada. Nenhum valor foi estimado."
      erro="Não foi possível consultar a série longa agora." />
      : <p className="resposta-curta">PL de R$ {mi.format(primeiro.pl / 1e6)} mi em {competencia(primeiro.competencia.slice(0, 7))} e
        R$ {mi.format(ultimo.pl / 1e6)} mi em {competencia(ultimo.competencia.slice(0, 7))}, em {plural(meses.length, 'mês', 'meses')}
        {semInforme ? <>, {plural(semInforme, 'mês', 'meses')} sem informe</> : ' sem lacuna'}.{' '}
        <a href="/historico">PL e cota patrimonial mês a mês</a>, com a troca do informe de FII (fundo de investimento
        imobiliário) para o de Fiagro em 06/2025.</p>}
    {faixa && <div className="faixa-informe"><FaixaDoInforme informe={informe} modo={modoInforme} /></div>}
  </section>;
}
