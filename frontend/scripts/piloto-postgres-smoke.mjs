// Rode somente com Next local habilitado e PostgreSQL descartável de nome piloto_teste.
import assert from 'node:assert/strict';
import pg from 'pg';
const { CA_TESTE_DATABASE_URL, CA_TESTE_ORIGEM } = process.env;
const local = new URL(CA_TESTE_DATABASE_URL);
const origem = new URL(CA_TESTE_ORIGEM);
assert.ok(['localhost','127.0.0.1'].includes(local.hostname) && local.pathname === '/piloto_teste');
assert.ok(['localhost','127.0.0.1'].includes(origem.hostname) && origem.protocol === 'http:');
const db = new pg.Client({connectionString:CA_TESTE_DATABASE_URL});
await db.connect();
const submit = async dados => (await fetch(origem.origin+'/participar',{method:'POST',headers:{origin:origem.origin,'content-type':'application/json'},body:JSON.stringify(dados)})).status;
const n = async sql => (await db.query(sql)).rows[0].n;
try {
  assert.equal(await n('select count(*)::integer n from ca_piloto.convite'),0,'use banco descartável vazio');
  assert.equal(await n('select count(*)::integer n from ca_piloto.evento_diario'),0,'use banco descartável vazio');
  const a={evento:'cadastro',email:'A@example.invalid',chave:'1'.repeat(64),consentimento:'convite-v1'};
  assert.deepEqual(await Promise.all(Array.from({length:10},()=>submit(a))),Array(10).fill(204));
  assert.equal(await n('select count(*)::integer n from ca_piloto.convite'),1);
  assert.equal(await n("select quantidade::integer n from ca_piloto.evento_diario where evento='cadastro_confirmado'"),1);
  assert.equal(await submit({...a,email:'b@example.invalid',chave:'2'.repeat(64)}),204);
  assert.equal(await submit({evento:'exclusao',email:a.email,chave:'2'.repeat(64)}),204);
  assert.equal(await n('select count(*)::integer n from ca_piloto.convite'),2);
  assert.equal(await submit({evento:'exclusao',email:a.email,chave:a.chave}),204);
  assert.equal(await n('select count(*)::integer n from ca_piloto.convite'),1);
  assert.equal(await submit({evento:'fonte',origem:'instagram',consentimento:'metrica-v1'}),204);
  assert.equal(await submit({evento:'fonte',origem:'instagram',consentimento:'metrica-v1',email:a.email}),400);
  assert.equal(await n("select quantidade::integer n from ca_piloto.evento_diario where evento='fonte'"),1);
  console.log('OK: 10 pedidos concorrentes, deduplicação, exclusão por chave e métrica sem PII. Restam somente dados sintéticos para testar reinício e expurgo.');
} finally { await db.end(); }
