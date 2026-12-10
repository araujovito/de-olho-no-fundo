// Carteira da CDA (recorte de crédito, com filtro) e a consulta de CRA por código da demonstração financeira. Saíram
// da home para ela responder às perguntas e levar adiante; aqui ficam as listas inteiras. Os dois formulários são GET
// renderizados no servidor e um preserva os parâmetros do outro.
import Moldura from '../moldura';
import Carteira from '../secoes/carteira';
import CreditoDocumentado from '../secoes/credito';
import { consultar } from '../api.mjs';
import { carregarCarteira, parametro } from '../carga.mjs';
import { mes } from '../dados.mjs';
import { metadados } from '../metadados.mjs';
import { direcaoDaPagina } from '../ousado/direcao.mjs';

export const dynamic = 'force-dynamic';

export const metadata = metadados({
  titulo: 'Carteira do RURA11 na CDA e consulta de CRA',
  descricao: 'As posições de crédito privado que o RURA11 declara na CDA trimestral, com o emissor declarado, o vencimento, o valor e o % do PL, e a consulta de oito CRAs pela demonstração financeira, com a fonte de cada número.',
  caminho: '/carteira', imagem: 'ficha',
});

export default async function PaginaCarteira({ searchParams }) {
  const p = (await searchParams) ?? {};
  const busca = parametro(p.busca).trim(), ordem = parametro(p.ordem, 'maior'), codigo = parametro(p.codigo, '', 32).trim();
  const [carteira, fichas, direcao] = await Promise.all([carregarCarteira(), consultar('/api/credito'), direcaoDaPagina(p)]);
  return <Moldura pagina="carteira" secoes={[['#carteira', 'Posições na CDA'], ['#credito', 'Consulta de CRA']]}
    asOf={[{ rotulo: 'CDA', valor: carteira.dados && mes(carteira.dados.competencia) }]}>
    <div className="produto">
      <p className="tipo">RURA11 · carteira</p>
      <h1>Carteira na CDA<small>A carteira declarada pelo fundo à Comissão de Valores Mobiliários (CVM) a cada trimestre,
        posição a posição</small></h1>
    </div>
    {/* Siglas e termos da tabela explicados antes dela (docs/ROTEIRO-leitura.md, Etapas 2 e 8) */}
    <p className="legenda">Cada posição traz o emissor declarado, quem a CDA aponta como emissor do título, e o % do PL
      (patrimônio líquido). Num CRA (certificado de recebíveis do agronegócio), o emissor é a securitizadora, empresa que
      emite o título; não é o devedor. Há também CRI (certificado de recebíveis imobiliários) e CPR (cédula de produto
      rural).</p>
    <p><a href="/#fontes">Voltar à ficha do RURA11</a></p>
    <Carteira carteira={carteira} busca={busca} ordem={ordem} codigo={codigo} papeis={direcao === 'z'} />
    <CreditoDocumentado codigo={codigo} busca={busca} ordem={ordem} fichas={fichas} />
  </Moldura>;
}
