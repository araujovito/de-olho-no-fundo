import Moldura from '../moldura';
import Aviso from '../componentes/Aviso';
import { CabecalhoBoletim, Caderno } from '../fundos-papel/pecas';
import { consultar } from '../api.mjs';
import { metadados } from '../metadados.mjs';
import { paginaFundoPapel } from '../fundos-papel.mjs';
import { ROTULOS_ESTADO, ROTULOS_EVIDENCIA_LOCAL, ROTULOS_VIGENCIA_LOCAL, ROTA_QUALIDADE_FONTES, qualidadeDasFontes } from '../qualidade-fontes.mjs';
import './fontes.css';

export const dynamic = 'force-dynamic';
export const metadata = metadados({ titulo: 'Atualização das fontes', descricao: 'Datas de referência e de coleta dos recortes oficiais de FIIs de papel, CRI e CRA, com lacunas e limites explícitos.', caminho: '/atualizacao-fontes', imagem: 'sobre' });

const dia = s => s.split('-').reverse().join('/');
const mes = s => s.split('-').reverse().join('/');
const coleta = new Intl.DateTimeFormat('pt-BR', {
  timeZone: 'America/Sao_Paulo', day: '2-digit', month: '2-digit', year: 'numeric',
  hour: '2-digit', minute: '2-digit', timeZoneName: 'short',
});

function Recorte({ titulo, indicador, evidencia }) {
  const i = indicador;
  return <div className="recorte-fonte">
    <h4>{titulo}</h4>
    <p className="estado-fonte"><strong>{ROTULOS_ESTADO[i.estado]}</strong></p>
    {i.defasado === true && i.estado !== 'DEFASADO' && <p className="legenda">Também está anterior à meta de competência.</p>}
    <dl>
      <div><dt>Data de referência</dt><dd>{i.dataReferencia
        ? <time dateTime={i.dataReferencia}>{dia(i.dataReferencia)}</time> : 'Não confirmada'}</dd></div>
      <div><dt>Coleta registrada</dt><dd>{i.coletadoEm
        ? <time dateTime={i.coletadoEm}>{coleta.format(new Date(i.coletadoEm))}</time> : 'Não confirmada'}</dd></div>
      <div><dt>Competência-alvo</dt><dd>{mes(i.competenciaAlvo)}</dd></div>
    </dl>
    {evidencia && <EvidenciaRadar e={evidencia} />}
  </div>;
}

