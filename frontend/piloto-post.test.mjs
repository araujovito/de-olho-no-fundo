import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { runInNewContext } from 'node:vm';
const source = readFileSync(new URL('../infra/piloto-post.js', import.meta.url), 'utf8');
const req = (method, uri='/participar', querystring={}) => ({request:{method,uri,querystring,headers:{}}});
const call = event => runInNewContext(source+'\nhandler(event);',{event});
test('aceita somente POST no caminho exato sem query', () => {
  const event=req('POST');
  assert.equal(call(event), event.request);
  for (const method of ['GET','HEAD','OPTIONS','DELETE','PUT','PATCH'])
    assert.equal(call(req(method)).statusCode,405);
});
test('rejeita caminho alternativo e query mesmo em POST', () => {
  for (const uri of ['/participar/','//participar','/participar%2f','/api/participar','/a/../participar'])
    assert.equal(call(req('POST',uri)).statusCode,400);
  assert.equal(call(req('POST','/participar',{email:{value:'sintetico@example.invalid'}})).statusCode,400);
});
test('proxy exige segredo e deixa escrita desligada', () => {
  const cfg=readFileSync(new URL('../infra/origem-nginx.conf.example', import.meta.url),'utf8');
  assert.match(cfg,/if \(\$origem_autorizada = 0\) \{ return 403; \}/);
  assert.match(cfg,/set \$post_habilitado 0;/);
  assert.match(cfg,/client_max_body_size 1k;/);
  assert.match(cfg,/limit_req_status 429;/);
  assert.match(cfg,/access_log off;/);
  assert.match(cfg,/proxy_set_header X-Carteira-Origin "";/);
});
