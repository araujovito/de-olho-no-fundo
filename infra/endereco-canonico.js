// CloudFront Function (cloudfront-js-2.0), evento viewer-request. Quem chega por outro nome que não o domínio
// canônico (o *.cloudfront.net da distribuição) recebe 301 para https://<domínio>, com o mesmo caminho e a mesma
// query string. O Terraform troca __DOMINIO__ pelo valor de var.dominio (infra/dominio.tf). Testada em
// frontend/dominio.test.mjs.
var DOMINIO = '__DOMINIO__';

function parametro(nome, valor) {
  // Decodificar e codificar de novo deixa um formato só, sem codificar duas vezes o que já veio codificado.
  var v = valor;
  try { v = decodeURIComponent(valor); } catch (e) { /* % solto: codifica como veio */ }
  return encodeURIComponent(nome) + (valor === '' ? '' : '=' + encodeURIComponent(v));
}

function handler(event) {
  var pedido = event.request;
  var host = pedido.headers.host ? pedido.headers.host.value.toLowerCase() : '';
  if (host === DOMINIO) return pedido;

  var partes = [];
  var qs = pedido.querystring || {};
  for (var nome in qs) {
    var item = qs[nome];
    if (item.multiValue) {
      for (var i = 0; i < item.multiValue.length; i++) partes.push(parametro(nome, item.multiValue[i].value));
    } else {
      partes.push(parametro(nome, item.value));
    }
  }
  // O caminho sai sempre com uma barra só no começo: "//x" no Location vira um endereço de outro site no navegador.
  var caminho = '/' + pedido.uri.replace(/^\/+/, '');
  return {
    statusCode: 301,
    statusDescription: 'Moved Permanently',
    headers: { location: { value: 'https://' + DOMINIO + caminho + (partes.length ? '?' + partes.join('&') : '') } },
  };
}
