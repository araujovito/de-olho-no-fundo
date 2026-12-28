// Página de um devedor na direção Z, "Relatório": nome e ficha técnica (UF, % do PL, competência, situação) no topo,
// depois seções numeradas com o mês a mês, os eventos de crédito, a matriz de fatores e as divergências. Os eventos
// viram lista sem caixa, o trecho do documento uma citação discreta com a fonte logo abaixo. O ocre fica só na
// situação de crédito da ficha (cartas e nota 21 da DF); tipo de evento e estado de fator vão em texto neutro.
// Mesmos dados e mesmas ressalvas da página padrão; o gráfico e as linhas da tabela vêm prontos dela.
import Aviso from '../componentes/Aviso';
import TabelaDados from '../componentes/TabelaDados';
import { Fonte as Doc, Fontes, Valores } from '../devedor/[chave]/Dossie';
import { competencia, linkPagina, milhoes, pontos } from '../devedores.mjs';
import { data, motivoDaCelula, regrasCitadas } from '../dossie.mjs';
import { Corrido, Fonte, Q, Secao, SeloZ } from './relatorio';
import { selosPorDevedor } from './situacao.mjs';

const unicos = l => [...new Set(l.filter(Boolean))];
// Estado do fator com o quadradinho neutro: exposto cheio de borda, não exposto um traço, sem dado tracejado.
const ESTADO = { exposto: 'zs zs-registro', nao_exposto: 'zs zs-vazio', nao_da_para_saber: 'zs zs-registro zs-provavel' };

/** Ficha técnica: o que a carta mais recente imprime na linha do devedor, e a situação que as cartas e a DF dão. */
function Ficha({ chave, d, ultimo }) {
  // sem dossiê e sem linha do tempo nada foi consultado: a ficha não pode dizer "não informado" como se a carta calasse
  if (!d && !ultimo) return <Aviso>Os dados deste devedor não puderam ser consultados agora. Nenhum valor foi estimado.</Aviso>;
  const exp = d?.exposicao;
  // sem dossiê, as linhas do último relatório da linha do tempo trazem os mesmos campos da carta
  const linhas = d?.linhas ?? ultimo?.linhas ?? [];
  const pl = exp ? exp.percentualPlSoma : ultimo?.percentualPl;
  const valor = exp ? exp.valorMilhoesSoma : ultimo?.valorMilhoes;
  const mesDaPosicao = exp ? exp.competencia : ultimo?.de;
  const comp = competencia(mesDaPosicao);
  const href = exp?.fontes?.[0]?.url ?? linkPagina(ultimo?.linhas?.[0]?.origem) ?? ultimo?.relatorio?.url;
  const selos = selosPorDevedor(mesDaPosicao).get(chave) ?? [];
  const evento = d?.eventos?.[0];
  const instrumentos = unicos(linhas.map(l => [l.instrumento, l.taxa].filter(Boolean).join(' ')));
  return <dl className="z-pares">
    <div><dt>% do PL</dt><dd>{Number.isFinite(pl) ? <Q href={href} rotulo={`${pontos(pl)} do PL em ${comp}: abrir o Relatório Gerencial`}>{pontos(pl)}</Q> : 'Não informado'}
      <small>{Number.isFinite(valor) ? milhoes(valor) : 'valor não informado'}{exp?.linhas > 1 ? `, soma de ${exp.linhas} linhas` : ''}</small></dd></div>
    <div><dt>Competência</dt><dd>{comp}<small>Relatório Gerencial, carta da gestora</small></dd></div>
    {linhas.length > 0 && <div><dt>UF</dt><dd>{unicos(linhas.map(l => l.regiao)).join(' / ') || 'Não informada'}<small>como impressa na carta</small></dd></div>}
    <div><dt>Situação de crédito</dt><dd className="z-sit">{selos.length ? selos.map(s => <SeloZ key={s.texto + s.quando} s={s} />)
      : <span className="zs zs-vazio">Nenhum selo nas fontes consultadas até esta competência</span>}</dd></div>
    {linhas.length > 0 && <div><dt>Setor</dt><dd>{unicos(linhas.map(l => l.setor)).join(' · ') || 'Não informado'}</dd></div>}
    {linhas.length > 0 && <div><dt>Garantia</dt><dd>{unicos(linhas.map(l => l.garantia)).join(' · ') || 'Não informada'}</dd></div>}
    {instrumentos.length > 0 && <div><dt>Título e taxa</dt><dd>{instrumentos.join(' · ')}</dd></div>}
    {evento && <div><dt>Último evento no dossiê</dt><dd>{evento.rotulo ?? evento.tipo}<small>data-base {data(evento.dataBase)}</small></dd></div>}
    {d && <div className="z-par-largo"><dt>Códigos dos títulos</dt><dd>{d.codigos?.length ? d.codigos.join(', ') : 'Nenhum código nos documentos lidos'}</dd></div>}
    {d && <div className="z-par-largo"><dt>Tipo</dt><dd>{d.tipo ? d.tipo + (d.tipoBase ? ' (' + d.tipoBase + ')' : '') : 'Não informado'}</dd></div>}
    {d && <div className="z-par-largo"><dt>Emissões localizadas</dt><dd>{d.emissoes?.length ? d.emissoes.map(e => e.descricao).join('; ') : 'Nenhuma'}</dd></div>}
    {d && <div className="z-par-largo"><dt>Busca no Fundos.NET</dt><dd>{d.fundosNet ? d.fundosNet.situacao + (d.fundosNet.nota ? ': ' + d.fundosNet.nota : '') : 'Não informada'}</dd></div>}
  </dl>;
}

