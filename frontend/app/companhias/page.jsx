import Moldura from '../moldura';
import Aviso from '../componentes/Aviso';
import TabelaDados from '../componentes/TabelaDados';
import { consultar } from '../api.mjs';
import { parametro } from '../carga.mjs';
import { metadados } from '../metadados.mjs';
import { buscarCompanhias, dataDfp } from './dados.mjs';

export const dynamic = 'force-dynamic';
export const metadata = metadados({ titulo: 'Companhias abertas', descricao: 'Demonstrações anuais e fontes da CVM.', caminho: '/companhias' });

export default async function Companhias({ searchParams }) {
  const p = await searchParams;
  const q = parametro(p?.q).trim();
  const resposta = await consultar('/api/companhias');
  const base = resposta.dados;
  const disponivel = resposta.modo === 'api' && Array.isArray(base?.companhias);
  const lista = disponivel ? buscarCompanhias(base.companhias, q) : [];
  const paginas = Math.max(1, Math.ceil(lista.length / 30));
  const pagina = Math.min(paginas, Math.max(1, Number.parseInt(parametro(p?.pagina, '1'), 10) || 1));
  const link = n => '/companhias?' + new URLSearchParams({ q, pagina: String(n) });

  return <Moldura pagina="companhias">
    <div className="produto">
      <p className="tipo">Dados abertos da CVM</p>
      <h1>Companhias abertas</h1>
      <p>Veja os números anuais importados e abra o documento original. Esta página não é uma lista de devedores do RURA11.</p>
    </div>
    {!disponivel ? <Aviso>A base de companhias está indisponível nesta conexão.</Aviso> : <>
      <p>{base.criterio} {base.comDfp} de {base.total} companhias com números anuais importados.</p>
      <form action="/companhias" className="tools">
        <label htmlFor="buscar-companhia">Nome ou CNPJ</label>
        <input id="buscar-companhia" name="q" defaultValue={q} maxLength={64} type="search" />
        <button className="botao" type="submit">Buscar</button>
        {q && <a href="/companhias">Limpar busca</a>}
      </form>
      {!lista.length ? <Aviso>Nenhuma companhia encontrada no recorte importado.</Aviso>
        : <TabelaDados rotulo="Companhias encontradas" densa>
          <thead><tr><th scope="col">Companhia</th><th scope="col">CNPJ</th><th scope="col">Números importados até</th></tr></thead>
          <tbody>{lista.slice((pagina - 1) * 30, pagina * 30).map(({ companhia, ultimoExercicio }) =>
            <tr key={companhia.cnpj}><th scope="row"><a href={'/companhias/' + companhia.cnpj}>{companhia.denominacaoSocial}</a></th>
              <td>{companhia.cnpj}</td><td>{ultimoExercicio ? dataDfp(ultimoExercicio.dataReferencia) : 'Sem números importados'}</td></tr>)}</tbody>
        </TabelaDados>}
      {paginas > 1 && <nav className="tools" aria-label="Páginas de companhias">
        {pagina > 1 && <a href={link(pagina - 1)}>Anterior</a>}
        <span>Página {pagina} de {paginas}</span>
        {pagina < paginas && <a href={link(pagina + 1)}>Próxima</a>}
      </nav>}
    </>}
  </Moldura>;
}
