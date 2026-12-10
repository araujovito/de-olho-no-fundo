import Aviso from '../../componentes/Aviso';
import FichaChaveValor from '../../componentes/FichaChaveValor';
import Selo from '../../componentes/Selo';
import TabelaDados from '../../componentes/TabelaDados';
import { competencia, milhoes, pontos } from '../../devedores.mjs';
import { data, localizador, motivoDaCelula, periodo, regrasCitadas, seloDoEstado, valorFator } from '../../dossie.mjs';

// Dossiê do devedor: o que cada documento diz, com o link do documento ao lado. Estado e tipo de evento vão em texto;
// o Selo só reforça por textura. Nenhum número é calculado aqui.

export function Fonte({ f, rotulo }) {
  if (!f?.url) return <span>documento não informado</span>;
  return <a href={f.url} target="_blank" rel="noreferrer">{rotulo ? rotulo + ', ' : ''}{localizador(f)}</a>;
}

export function Fontes({ fontes }) {
  if (!fontes?.length) return null;
  return <>{fontes.map((f, i) => <span key={i}>{i ? '; ' : ''}<Fonte f={f} /></span>)}</>;
}

const reais = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });

function Evento({ e }) {
  const informe = e.informe;
  return <li>
    <p><strong>{data(e.dataBase)}</strong> · <Selo>{e.rotulo ?? e.tipo}</Selo>
      {e.codigo && <> · título {e.codigo}</>}</p>
    <blockquote lang="pt-BR">{e.trecho}</blockquote>
    <p className="legenda">Fonte: <Fonte f={e.fonte} rotulo={e.documento} />
      {e.dataDocumento && <>, entregue em {data(e.dataDocumento)}</>}
      {e.dataFato && e.dataFato !== e.dataDocumento && <>; data do fato no trecho: {data(e.dataFato)}</>}.
      {informe && <> Competência {data(informe.competencia)}; situação informada: {informe.situacao}
        {Number.isFinite(informe.direitosCreditoriosVencidosNaoPagos) && informe.direitosCreditoriosVencidosNaoPagos > 0
          && <>; direitos creditórios vencidos e não pagos (campo da emissão no XML): {reais.format(informe.direitosCreditoriosVencidosNaoPagos)}</>}.</>}
      {informe?.nota && <> <span data-origem="api">{informe.nota}</span></>}
      {e.observacao && <> <span data-origem="api">{e.observacao}</span></>}</p>
  </li>;
}

export function Valores({ c }) {
  if (c.estado !== 'exposto') return '–';
  if (!c.valores.length) return 'Sem valor importado para este recorte.';
  return <ul className="lista-metodo">{c.valores.map((v, i) => <li key={i}>
    {v.nome ?? v.serie}{v.recorte ? ' · ' + v.recorte : ''}: {valorFator(v)} ({periodo(v)})
    {v.observacoes != null && <>, {v.observacoes} coletas</>}
    {v.documento?.url && <> · <a href={v.documento.url} target="_blank" rel="noreferrer">fonte</a>
      {v.documento.licenca && <>, {v.documento.licenca}</>}</>}
  </li>)}</ul>;
}

