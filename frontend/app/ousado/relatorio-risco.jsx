// /risco na direção Z, "Relatório": o topo corrido, os três casos do piloto como ficha técnica (rótulo | valor, um
// caso abaixo do outro, sem cartão) e os casos das cartas numa tabela densa com a situação em texto e quadradinho.
// As outras seções são as de sempre, com título nominal e uma linha de fonte. Mesmos dados e ressalvas do painel padrão;
// os atributos data-caso-piloto e o link do dossiê ficam iguais (scripts/piloto-navegador.mjs).
import Aviso from '../componentes/Aviso';
import TabelaDados from '../componentes/TabelaDados';
import { competencia, linkPagina, milhoes, pontos } from '../devedores.mjs';
import { data, localizador } from '../dossie.mjs';
import { baseDosCasos, casos, fonteDaPosicao, relatorios, situacoes } from '../risco.mjs';
import { NIVEL_DO_CASO } from './situacao.mjs';
import { Corrido, Fonte, Q, Secao } from './relatorio';

/** Títulos das seções de /risco sob Z: nominais, no lugar das frases do painel padrão. */
export const TITULOS_RISCO_Z = Object.freeze({
  piloto: 'Três casos do piloto',
  casos: 'Casos nas cartas da gestora',
  exposicao: 'Exposição por devedor',
  fatores: 'Fatores externos e devedores',
  cenarios: 'Choques externos',
  agenda: 'Agenda de crédito, 90 dias',
  sinais: 'Próximos sinais',
});

const Doc = ({ fonte }) => <Q href={fonte.url} rotulo={localizador(fonte) + ': abrir o documento'}>{localizador(fonte)}</Q>;

export function CabecalhoRiscoZ() {
  return <>
    <Corrido dados={'posições de ' + competencia(baseDosCasos) + ' · atualização pontual em novembro'} />
    <header className="z-titulo">
      <h1>Painel de crédito <span>RURA11 · monitoramento de crédito</span></h1>
      <p className="z-lede">Onde está a exposição do fundo, isto é, quanto o fundo tem aplicado em cada devedor; o que
        aconteceu; e o que vale acompanhar.</p>
      <p className="z-como-ler">O RURA11 é um Fiagro (fundo do agronegócio). Os valores vêm do Relatório Gerencial, relatório
        mensal da gestora, em % do PL (patrimônio líquido). Os títulos são CRA (certificado de recebíveis do agronegócio),
        CRI (certificado de recebíveis imobiliários) e CPR (cédula de produto rural). Há também um CDCA (certificado de
        direitos creditórios do agronegócio).</p>
      <p className="z-mais"><a href="/">Ficha do RURA11</a> · <a href="/devedores">Devedores</a></p>
    </header>
  </>;
}

// Situação informada no Informe Mensal: só o atraso leva o ocre; adimplente é registro neutro.
const nivelDoInforme = i => (i.tipo === 'em_atraso' ? 'alerta' : 'registro');

