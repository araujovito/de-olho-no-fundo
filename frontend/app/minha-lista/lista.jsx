'use client';

// Lista pessoal no navegador: lê o localStorage, mostra o painel de cada item marcado (vindo pronto do servidor, para
// todos os itens cobertos) e permite tirar um item, apagar tudo, exportar e importar um arquivo local. Não há
// formulário enviado, campo com name, fetch nem mudança de URL: nada da lista sai do navegador.
import { useEffect, useState } from 'react';
import Aviso from '../componentes/Aviso';
import TabelaDados from '../componentes/TabelaDados';
import { competencia } from '../componentes/formato.mjs';
import { apagarLista, carregarLista, chaveDoItem, guardarLista, importarLista, serializarLista } from '../minha-lista.mjs';

const reais = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });
const duas = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const VALOR = {
  reais: v => reais.format(v),
  milhoes: v => 'R$ ' + duas.format(v) + ' mi',
  percentual: v => duas.format(v) + '%',
  texto: v => v,
};

function armazenamento() {
  try { return window.localStorage; } catch { return null; }
}

function Painel({ item, painel, amostra, semCompanhias }) {
  if (!painel) return <Aviso>{item.tipo !== 'companhia' ? 'Este fundo não tem painel no site hoje. O item fica guardado na lista.'
    : semCompanhias ? 'Não foi possível consultar as companhias agora. O item fica guardado, e o painel volta quando a consulta responder.'
      : 'Esta companhia não está no universo que o site cobre hoje. O item fica guardado na lista.'}</Aviso>;
  // companhia: todos os dados vêm da mesma entrega da DFP, citada uma vez embaixo da tabela
  const { fonte } = painel;
  return <>
    {painel.dados.length === 0 ? <Aviso>{item.tipo === 'companhia' ? 'Não há DFP importada para esta companhia. Nenhum valor foi estimado.'
      : 'Ainda não há dado importado para este fundo. Nenhum valor foi estimado.'}</Aviso>
      : <TabelaDados rotulo={'Painel resumido de ' + painel.rotulo} densa>
        <thead><tr><th scope="col" className="fixa">Dado</th><th scope="col" className="numero">Valor</th>
          {!fonte && <><th scope="col">Data do dado</th><th scope="col">Documento</th></>}</tr></thead>
        <tbody>{painel.dados.map(d => <tr key={d.rotulo}>
          <th scope="row" className="fixa quebra">{d.rotulo}{d.nota && <small>{d.nota}</small>}</th>
          <td className="numero">{VALOR[d.tipo](d.valor)}</td>
          {!fonte && <><td>Competência {competencia(d.competencia)}</td>
          <td>{d.url ? <a href={d.url} target="_blank" rel="noreferrer">{d.documento}</a> : d.documento}
            {amostra && d.documento.startsWith('Informe') ? ' (amostra)' : ''}</td></>}</tr>)}</tbody>
      </TabelaDados>}
    {fonte && painel.dados.length > 0 && <p className="legenda">{fonte.data}.{' '}
      {fonte.url ? <a href={fonte.url} target="_blank" rel="noreferrer">{fonte.documento}</a> : fonte.documento}.
      Valores em R$ milhões; a dívida líquida é um cálculo (empréstimos e financiamentos menos caixa), não uma linha da DFP.</p>}
    <p><a href={painel.pagina}>{painel.textoLink ?? (painel.pagina === '/' ? 'Abrir a ficha do ' + painel.rotulo : 'Ver ' + painel.rotulo + ' no comparador')}</a></p>
  </>;
}

