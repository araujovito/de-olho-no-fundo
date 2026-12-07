// Lista de fichas de crédito: todo CRA, CRI e CPR que as demonstrações financeiras importadas imprimem nas tabelas de
// composição da carteira, pela DF mais recente que traz o código. Vem de /api/credito; cada código abre a ficha.
import Aviso from '../componentes/Aviso';
import Selo from '../componentes/Selo';
import TabelaDados from '../componentes/TabelaDados';
import Moldura from '../moldura';
import { consultar } from '../api.mjs';
import { dia } from '../dados.mjs';
import { listaValida } from '../ficha-credito.mjs';
import { metadados } from '../metadados.mjs';

export const dynamic = 'force-dynamic';

export const metadata = metadados({
  titulo: 'Títulos de crédito do RURA11 nas demonstrações financeiras',
  descricao: 'Todos os CRAs, CRIs e CPRs das demonstrações financeiras do RURA11, por código, com a ficha de cada um.',
  caminho: '/credito',
});

const tipos = { CRA: 'CRA', CRI: 'CRI', CPR: 'CPR' };

export default async function ListaDeCredito() {
  const r = await consultar('/api/credito');
  const lista = r.modo === 'api' && listaValida(r.dados) ? r.dados : null;
  const titulos = lista ? [...lista.titulos].sort((a, b) => a.tipo.localeCompare(b.tipo) || a.codigo.localeCompare(b.codigo)) : [];
  return <Moldura pagina="carteira">
    <div className="produto">
      <p className="tipo">RURA11 · crédito por código</p>
      <h1>Títulos nas demonstrações financeiras<small>Cada CRA, CRI e CPR que a DF imprime, com a ficha do código</small></h1>
    </div>
    <p><a href="/carteira#credito">Voltar à carteira</a></p>
    {lista && !titulos.length && <Aviso>Nenhuma demonstração financeira importada.</Aviso>}
    {!lista ? <Aviso>{r.modo === 'sem-api' ? 'A API do projeto não está configurada aqui: a lista vem da API.'
      : r.modo === 'ausente' ? 'Nenhuma demonstração financeira importada.'
      : 'Não foi possível consultar a API agora. Nada é mostrado no lugar.'}</Aviso> : titulos.length > 0 && <>
      <p className="muted">{titulos.length} títulos em {lista.demonstracoes.length === 1 ? 'uma demonstração' : lista.demonstracoes.length + ' demonstrações'} (
        {lista.demonstracoes.map(d => <a key={d.documento.documentoId} href={d.documento.url} target="_blank" rel="noreferrer">data-base {dia(d.dataBase)}</a>)
          .reduce((a, b) => [a, ', ', b])}). {lista.aviso}</p>
      <TabelaDados rotulo="Títulos das demonstrações financeiras" densa>
        <thead><tr><th scope="col" className="fixa">Código</th><th scope="col">Tipo</th><th scope="col">Emissor</th>
          <th scope="col">Devedor</th><th scope="col">Vencimento</th><th scope="col" className="numero">R$ mil na data-base</th>
          <th scope="col">Nota de provisões</th></tr></thead>
        <tbody>{titulos.map(t => <tr key={t.codigo}>
          <th scope="row" className="fixa"><a href={'/credito/' + t.codigo}>{t.codigo}</a></th>
          <td>{tipos[t.tipo] ?? t.tipo}</td>
          <td>{t.emissor ?? 'Não informado'}</td>
          <td>{t.devedor ?? 'Não informado'}</td>
          <td>{dia(t.vencimento)}</td>
          <td className="numero">{t.valorImpresso ?? 'Não informado'} <small>({dia(t.dataBase)})</small></td>
          <td>{t.citadoEmProvisao ? <Selo tipo="marca">Cita o código</Selo> : <Selo tipo="ausente">Não cita</Selo>}</td>
        </tr>)}</tbody>
      </TabelaDados>
      <p className="muted legenda">Grafia de emissor e devedor como na fonte. "-" é o traço impresso na DF. Citar o código na nota de provisões não
        é inadimplência nem provisão individualizada: a ficha mostra o texto.</p>
    </>}
  </Moldura>;
}
