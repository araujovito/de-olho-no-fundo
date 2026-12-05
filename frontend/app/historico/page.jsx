// Série longa do PL e da cota patrimonial (Informe Mensal FII até 05/2025, FIAGRO desde 06/2025) e a tabela mensal.
// A home mostra só uma frase com o primeiro e o último mês e liga para cá.
import Moldura, { ultimaColeta } from '../moldura';
import { Historico } from '../perguntas';
import { consultar } from '../api.mjs';
import { carregarInformes } from '../carga.mjs';
import { mes } from '../dados.mjs';
import { metadados } from '../metadados.mjs';

export const dynamic = 'force-dynamic';

export const metadata = metadados({
  titulo: 'Patrimônio e cota patrimonial do RURA11 mês a mês',
  descricao: 'A série do patrimônio líquido e da cota patrimonial do RURA11 desde 2022, dos informes mensais da CVM (FII até 05/2025, Fiagro desde 06/2025), com a fonte de cada mês. Cota patrimonial não é preço de bolsa.',
  caminho: '/historico', imagem: 'ficha',
});

export default async function PaginaHistorico() {
  const [{ series }, serieLonga] = await Promise.all([carregarInformes(), consultar('/api/fundos/rura11/serie-longa')]);
  const atual = series[0];
  return <Moldura pagina="historico" atualizacao={ultimaColeta(atual?.coletadoEm)}
    asOf={[{ rotulo: 'Informe', valor: atual && mes(atual.competencia) }]}>
    <div className="produto">
      <p className="tipo">RURA11 · histórico patrimonial</p>
      <h1>Patrimônio mês a mês<small>Informes mensais entregues à CVM, um ponto por mês</small></h1>
    </div>
    <p><a href="/#historico">Voltar à ficha do RURA11</a></p>
    <Historico estado={serieLonga.modo} serie={serieLonga.modo === 'api' ? serieLonga.dados : null} series={series} />
  </Moldura>;
}