function CasoPiloto({ c }) {
  return <article className="z-caso" data-caso-piloto={c.chave} data-estado={c.estado} aria-labelledby={'piloto-' + c.chave}>
    <h3 id={'piloto-' + c.chave}><a href={c.href}>{c.nome}</a></h3>
    {c.estado !== 'disponivel' ? <Aviso>{c.estado === 'ausente'
      ? 'Dossiê não encontrado no inventário publicado. A posição não foi estimada.'
      : 'Dossiê indisponível nesta consulta. Não dá para concluir a situação do crédito.'}</Aviso>
      : <dl className="z-pares">
        <div><dt>Exposição</dt><dd>{c.exposicao ? <>{milhoes(c.exposicao.valorMilhoesSoma)} · {pontos(c.exposicao.percentualPlSoma)} do PL
          <small>carta de {competencia(c.exposicao.competencia)}: {c.exposicao.fontes.map((f, i) =>
            <span key={f.url + ':' + i}>{i > 0 && ' · '}<Doc fonte={f} /></span>)}</small></>
          : 'Valor da posição não confirmado nos documentos importados'}</dd></div>
        <div><dt>Título na ficha</dt><dd>{c.codigos.length ? c.codigos.join(', ') : 'Código não informado na ficha'}</dd></div>
        <div className="z-par-largo"><dt>Situação no Informe Mensal</dt><dd>{c.informes.length ? c.informes.map(i =>
          <span key={i.codigo} className="z-informe"><span className={'zs zs-' + nivelDoInforme(i)}>{i.rotulo || i.tipo}</span>
            <small>Informe de {competencia(i.dataBase.slice(0, 7))}, {i.codigo} · <Doc fonte={i.fonte} /></small></span>)
          : 'Nenhum Informe Mensal com o código nos documentos lidos'}</dd></div>
        <div className="z-par-largo"><dt>Último evento nos documentos do dossiê</dt><dd>{c.evento ? <>
          {c.evento.rotulo || c.evento.tipo} · <time dateTime={c.evento.dataBase}>{data(c.evento.dataBase)}</time>
          <blockquote className="z-trecho" data-origem="api">{c.evento.trecho}</blockquote>
          {c.evento.observacao && <small data-origem="api">{c.evento.observacao}</small>}
          <small><Doc fonte={c.evento.fonte} />{c.evento.dataDocumento
            && <> · documento de <time dateTime={c.evento.dataDocumento}>{data(c.evento.dataDocumento)}</time></>}</small>
        </> : 'Nenhum outro evento nos documentos lidos até a data de revisão'}</dd></div>
        <div className="z-par-largo"><dt>O que checar</dt><dd>{c.verificar}</dd></div>
      </dl>}
    {c.atualizacaoGestora && <p className="z-nota-caso"><Q href={c.atualizacaoGestora.fonte}>Carta de novembro, p. 4</Q>{' '}
      {c.atualizacaoGestora.texto} {c.atualizacaoGestora.limite}</p>}
    <p className="z-mais"><a href={c.href + '#titulo-dossie'}>Abrir dossiê de {c.nome}</a></p>
  </article>;
}

export function PilotoZ({ casos: piloto, corte }) {
  return <Secao id="piloto-credito" titulo={TITULOS_RISCO_Z.piloto} canto={<>Piloto · consulta de <time dateTime={corte}>{data(corte)}</time></>}>
    <p className="z-texto">Exposição é o valor aplicado pelo fundo, não a dívida total. O mês da posição, a situação
      informada e a data do evento são referências diferentes. A situação vem do Informe Mensal, formulário que o fundo
      entrega todo mês. A securitizadora é a empresa que emite o título. A gestora pode confirmar o que o fundo recebeu.
      Provisão é o valor que o fundo separa na contabilidade porque pode não receber tudo. Os três casos não são um ranking de risco.</p>
    {piloto.map(c => <CasoPiloto key={c.chave} c={c} />)}
    <Fonte partes={[{ texto: 'Relatório Gerencial, Informe Mensal e documentos dos eventos no Fundos.NET, um link em cada valor' }]} />
  </Secao>;
}

const SituacaoDoCaso = ({ c }) => <span className={'zs zs-' + (NIVEL_DO_CASO[c.situacao] ?? 'acompanhar')}>{situacoes[c.situacao]}</span>;

function ExposicaoDoCaso({ c }) {
  const texto = c.posicoes.map(p => milhoes(p.valor) + ' (' + pontos(p.pl) + ' do PL)').join(' e ');
  return <>{c.posicoes.length ? <Q href={fonteDaPosicao} rotulo={texto + ': abrir a carta de ' + competencia(baseDosCasos) + ', página 11'}>{texto}</Q>
    : 'Não consolidada; veja a exposição por devedor'}
    {/* parágrafo, não <small>: a nota é frase própria, separada do valor */}
    {c.notaPosicao && <p className="z-nota-caso">{c.notaPosicao.texto} <Q href={c.notaPosicao.fonte}>Carta de 09/2026, p. 11</Q>.</p>}</>;
}

