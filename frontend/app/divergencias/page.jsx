// Livro de divergências de um trimestre com CDA: a contagem por tipo, o gráfico das maiores diferenças de valor e
// todas as entradas, cada uma com o que o Relatório Gerencial e a CDA informam. A home mostra só o gráfico e liga
// para cá. ?competencia=AAAA-MM escolhe o relatório; o livro é o da CDA ligada a ele.
import Divergencias from '../divergencias';
import Moldura, { ultimaColeta } from '../moldura';
import { competencia } from '../componentes/formato.mjs';
import { carregarDevedores, parametro } from '../carga.mjs';
import { metadados } from '../metadados.mjs';
import { direcaoDaPagina } from '../ousado/direcao.mjs';

export const dynamic = 'force-dynamic';

export const metadata = metadados({
  titulo: 'Onde o Relatório Gerencial e a CDA do RURA11 divergem',
  descricao: 'O livro de divergências do RURA11: cada entrada em que o relatório da gestora e a CDA entregue à CVM não dizem a mesma coisa, com os dois lados, a linha do relatório e o nó do XML, sem escolher qual está certo.',
  caminho: '/divergencias', imagem: 'ficha',
});

export default async function LivroDeDivergencias({ searchParams }) {
  const parametros = await searchParams;
  const pedida = parametro(parametros?.competencia, null, 7);
  const [d, direcao] = await Promise.all([carregarDevedores(pedida), direcaoDaPagina(parametros)]);
  const { exposicao } = d;
  const livro = d.livro?.modo === 'api' ? d.livro.dados : null;
  const lt = d.lookthrough?.modo === 'api' ? d.lookthrough.dados : null;
  const cdas = d.meses.filter(m => m.temCda);
  return <Moldura pagina="divergencias" atualizacao={ultimaColeta(exposicao?.relatorio?.coletadoEm, exposicao?.ligacao?.cda?.coletadoEm)}
    asOf={[{ rotulo: 'CDA', valor: livro && competencia(livro.competencia) }]}>
    <div className="produto">
      <p className="tipo">RURA11 · livro de divergências</p>
      <h1>Onde as fontes divergem<small>O relatório mensal da gestora ao lado da carteira declarada (CDA), trimestre a
        trimestre</small></h1>
    </div>
    <p className="legenda">O Relatório Gerencial, relatório mensal da gestora, nomeia os devedores. A CDA é entregue à
      Comissão de Valores Mobiliários (CVM). O livro lista onde os dois não dizem a mesma coisa, com valores em % do PL
      (patrimônio líquido), sem escolher um lado. Vários devedores do RURA11 são cotas de outros Fiagros (fundos do
      agronegócio).</p>
    <p><a href="/#divergencias">Voltar à ficha do RURA11</a></p>
    {cdas.length > 1 && <form className="tools" method="get" action="/divergencias">
      <div><label htmlFor="competencia">Trimestre com CDA</label>
        <select id="competencia" name="competencia" defaultValue={livro?.competencia ?? d.selecionada}>
          {cdas.map(m => <option key={m.competencia} value={m.competencia}>{competencia(m.competencia)}</option>)}
        </select></div>
      <button type="submit" className="botao">Consultar</button>
    </form>}
    <Divergencias completo estado={d.livro?.modo ?? d.estado} livro={livro} competenciaExposicao={exposicao?.competencia}
      plMilhoes={Number.isFinite(lt?.patrimonioLiquido) ? lt.patrimonioLiquido / 1e6 : undefined} papeis={direcao === 'z'} />
  </Moldura>;
}