export default function Dossie({ d }) {
  const exp = d.exposicao;
  const regras = regrasCitadas(d);
  const notas = [...new Set(d.fatores.map(c => c.nota).filter(Boolean))];
  return <section className="secao" data-dossie="disponivel" aria-labelledby="titulo-dossie">
    <div className="secao-cab"><h2 id="titulo-dossie">Dossiê</h2>
      <span className="data-base">Carta de {competencia(exp?.competencia)}, DF de 30/06/2026, CDA e Fundos.NET</span></div>
    <Aviso><span data-origem="api">{d.aviso}</span></Aviso>

    <h3 id="dossie-identidade">Identidade</h3>
    <FichaChaveValor itens={[
      ['Tipo', d.tipo ? d.tipo + (d.tipoBase ? ' (' + d.tipoBase + ')' : '') : 'Não informado'],
      ['Códigos dos títulos', d.codigos?.length ? d.codigos.join(', ') : 'Nenhum código nos documentos lidos'],
      ['Busca no Fundos.NET', d.fundosNet ? d.fundosNet.situacao + (d.fundosNet.nota ? ': ' + d.fundosNet.nota : '') : 'Não informada'],
      ['Emissões localizadas', d.emissoes?.length ? d.emissoes.map(e => e.descricao).join('; ') : 'Nenhuma'],
      exp && ['Na carteira', `${milhoes(exp.valorMilhoesSoma)} · ${pontos(exp.percentualPlSoma)} do PL em ${competencia(exp.competencia)}. ${exp.nota ?? ''}`],
    ]} />
    {d.nomes?.length > 0 && <TabelaDados rotulo="Nome em cada fonte" legenda="Nome do devedor em cada fonte" densa>
      <thead><tr><th scope="col" className="fixa">Nome</th><th scope="col">Fonte</th><th scope="col">Documento</th></tr></thead>
      <tbody>{d.nomes.map((n, i) => <tr key={i}><th scope="row" className="fixa">{n.nome}</th><td>{n.origem}</td>
        <td><Fonte f={n.fonte} /></td></tr>)}</tbody>
    </TabelaDados>}
    {d.securitizadoras?.length > 0 && <TabelaDados rotulo="Securitizadora em cada fonte" legenda="Securitizadora segundo cada fonte" densa>
      <thead><tr><th scope="col" className="fixa">Fonte</th><th scope="col">Código</th><th scope="col">Securitizadora</th>
        <th scope="col">Documento</th></tr></thead>
      <tbody>{d.securitizadoras.map((s, i) => <tr key={i}><th scope="row" className="fixa">{s.origem}</th><td>{s.codigo ?? '–'}</td>
        <td>{s.nome ?? 'Não informada'}{s.cnpj ? ' (CNPJ ' + s.cnpj + ')' : ''}</td><td><Fonte f={s.fonte} /></td></tr>)}</tbody>
    </TabelaDados>}

    <h3 id="dossie-eventos">Eventos de crédito</h3>
    <p className="muted">Do mais recente para o mais antigo, pela data-base. "Adimplente" e "Em atraso" são o campo
      Situação do Informe Mensal naquela competência, não quitação nem perda.</p>
    {d.eventos.length ? <ol className="lista-alertas">{d.eventos.map((e, i) => <Evento key={i} e={e} />)}</ol>
      : <Aviso>Nenhum evento de crédito nos documentos lidos.</Aviso>}
    {d.documentosSemEvento.length > 0 && <>
      <h4>Documentos citados que não sustentam evento</h4>
      <ul className="lista-alertas">{d.documentosSemEvento.map((c, i) => <li key={i}>
        <blockquote lang="pt-BR">{c.trecho}</blockquote>
        <p className="legenda">Fonte: <Fonte f={c.fonte} rotulo={c.documento} />. <span data-origem="api">{c.motivo}</span></p></li>)}</ul></>}

    <h3 id="dossie-matriz">Exposição a fatores externos</h3>
    <p className="muted">Exposto quer dizer que um documento declara o atributo que a regra liga ao fator; não é impacto
      nem perda. Atributo ausente fica "não dá para saber".</p>
    <TabelaDados rotulo="Matriz de exposição do devedor" legenda="Estado de cada fator, com a regra e o documento" densa>
      <thead><tr><th scope="col" className="fixa">Fator</th><th scope="col">Estado</th><th scope="col">Regra</th>
        <th scope="col">Por quê</th><th scope="col">Valores mais recentes</th></tr></thead>
      <tbody>{d.fatores.map(c => <tr key={c.fator}>
        <th scope="row" className="fixa">{c.nome ?? c.fator}</th>
        <td><Selo tipo={seloDoEstado(c.estado)}>{c.estadoRotulo}</Selo></td>
        <td>{c.regra}</td>
        <td className="quebra">{motivoDaCelula(c)}{c.fontes?.length > 0 && <> Documento: <Fontes fontes={c.fontes} />.</>}</td>
        <td className="quebra"><Valores c={c} /></td>
      </tr>)}</tbody>
    </TabelaDados>
    {notas.map(n => <p key={n} className="legenda" data-origem="api">{n}</p>)}
    {regras.length > 0 && <dl className="ficha ficha-1">{regras.map(r => <div key={r.codigo}>
      <dt>Regra {r.codigo}</dt>
      <dd><span data-origem="api">{r.texto}</span>{r.fonteUrl && <> Fonte: <a href={r.fonteUrl} target="_blank" rel="noreferrer">{r.fonte ?? r.fonteUrl}</a>.</>}</dd>
    </div>)}</dl>}

    <h3 id="dossie-divergencias">Divergências entre fontes</h3>
    {d.divergencias?.length ? <ul className="lista-alertas">{d.divergencias.map((v, i) => <li key={i}>
      <p><strong>{v.tipo}</strong>: <span data-origem="api">{v.texto}</span></p>
      {v.fontes?.length > 0 && <p className="legenda">Documentos: <Fontes fontes={v.fontes} />.</p>}</li>)}</ul>
      : <p>Nenhuma divergência registrada entre as fontes lidas.</p>}
  </section>;
}
