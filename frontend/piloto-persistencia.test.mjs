import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import { validar, configuracao } from './app/participar/piloto.mjs';
import { POST } from './app/participar/route.js';
const chave = 'a'.repeat(64);
const convite = {evento:'cadastro',email:' A@EXAMPLE.INVALID ',chave,consentimento:'convite-v1'};
const env = {CA_PILOTO_ATIVO:'1',CA_ORIGEM:'http://localhost:3000',CA_PILOTO_DATABASE_URL:'postgresql://teste:teste@localhost:55480/piloto_teste'};
test('gate falha fechado, TLS remoto e origem exata',()=>{
 assert.equal(configuracao({}),null);
 assert.ok(configuracao(env));
 assert.equal(configuracao({...env,CA_PILOTO_ATIVO:'0'}),null);
 assert.equal(configuracao({...env,CA_ORIGEM:'http://localhost:3000/'}),null);
 assert.equal(configuracao({...env,CA_ORIGEM:'https://example.invalid'}),null);
 assert.ok(configuracao({...env,CA_ORIGEM:'https://example.invalid',CA_PILOTO_DATABASE_URL:'postgresql://ca@db.invalid/piloto?sslmode=verify-full'}));
 assert.equal(configuracao({...env,CA_PILOTO_DATABASE_URL:env.CA_PILOTO_DATABASE_URL+'?host=db.invalid'}),null);
 assert.equal(configuracao({...env,CA_PILOTO_DATABASE_URL:env.CA_PILOTO_DATABASE_URL+'?sslmode=verify-full&sslmode=disable'}),null);
});
test('consentimento e exclusão; métricas recusam PII e evento forjado',()=>{
 assert.equal(validar(convite).email,'a@example.invalid');
 assert.equal(validar({...convite,consentimento:false}),null);
 assert.equal(validar({...convite,debug:'x'}),null);
 assert.equal(validar({...convite,chave:'a'}),null);
 assert.equal(validar({...convite,email:'abc@@example.invalid'}),null);
 assert.ok(validar({evento:'exclusao',email:'a@example.invalid',chave}));
 let m={evento:'simulacao',origem:'instagram',consentimento:'metrica-v1'};
 assert.ok(validar(m));
 assert.equal(validar({...m,email:'a@example.invalid'}),null);
 assert.equal(validar({...m,evento:'cadastro_confirmado'}),null);
 assert.equal(validar({...m,origem:'usuario-identificavel'}),null);
 assert.equal(validar({...m,consentimento:'convite-v1'}),null);
});
test('rota fechada por padrão, valida origem e tamanho real',async()=>{
 const orig=Object.fromEntries(Object.keys(env).map(k=>[k,process.env[k]]));
 const req=(body,headers={})=>new Request(env.CA_ORIGEM+'/participar',{method:'POST',body,headers:{'Content-Type':'application/json',origin:env.CA_ORIGEM,...headers}});
 try{
  delete process.env.CA_PILOTO_ATIVO;
  assert.equal((await POST(req(JSON.stringify(convite)))).status,503);
  Object.assign(process.env,env);
  assert.equal((await POST(new Request(env.CA_ORIGEM+'/participar?x=1',{method:'POST'}))).status,400);
  assert.equal((await POST(req('{}',{origin:'https://externo.invalid'}))).status,403);
  assert.equal((await POST(req('{}',{'Content-Type':'text/plain'}))).status,415);
  assert.equal((await POST(req('x'.repeat(1025)))).status,413);
  assert.equal((await POST(req('x'.repeat(1025),{'Content-Length':'1'}))).status,413);
  assert.equal((await POST(req('x'))).status,400);
  assert.equal((await POST(req('{}'))).status,400);
 }finally{for(const k in orig)orig[k]===undefined?delete process.env[k]:process.env[k]=orig[k];}
});

test('formulários sem hidratação fazem POST, nunca GET com contato/chave na URL', () => {
 const source=readFileSync(new URL('./app/testar/FormularioPiloto.jsx',import.meta.url),'utf8');
 const forms=source.match(/<form[^>]*>/g);
 assert.equal(forms.length,2);
 for (const form of forms) assert.match(form,/method="post" action="\/participar"/);
});
