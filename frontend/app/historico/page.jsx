// Série longa do PL e da cota patrimonial (Informe Mensal FII até 05/2025, FIAGRO desde 06/2025) e a tabela mensal.
// A home mostra só uma frase com o primeiro e o último mês e liga para cá.
import Moldura, { ultimaColeta } from '../moldura';
import { Historico } from '../perguntas';
import { consultar } from '../api.mjs';
import { carregarInformes } from '../carga.mjs';
import { mes } from '../dados.mjs';
import { metadados } from '../metadados.mjs';
import { direcaoDaPagina } from '../ousado/direcao.mjs';

export const dynamic = 'force-dynamic';

export const metadata = metadados({
  titulo: 'Patrimônio e cota patrimonial do RURA11 mês a mês',
  descricao: 'A série do patrimônio líquido e da cota patrimonial do RURA11 desde 2022, dos informes mensais da CVM (FII até 05/2025, Fiagro desde 06/2025), com a fonte de cada mês. Cota patrimonial não é preço de bolsa.',
  caminho: '/historico', imagem: 'ficha',
});

export default async function PaginaHistorico({ searchParams }) {
  const [{ series }, serieLonga, direcao] = await Promise.all([carregarInformes(), consultar('/api/fundos/rura11/serie-longa'),
    direcaoDaPagina(await searchParams)]);
  const atual = series[0];
  return <Moldura pagina="historico" atualizacao={ultimaColeta(atual?.coletadoEm)}
    asOf={[{ rotulo: 'Informe', valor: atual && mes(atual.competencia) }]}>
    <div className="produto">
      <p className="tipo">RURA11 · histórico patrimonial</p>
      <h1>Patrimônio mês a mês<small>Informes mensais, entregues todo mês à Comissão de Valores Mobiliários (CVM): um ponto por
        mês</small></h1>
    </div>
    <p className="legenda">O Informe Mensal é o formulário que o fundo entrega todo mês. Traz o PL (patrimônio líquido),
      a cota patrimonial (patrimônio dividido pelo número de cotas) e os cotistas. Cada ponto é uma competência, o mês a
      que os números se referem. O RURA11 é um Fiagro (fundo do agronegócio). Até 05/2025, entregava o informe de FII (fundo
      de investimento imobiliário), com o mesmo CNPJ, o número de registro na Receita Federal.</p>
    <p><a href="/#historico">Voltar à ficha do RURA11</a></p>
    <Historico estado={serieLonga.modo} serie={serieLonga.modo === 'api' ? serieLonga.dados : null} series={series} papeis={direcao === 'z'} />
  </Moldura>;
}
