// Só o behavior /participar associa esta função. Recusar inclusive query e URI
// normalizada/ambígua; a aplicação valida Origin, tipo JSON e corpo.
function handler(event) {
  var request = event.request;
  if (request.uri !== '/participar' || Object.keys(request.querystring || {}).length) {
    return { statusCode: 400, statusDescription: 'Bad Request', headers: { 'cache-control': { value: 'no-store' } } };
  }
  if (request.method !== 'POST') {
    return { statusCode: 405, statusDescription: 'Method Not Allowed', headers: { allow: { value: 'POST' }, 'cache-control': { value: 'no-store' } } };
  }
  return request;
}