const numero = new Intl.NumberFormat('pt-BR');
function Contagens({ itens }) {
  return <dl className="contagens-inventario">{itens.map(([rotulo, valor]) =>
    <div key={rotulo}><dt>{rotulo}</dt><dd>{numero.format(valor)}</dd></div>)}</dl>;
}
function Ultimo({ titulo, data }) {
  return <p className="legenda">{titulo}: {data ? <time dateTime={data}>{coleta.format(new Date(data))}</time> : 'Não confirmado'}</p>;
}
function EstadoLocal({ e }) {
  return <p className="estado-fonte"><strong>{ROTULOS_EVIDENCIA_LOCAL[e.estado]}</strong></p>;
}
function EvidenciaRadar({ e }) {
  return <div className="inventario-radar">
    <p className="legenda">Inventário do lote local</p>
    <EstadoLocal e={e} />
    <p>{ROTULOS_VIGENCIA_LOCAL[e.vigenciaFonte]}</p>
    {e.competencia === null ? <p>Não há lote local registrado para contar.</p> : <>
      <Contagens itens={[
        ['Emissões declaradas no lote local', e.emissoesDeclaradasNoLote],
        ['Emissões armazenadas', e.emissoesPersistidas],
        ['Emissões sem registro de ativos e passivos', e.emissoesSemRegistroAtivoPassivo],
        ['Emissões sem registro de créditos', e.emissoesSemRegistroCreditos],
        ['Classes declaradas no lote local', e.classesDeclaradasNoLote],
        ['Classes armazenadas', e.classesPersistidas],
        ['Classes sem código de identificação CETIP', e.classesSemCodigoCetip],
      ]} />
      <p className="legenda">Registro de impressão digital do conteúdo (hash): {e.hashSemanticoRegistrado ? 'Presente' : 'Ausente'}.</p>
    </>}
  </div>;
}
function Inventario({ e }) {
  return <Caderno id="inventario-local" titulo="Inventário local de documentos">
    <p>São contagens dos registros da plataforma, não do universo de publicações externas. Não identificam ativos ou devedores.</p>
    <p>Falhas ocorridas antes de um registro não são medidas. As categorias podem se sobrepor: não some as contagens.</p>
    <p>Zero registros não significa que nenhum evento ocorreu. Zero lacunas registradas não prova uma leitura completa.</p>
    <div className="grade-inventario">
      <section aria-labelledby="titulo-eventos-locais"><h3 id="titulo-eventos-locais">Eventos registrados</h3>
        <EstadoLocal e={e.eventos} />
        <Contagens itens={[
          ['Todos os registros de eventos, inclusive cancelados', e.eventos.eventosRegistrados],
          ['Eventos sem versão registrada', e.eventos.eventosSemVersao],
          ['Eventos com última versão cancelada', e.eventos.eventosUltimaVersaoCancelada],
          ['Eventos sem o mesmo arquivo mensal usado para identificar o registro', e.eventos.eventosSemMesmoArquivoDeIdentidade],
          ['Eventos com fonte mensal bloqueada', e.eventos.eventosComFonteMensalBloqueada],
          ['Eventos com PDF divergente da última versão', e.eventos.eventosComPdfFonteDivergente],
          ['Versões de arquivos de origem', e.eventos.arquivosFonteVersionados],
          ['Documentos com mais de uma impressão digital (hash)', e.eventos.documentosFonteComMultiplosHashes],
        ]} />
        <Ultimo titulo="Último registro de versão" data={e.eventos.ultimoRegistroEm} />
      </section>
      <section aria-labelledby="titulo-pdfs-locais"><h3 id="titulo-pdfs-locais">PDFs no cache de alertas</h3>
        <EstadoLocal e={e.pdfsAlertas} />
        <p>Somente documentos com último estado local ativo, não uma confirmação externa atual. Não inclui os PDFs de outros módulos.</p>
        <Contagens itens={[
          ['Registros de PDF com último estado ativo', e.pdfsAlertas.pdfsAtivosGuardados],
          ['PDFs ilegíveis (texto não registrado)', e.pdfsAlertas.pdfsAtivosIlegiveis],
          ['PDFs com texto extraído vazio', e.pdfsAlertas.pdfsAtivosSemTextoExtraido],
          ['PDFs sem nenhuma verificação registrada', e.pdfsAlertas.pdfsAtivosSemNenhumaVerificacao],
        ]} />
        <Ultimo titulo="Último download registrado" data={e.pdfsAlertas.ultimoDownloadEm} />
      </section>
    </div>
    <p>O inventário não mede cobertura externa, pagamento de títulos, perdas ou risco de crédito. Nenhum estado certifica a qualidade dos dados.</p>
  </Caderno>;
}