const FatosDoCaso = ({ c }) => <ol className="z-fatos-carta">{c.fatos.map(f => <li key={f.mes}>
  <Q href={f.fonte} rotulo={c.nome + ': carta de ' + competencia(f.mes) + ', página 4'}>{competencia(f.mes)}</Q>{' '}{f.texto}
</li>)}</ol>;

export function CasosZ() {
  const fonteOutubro = linkPagina({ documentoId: relatorios[baseDosCasos], pagina: 4 });
  const fonteSetembro = linkPagina({ documentoId: relatorios['2026-09'], pagina: 4 });
  return <Secao id="casos-credito" titulo={TITULOS_RISCO_Z.casos} canto={'exposição de ' + competencia(baseDosCasos)}>
    <p className="z-texto">Provisão é uma estimativa contábil do que o fundo pode não receber, não uma perda já realizada.
      A gestora informou, na carta de outubro, que os casos marcados com provisão somam 9,3% de valor bruto e que a
      provisão marcada é de 3,0%. A atualização da Dacalda é de novembro. A carta de setembro contava seis casos com provisão e nomeava quatro (Leal, Dacalda, Lot
      e Portal Agro); a Consentini aparece na mesma página, pela recuperação da garantia. A tabela traz os casos que a
      carta detalha, não a relação completa.</p>
    <div className="z-so-largo z-tabela-casos"><TabelaDados rotulo="Casos em acompanhamento nas cartas da gestora">
      <thead><tr><th scope="col">Caso</th><th scope="col">Situação</th><th scope="col">Exposição em {competencia(baseDosCasos)}</th>
        <th scope="col">Garantia indicada</th><th scope="col">O que as cartas informam</th><th scope="col">O que falta na fonte ou vale acompanhar</th></tr></thead>
      <tbody>{casos.map(c => <tr key={c.id}>
        <th scope="row">{c.nome}<small>{c.instrumento} · {c.uf}</small></th>
        <td><SituacaoDoCaso c={c} /></td><td><ExposicaoDoCaso c={c} /></td><td>{c.garantia}</td>
        <td><FatosDoCaso c={c} /></td><td>{c.acompanhar}</td>
      </tr>)}</tbody>
    </TabelaDados></div>
    {/* No celular, seis colunas de texto não cabem: o mesmo conteúdo em ficha rótulo | valor, um caso abaixo do outro. */}
    <div className="z-so-estreito">{casos.map(c => <div key={c.id} className="z-caso">
      <h3>{c.nome} <small>{c.instrumento} · {c.uf}</small></h3>
      <dl className="z-pares">
        <div><dt>Situação</dt><dd><SituacaoDoCaso c={c} /></dd></div>
        <div><dt>Exposição em {competencia(baseDosCasos)}</dt><dd><ExposicaoDoCaso c={c} /></dd></div>
        <div className="z-par-largo"><dt>Garantia indicada</dt><dd>{c.garantia}</dd></div>
        <div className="z-par-largo"><dt>O que as cartas informam</dt><dd><FatosDoCaso c={c} /></dd></div>
        <div className="z-par-largo"><dt>{c.situacao === 'encerrado' ? 'Limite da fonte' : 'Próximo ponto de controle'}</dt><dd>{c.acompanhar}</dd></div>
      </dl>
    </div>)}</div>
    <p className="z-legenda">O andamento vem das cartas da gestora. Não é consulta judicial em tempo real. A localização é a
      região indicada para a exposição, não o foro da ação nem o endereço da garantia.</p>
    <Fonte partes={[{ texto: 'Relatório Gerencial 09/2026, carta, p. 4', href: fonteSetembro },
      { texto: 'Relatório Gerencial 10/2026, carta, p. 4', href: fonteOutubro }, { texto: 'posições na p. 11', href: fonteDaPosicao }]} />
  </Secao>;
}