/** Trecho do documento como citação discreta, com a fonte na linha de baixo. */
function Citacao({ trecho, children }) {
  return <><blockquote className="z-citacao" lang="pt-BR">{trecho}</blockquote><p className="z-cita-fonte">{children}</p></>;
}

function Evento({ e }) {
  const informe = e.informe;
  return <li>
    <p className="z-evento"><span className="z-evento-data">{data(e.dataBase)}</span> <span className="z-evento-tipo">{e.rotulo ?? e.tipo}</span>
      {e.codigo && <span className="z-n"> · título {e.codigo}</span>}</p>
    <Citacao trecho={e.trecho}>Fonte: <Doc f={e.fonte} rotulo={e.documento} />
      {e.dataDocumento && <>, entregue em {data(e.dataDocumento)}</>}
      {e.dataFato && e.dataFato !== e.dataDocumento && <>; data do fato no trecho: {data(e.dataFato)}</>}.
      {informe && <> Competência {data(informe.competencia)}; situação informada: {informe.situacao}
        {Number.isFinite(informe.direitosCreditoriosVencidosNaoPagos) && informe.direitosCreditoriosVencidosNaoPagos > 0
          && <>; direitos creditórios vencidos e não pagos (campo da emissão no XML): {informe.direitosCreditoriosVencidosNaoPagos.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' })}</>}.</>}
      {informe?.nota && <> <span data-origem="api">{informe.nota}</span></>}
      {e.observacao && <> <span data-origem="api">{e.observacao}</span></>}</Citacao>
  </li>;
}

export function DevedorZ({ chave, nome, outrosNomes, d, avisoDossie, tempo, ultimo }) {
  const exp = d?.exposicao;
  const regras = d ? regrasCitadas(d) : [];
  const notas = d ? unicos(d.fatores.map(c => c.nota)) : [];
  const rel = exp?.fontes?.[0] ? { texto: `Relatório Gerencial ${competencia(exp.competencia)} (Fundos.NET, ${exp.fontes[0].pagina
    ? 'documento ' + exp.fontes[0].documentoId + ', p. ' + exp.fontes[0].pagina : 'documento ' + exp.fontes[0].documentoId})`, href: exp.fontes[0].url }
    : ultimo?.relatorio ? { texto: `Relatório Gerencial ${competencia(ultimo.de)} (Fundos.NET, documento ${ultimo.relatorio.documentoId})`, href: ultimo.relatorio.url } : null;
  return <>
    <Corrido dados={exp || ultimo ? 'dados de ' + competencia(exp?.competencia ?? ultimo.de) : 'dados indisponíveis'} />
    <header className="z-titulo">
      <h1>{nome} <span>devedor do RURA11{outrosNomes?.length > 1 && <> · no relatório também como {outrosNomes.join(', ')}</>}</span></h1>
      <p className="z-lede">Quanto o RURA11 tem aplicado neste devedor, mês a mês, e o que os documentos oficiais dizem dele,
        cada fato com o trecho e o documento.</p>
      <p className="z-como-ler">Exposição é quanto o fundo tem aplicado no devedor, em reais e em % do PL (patrimônio
        líquido). Os números vêm do Relatório Gerencial (relatório mensal da gestora), da DF (demonstrações financeiras)
        e da CDA (carteira declarada a cada trimestre). Os títulos são em geral CRA (certificado de recebíveis do
        agronegócio). Muitos pagam CDI (taxa de juros de referência entre bancos) mais uma taxa fixa. A securitizadora é a
        empresa que emite o título; não é a devedora. O CNPJ é o número de registro na Receita Federal.</p>
      <p className="z-como-ler">O Informe Mensal é o formulário que a securitizadora entrega todo mês sobre cada emissão.
        Os documentos ficam no Fundos.NET, sistema em que os fundos publicam os documentos. Competência é o mês a que os
        números se referem; data-base é o dia a que se referem. A conciliação é a ligação de cada linha do relatório a
        uma posição da CDA. Provisão é o valor que o fundo separa porque pode não receber tudo.</p>
      <p className="z-mais"><a href="/#devedores">Voltar à exposição por devedor</a> · <a href="/devedores">Os devedores da carteira</a></p>
    </header>

    <Secao id="informacoes" titulo="Informações gerais" canto={exp ? 'carta de ' + competencia(exp.competencia) : null}>
      <Ficha chave={chave} d={d} ultimo={ultimo} />
      {exp?.nota && <p className="z-legenda" data-origem="api">{exp.nota}</p>}
      {d?.nomes?.length > 0 && <><h3 className="z-h3">Nome e securitizadora em cada fonte</h3>
        <div className="z-nomes"><TabelaDados rotulo="Nome em cada fonte" legenda="Nome do devedor em cada fonte" densa papeis>
          <thead role="rowgroup"><tr role="row"><th scope="col" role="columnheader" className="fixa">Nome</th><th scope="col" role="columnheader">Fonte</th>
            <th scope="col" role="columnheader">Documento</th></tr></thead>
          <tbody role="rowgroup">{d.nomes.map((n, i) => <tr key={i} role="row"><th scope="row" role="rowheader" className="fixa">{n.nome}</th>
            <td role="cell">{n.origem}</td><td role="cell"><Doc f={n.fonte} /></td></tr>)}</tbody>
        </TabelaDados></div></>}
      {d?.securitizadoras?.length > 0 && <div className="z-securitizadoras"><TabelaDados rotulo="Securitizadora em cada fonte" legenda="Securitizadora segundo cada fonte" densa papeis>
        <thead role="rowgroup"><tr role="row"><th scope="col" role="columnheader" className="fixa">Fonte</th><th scope="col" role="columnheader">Código</th>
          <th scope="col" role="columnheader">Securitizadora</th><th scope="col" role="columnheader">Documento</th></tr></thead>
        <tbody role="rowgroup">{d.securitizadoras.map((s, i) => <tr key={i} role="row"><th scope="row" role="rowheader" className="fixa">{s.origem}</th>
          <td role="cell">{s.codigo ?? '–'}</td><td role="cell">{s.nome ?? 'Não informada'}{s.cnpj ? ' (CNPJ ' + s.cnpj + ')' : ''}</td>
          <td role="cell"><Doc f={s.fonte} /></td></tr>)}</tbody>
      </TabelaDados></div>}
      <Fonte partes={[rel, { texto: 'situação: cartas dos Relatórios Gerenciais e DF de 30/06/2026, nota 21, um link em cada selo' }]} />
    </Secao>

    {tempo}

    {d ? <div data-dossie="disponivel" id="titulo-dossie">
      <Secao id="dossie-eventos" titulo="Eventos de crédito" canto="fatos relevantes, cartas e Informes Mensais">
        <p className="z-texto">Do mais recente para o mais antigo, pela data-base. "Adimplente" e "Em atraso" são o campo
          Situação do Informe Mensal naquela competência, não quitação nem perda.</p>
        {d.eventos.length ? <ol className="z-eventos">{d.eventos.map((e, i) => <Evento key={i} e={e} />)}</ol>
          : <Aviso>Nenhum evento de crédito nos documentos lidos.</Aviso>}
        {d.documentosSemEvento.length > 0 && <>
          <h3 className="z-h3">Documentos citados que não sustentam evento</h3>
          <ul className="z-eventos">{d.documentosSemEvento.map((c, i) => <li key={i}>
            <Citacao trecho={c.trecho}>Fonte: <Doc f={c.fonte} rotulo={c.documento} />. <span data-origem="api">{c.motivo}</span></Citacao></li>)}</ul></>}
      </Secao>

      <Secao id="dossie-matriz" titulo="Exposição a fatores externos" canto={exp ? 'atributos da carta de ' + competencia(exp.competencia) : null}>
        <p className="z-texto">Exposto quer dizer que um documento declara o atributo que a regra liga ao fator; não é impacto
          nem perda. Atributo ausente fica "não dá para saber".</p>
        <p className="z-legenda z-dossie-aviso" data-origem="api">{d.aviso}</p>
        <div className="z-matriz"><TabelaDados rotulo="Matriz de exposição do devedor" legenda="Estado de cada fator, com a regra e o documento" papeis>
          <thead role="rowgroup"><tr role="row"><th scope="col" role="columnheader">Fator</th><th scope="col" role="columnheader">Estado</th>
            <th scope="col" role="columnheader">Regra</th><th scope="col" role="columnheader">Por quê</th><th scope="col" role="columnheader">Valores mais recentes</th></tr></thead>
          <tbody role="rowgroup">{d.fatores.map(c => <tr key={c.fator} role="row">
            <th scope="row" role="rowheader">{c.nome ?? c.fator}</th>
            <td role="cell"><span className={ESTADO[c.estado]}>{c.estadoRotulo}</span></td>
            <td role="cell">{c.regra}</td>
            <td role="cell">{motivoDaCelula(c)}{c.fontes?.length > 0 && <> Documento: <Fontes fontes={c.fontes} />.</>}</td>
            <td role="cell" className={c.estado === 'exposto' ? undefined : 'z-sem-valor'}><Valores c={c} /></td>
          </tr>)}</tbody>
        </TabelaDados></div>
        {notas.map(n => <p key={n} className="z-legenda" data-origem="api">{n}</p>)}
        {regras.length > 0 && <details className="z-conferencia"><summary>Texto das regras citadas ({regras.map(r => r.codigo).join(', ')})</summary>
          <dl className="z-regras">{regras.map(r => <div key={r.codigo}><dt>{r.codigo}</dt>
            <dd><span data-origem="api">{r.texto}</span>{r.fonteUrl && <> Fonte: <a href={r.fonteUrl} target="_blank" rel="noreferrer">{r.fonte ?? r.fonteUrl}</a>.</>}</dd>
          </div>)}</dl></details>}
      </Secao>

      <Secao id="dossie-divergencias" titulo="Divergências entre fontes">
        {d.divergencias?.length ? <ul className="z-eventos">{d.divergencias.map((v, i) => <li key={i}>
          <p className="z-evento"><span className="z-evento-tipo">{v.tipo}</span>: <span data-origem="api">{v.texto}</span></p>
          {v.fontes?.length > 0 && <p className="z-cita-fonte">Documentos: <Fontes fontes={v.fontes} />.</p>}</li>)}</ul>
          : <p className="z-texto">Nenhuma divergência registrada entre as fontes lidas.</p>}
      </Secao>
    </div> : <Secao id="dossie" titulo="Dossiê"><Aviso>{avisoDossie}</Aviso></Secao>}
  </>;
}
