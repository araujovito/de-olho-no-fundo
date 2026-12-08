import { listaValida } from './ficha-credito.mjs';

/**
 * Se a API Spring está no ar e lê o banco, pela resposta de consultar('/api/credito'). É o que o teste de fumaça do
 * deploy usa para pegar uma API quebrada: as páginas respondem 200 mesmo com a API fora (mostram um aviso), e a
 * distribuição do CloudFront só fala com o Next, não com a API.
 *
 * Não depende de carga: sem DF importada, /api/credito responde 200 com a lista vazia, e isso é saudável. 404 (rota
 * ausente, API antiga), erro, resposta fora do formato ou sem API configurada são 503.
 */
export function saudeDaApi(resposta) {
  if (resposta?.modo === 'api' && listaValida(resposta.dados)) {
    return { status: 200, corpo: { api: 'ok', titulos: resposta.dados.titulos.length } };
  }
  const modo = resposta?.modo === 'api' ? 'fora-do-formato' : resposta?.modo ?? 'erro';
  return { status: 503, corpo: { api: modo } };
}