function Indicadores({ dados: d }) {
  const evidencia = d.evidenciasLocais;
  const e = evidencia.modo === 'api' ? evidencia.dados : null;
  return <>
    <Caderno id="situacao-fontes" titulo="Situação da amostra">
      <p className="estado-amostra"><strong>{d.rotuloSituacao}</strong></p>
      <p>Avaliação em <time dateTime={d.avaliadoEm}>{dia(d.avaliadoEm)}</time>, pela data de São Paulo.</p>
      <p>O alvo mensal considera uma margem de {d.atrasoMensalMeses} {d.atrasoMensalMeses === 1 ? 'mês' : 'meses'}. O trimestral usa o último trimestre civil encerrado
        até o mês de avaliação menos {d.atrasoTrimestralMeses} {d.atrasoTrimestralMeses === 1 ? 'mês' : 'meses'}.</p>
      <p>São metas operacionais da plataforma, não prazos regulatórios.</p>
      <p>Uma competência na meta não confirma que a publicação externa mais recente foi importada.</p>
    </Caderno>
    <Caderno id="fontes-fiis" titulo="FIIs de papel">
      <p>O informe mensal é o formulário que o fundo entrega todo mês. O resultado trimestral acompanha a competência e a versão da carteira selecionada, sem substituir por outro período.</p>
      <ul className="fundos-fontes">{d.fundos.map(f => <li key={f.ticker}>
        <h3><a href={paginaFundoPapel(f.ticker)}>{f.ticker}</a></h3>
        <div className="grade-fontes">
          <Recorte titulo="Informe mensal" indicador={f.mensal} />
          <Recorte titulo="Carteira trimestral" indicador={f.trimestral} />
          <Recorte titulo="Resultado trimestral" indicador={f.resultadoTrimestral} />
        </div>
      </li>)}</ul>
    </Caderno>
    <Caderno id="fontes-credito" titulo="CRI e CRA">
      <p>Recorte do último lote mensal importado, separado por tipo de certificado. Não verifica todas as emissões ou todos os títulos.</p>
      {e && <p>As contagens são do lote importado, não do total publicado pela CVM. As lacunas podem se sobrepor e não indicam atraso de pagamento.</p>}
      <ul className="grade-fontes fundos-fontes"><li><h3>CRI</h3>
        <Recorte titulo="Informe mensal de CRI" indicador={d.cri} evidencia={e?.cri} /></li>
        <li><h3>CRA</h3><Recorte titulo="Informe mensal de CRA" indicador={d.cra} evidencia={e?.cra} /></li></ul>
    </Caderno>
    {e ? <Inventario e={e} /> : <Aviso titulo="Inventário local não confirmado.">
      {evidencia.modo === 'ausente' ? 'A API não informou o inventário adicional.' : 'A resposta adicional tem campos incompatíveis.'} Nenhuma contagem foi estimada.</Aviso>}
  </>;
}

export default async function AtualizacaoFontes() {
  // Uma consulta apenas nesta rota; o catálogo e as fichas não consultam este indicador.
  const { modo, dados } = qualidadeDasFontes(await consultar(ROTA_QUALIDADE_FONTES, { tempo: 6500 }));
  return <Moldura pagina="atualizacao-fontes">
    <div className="papel qualidade-fontes">
      <CabecalhoBoletim expediente="Carteira Aberta · Transparência" titulo="Atualização das fontes"
        olho="Veja de quando são os documentos da Comissão de Valores Mobiliários (CVM) usados na plataforma e quando foram coletados.">
        <p className="legenda"><a href="/fundos-papel">Voltar ao catálogo de fundos de investimento imobiliário (FIIs) de papel</a></p>
        <p>A competência é o mês a que os números se referem; a data de referência identifica o período do documento. A coleta registrada é quando a base local foi
          alimentada; não é a data da publicação na CVM. Uma coleta recente não torna o documento recente.</p>
        <p>CRI são certificados de recebíveis imobiliários; CRA são certificados de recebíveis do agronegócio.</p>
      </CabecalhoBoletim>
      {modo === 'api' ? <Indicadores dados={dados} /> : <Aviso titulo="Não foi possível confirmar a atualização das fontes agora.">
        Nenhuma competência, data de coleta ou situação foi estimada. Tente novamente mais tarde.</Aviso>}
      <Caderno id="limites-fontes" titulo="O que este painel não verifica">
        <ul>
          <li>Cobertura integral dos documentos e das posições: não verificada.</li>
          <li>Cobertura de eventos de crédito: não medida.</li>
          <li>Cobertura de dividendos gerenciais: não medida.</li>
        </ul>
        <p>Fonte contestada indica divergência documental registrada. Informe sem posições não significa carteira de valor zero. Data de referência futura indica inconsistência. Sem dados importados não significa ausência de documento na CVM.</p>
        <p>Os estados não são uma avaliação de risco de crédito,
          garantia de pagamento, recomendação de investimento ou teste de disponibilidade técnica.</p>
        <p>Fontes dos recortes: <a href="https://dados.cvm.gov.br/">Portal de Dados Abertos da CVM</a>. O painel verifica a base local,
          sem consultar as publicações externas a cada visita.</p>
      </Caderno>
    </div>
  </Moldura>;
}
