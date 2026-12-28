import LinhaDeFonte from '../componentes/LinhaDeFonte';
import PainelOrigem from '../componentes/PainelOrigem';
import { competencia, dataCurta } from '../componentes/formato.mjs';
import { fonteCvm } from '../fundos-papel.mjs';

export function MensalAusente() { return <span className="muted">Sem informe mensal importado</span>; }
export function TrimestralAusente() { return <span className="muted">Sem informe trimestral importado</span>; }

export function FonteInforme({ informe, trimestral = false }) {
  if (!informe) return null;
  const data = trimestral ? informe.dataReferencia : informe.competencia;
  const documento = trimestral ? 'Informe trimestral FII' : 'Informe mensal FII';
  const url = fonteCvm(informe.fonteUrl);
  return <>
    <LinhaDeFonte documento={documento} url={url} competencia={data} coletadoEm={informe.coletadoEm}
      origem="Portal de Dados Abertos da CVM" />
    <PainelOrigem rotulo="Ver arquivo e versão" origem={{ documento, competencia: data, url,
      coletadoEm: informe.coletadoEm, sha256: informe.arquivoSha256 }}
      extras={[{rotulo:'Versão', valor: String(informe.versao)}, {rotulo:'Entregue em', valor:dataCurta(informe.dataEntrega)},
        {rotulo:'Arquivos CSV', valor:informe.arquivosCsv, mono:true}]} />
  </>;
}
export function DataInforme({ informe, trimestral }) {
  return informe ? <><strong>{trimestral ? dataCurta(informe.dataReferencia) : competencia(informe.competencia)}</strong>
    <small>Versão {informe.versao}</small></> : trimestral ? <TrimestralAusente /> : <MensalAusente />;
}
export function mensagemModo(modo) {
  return modo === 'sem-api' ? 'API não configurada neste ambiente. Nenhum valor foi estimado.'
    : modo === 'ausente' ? 'Não há dados disponíveis nesta rota. Nenhum valor foi estimado.'
    : 'Não foi possível confirmar os dados da API agora. Nenhuma amostra substituiu a fonte.';
}
