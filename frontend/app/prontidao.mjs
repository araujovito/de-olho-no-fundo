/** 200 só para a confirmação explícita da nova API. Não propaga detalhes ou payloads externos. */
export function prontidaoDaApi(resposta) {
  if (resposta?.modo === 'api' && resposta.dados?.estado === 'PRONTO'
      && resposta.dados.leituraDisponivel === true) {
    return { status: 200, corpo: { estado: 'PRONTO', leituraDisponivel: true } };
  }
  return { status: 503, corpo: { estado: 'INDISPONIVEL', leituraDisponivel: false } };
}