export default function MinhaLista({ paineis, amostra = false, semCompanhias = false }) {
  const [itens, setItens] = useState(null);
  const [aviso, setAviso] = useState('');
  const [confirmando, setConfirmando] = useState(false);
  useEffect(() => {
    const ler = () => setItens(carregarLista(armazenamento()));
    ler();
    window.addEventListener('storage', ler);
    return () => window.removeEventListener('storage', ler);
  }, []);

  function gravar(novos, mensagem) {
    const ok = guardarLista(armazenamento(), novos);
    setItens(ok ? carregarLista(armazenamento()) : novos);
    setAviso(ok ? mensagem : 'O navegador não deixou guardar; a mudança vale só enquanto a página estiver aberta.');
  }
  function tirar(item) {
    gravar(itens.filter(i => chaveDoItem(i) !== chaveDoItem(item)), item.rotulo + ' saiu da sua lista.');
  }
  function apagarTudo() {
    apagarLista(armazenamento());
    setItens([]); setConfirmando(false); setAviso('A lista foi apagada deste navegador.');
  }
  function exportar() {
    // arquivo gerado e baixado no próprio navegador (blob:), sem passar pelo servidor
    const url = URL.createObjectURL(new Blob([serializarLista(itens)], { type: 'application/json' }));
    const a = document.createElement('a');
    a.href = url; a.download = 'minha-lista.json';
    document.body.appendChild(a); a.click(); a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 0);
    setAviso('Arquivo minha-lista.json gerado neste navegador.');
  }
  function importar(e) {
    const f = e.target.files?.[0];
    e.target.value = '';
    if (!f) return;
    if (f.size > 64 * 1024) { setAviso('O arquivo é grande demais para ser uma lista deste site.'); return; }
    f.text().then(texto => {
      const r = importarLista(texto, itens ?? []);
      gravar(r.itens, `${r.aceitos} item(ns) importado(s)` + (r.descartados ? `, ${r.descartados} descartado(s) por não serem válidos.` : '.'));
    }, () => setAviso('Não foi possível ler o arquivo.'));
  }

  return <section className="secao" aria-labelledby="titulo-lista" data-lista={itens === null ? 'lendo' : 'pronta'}>
    <div className="secao-cab"><h2 id="titulo-lista">Itens marcados</h2>
      {itens && <span className="data-base">{itens.length} {itens.length === 1 ? 'item' : 'itens'} neste navegador</span>}</div>
    <p className="result" aria-live="polite">{aviso}</p>
    {itens === null ? <p className="muted">Lendo a lista guardada neste navegador. Ela depende de JavaScript, porque só
      existe no navegador.</p>
      : itens.length === 0 ? <Aviso titulo="Sua lista está vazia." bloco>
        <p>Use o botão &quot;na minha lista&quot; na <a href="/">ficha do RURA11</a>, no <a href="/comparador">comparador</a>,
          que tem também KNCA11 e XPAG11, ou na página de cada <a href="/companhias">companhia aberta</a>. Os itens marcados
          aparecem aqui, com o painel resumido de cada um.</p></Aviso>
      : itens.map(item => {
        const painel = paineis?.[chaveDoItem(item)];
        const id = 'item-' + item.tipo + '-' + item.cnpj;
        return <article key={chaveDoItem(item)} className="item-lista" aria-labelledby={id}>
          <h3 id={id}>{item.rotulo}{painel?.nome && <small> · {painel.nome}</small>}</h3>
          <Painel item={item} painel={painel} amostra={amostra} semCompanhias={semCompanhias} />
          <button type="button" className="botao-secundario" onClick={() => tirar(item)}>Tirar {item.rotulo} da lista</button>
        </article>;
      })}
    {itens !== null && <div className="tools">
      {itens.length > 0 && (confirmando ? <>
        <button type="button" className="botao" onClick={apagarTudo}>Confirmar: apagar tudo</button>
        <button type="button" className="botao-secundario" onClick={() => setConfirmando(false)}>Cancelar</button>
      </> : <button type="button" className="botao-secundario" onClick={() => setConfirmando(true)}>Apagar tudo</button>)}
      {itens.length > 0 && <button type="button" className="botao-secundario" onClick={exportar}>Exportar arquivo</button>}
      <div><label htmlFor="importar-lista">Importar arquivo de lista (.json)</label>
        <input id="importar-lista" type="file" accept="application/json,.json" onChange={importar} /></div>
    </div>}
    <p className="legenda">O arquivo exportado é gerado no navegador e baixado direto para o seu aparelho; importar lê o
      arquivo aqui mesmo, sem enviá-lo. A lista guarda só o tipo, o CNPJ (número de registro na Receita Federal) e o código ou nome de cada item, sem data nem identificação.
      Não é recomendação de investimento.</p>
  </section>;
}
