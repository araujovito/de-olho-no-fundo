// Minha lista (Fase 9, regra 9 do ROTEIRO). O servidor monta o painel de TODOS os itens cobertos, sem saber o que
// está na lista de ninguém; o navegador lê a lista do localStorage e escolhe quais painéis mostrar. Assim nenhuma
// consulta, URL ou log depende da lista.
import Moldura from '../moldura';
import MinhaLista from './lista';
import { consultar } from '../api.mjs';
import { carregarInformes } from '../carga.mjs';
import { montarPaineis } from '../minha-lista.mjs';
import { metadados } from '../metadados.mjs';

export const dynamic = 'force-dynamic';

export const metadata = metadados({
  titulo: 'Minha lista',
  descricao: 'Os fundos que você marcou, com o painel resumido de cada um e a data de cada dado. A lista fica só no seu navegador: não é enviada ao servidor.',
  caminho: '/minha-lista', imagem: 'sobre',
});

export default async function PaginaMinhaLista() {
  const [{ series, modo }, comparador] = await Promise.all([carregarInformes(), consultar('/api/comparador/rastreabilidade')]);
  const paineis = montarPaineis({ informes: series, comparador: comparador.modo === 'api' ? comparador.dados : null });
  return <Moldura atualizacao={null} pagina="minha-lista">
    <div className="produto">
      <p className="tipo">Só neste navegador</p>
      <h1>Minha lista<small>Os itens que você marcou, com o painel de cada um</small></h1>
    </div>
    <p className="muted">A lista fica guardada só neste navegador (localStorage). Ela não é enviada ao servidor, não entra
      no endereço da página, não vai para cookie, log ou análise de uso. Esta página traz do servidor o painel de todos os
      itens que o site cobre e mostra, aqui mesmo, só os que você marcou. Outro navegador ou outro aparelho tem outra
      lista; para levar a sua, exporte o arquivo.</p>
    <MinhaLista paineis={paineis} amostra={modo === 'amostra'} />
  </Moldura>;
}
