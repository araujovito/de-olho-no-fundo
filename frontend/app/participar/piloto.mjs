import { createHash } from 'node:crypto';
import pg from 'pg';

export const VERSAO_CONVITE = 'convite-v1';
export const VERSAO_METRICA = 'metrica-v1';
const ORIGENS = ['direto', 'instagram', 'nao_informada'];
const EVENTOS = ['visita', 'exemplo', 'fonte', 'simulacao'];
const emailValido = email => typeof email === 'string' && email.length <= 254 &&
  /^[a-z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-z0-9-]+(?:\.[a-z0-9-]+)+$/.test(email);
const chaveValida = chave => typeof chave === 'string' && /^[0-9a-f]{64}$/.test(chave);
const somente = (obj, campos) => Object.keys(obj).every(k => campos.includes(k));

export function validar(dados) {
  if (!dados || typeof dados !== 'object' || Array.isArray(dados)) return null;
  const {evento, consentimento, chave} = dados;
  if (evento === 'cadastro' || evento === 'exclusao') {
    const email = typeof dados.email === 'string' ? dados.email.trim().toLowerCase() : '';
    if (!emailValido(email) || !chaveValida(chave)) return null;
    if (evento === 'cadastro' && consentimento === VERSAO_CONVITE && somente(dados,['evento','email','chave','consentimento']))
      return {evento,email,chave,consentimento};
    if (evento === 'exclusao' && somente(dados,['evento','email','chave'])) return {evento,email,chave};
    return null;
  }
  if (EVENTOS.includes(evento) && consentimento === VERSAO_METRICA && ORIGENS.includes(dados.origem) &&
      somente(dados,['evento','origem','consentimento'])) return {evento, origem:dados.origem};
  return null;
}

export function configuracao(env = process.env) {
  if (env.CA_PILOTO_ATIVO !== '1' || !env.CA_PILOTO_DATABASE_URL || !env.CA_ORIGEM) return null;
  try {
    const origem = new URL(env.CA_ORIGEM);
    const banco = new URL(env.CA_PILOTO_DATABASE_URL);
    const local = ['localhost','127.0.0.1','[::1]'].includes(origem.hostname) &&
      ['localhost','127.0.0.1','[::1]'].includes(banco.hostname);
    if (origem.origin !== env.CA_ORIGEM || !['postgresql:','postgres:'].includes(banco.protocol)) return null;
    if ([...banco.searchParams.keys()].some(k=>k!=='sslmode') || banco.searchParams.getAll('sslmode').length>1) return null;
    if (!local && (origem.protocol !== 'https:' || banco.searchParams.get('sslmode') !== 'verify-full')) return null;
    return {origem:env.CA_ORIGEM, databaseUrl:env.CA_PILOTO_DATABASE_URL};
  } catch { return null; }
}
let pool, endereco;
function banco(config) {
  if (pool && endereco !== config.databaseUrl) throw new Error('reinicie após alterar banco');
  if (!pool) {
    endereco = config.databaseUrl;
    pool = new pg.Pool({connectionString:endereco,max:3,connectionTimeoutMillis:2000,
      statement_timeout:3000,idleTimeoutMillis:10000,application_name:'ca_piloto'});
    pool.on('error', () => {});
  }
  return pool;
}
export async function gravar(config, dados) {
  const client = await banco(config).connect();
  try {
    await client.query('BEGIN');
    // Também executar expurgo agendado sem tráfego; ver procedimento operacional.
    await client.query('DELETE FROM ca_piloto.convite WHERE expira_em <= now()');
    await client.query("DELETE FROM ca_piloto.evento_diario WHERE dia < (now() AT TIME ZONE 'UTC')::date - 29");
    if (dados.evento === 'cadastro') {
      const hash = createHash('sha256').update(dados.chave).digest('hex');
      const r = await client.query(
        'INSERT INTO ca_piloto.convite(email,segredo_sha256,consentimento) VALUES($1,$2,$3) ON CONFLICT(email) DO NOTHING',
        [dados.email,hash,dados.consentimento]);
      if (r.rowCount === 1) await contar(client,'cadastro_confirmado','nao_informada');
    } else if (dados.evento === 'exclusao') {
      const hash = createHash('sha256').update(dados.chave).digest('hex');
      await client.query('DELETE FROM ca_piloto.convite WHERE email=$1 AND segredo_sha256=$2',[dados.email,hash]);
    } else await contar(client,dados.evento,dados.origem);
    await client.query('COMMIT');
  } catch (erro) {
    await client.query('ROLLBACK').catch(()=>{});
    throw erro;
  } finally { client.release(); }
}
async function contar(client, evento, origem) {
  await client.query(
    "INSERT INTO ca_piloto.evento_diario(dia,evento,origem,quantidade) VALUES((now() AT TIME ZONE 'UTC')::date,$1,$2,1) " +
    "ON CONFLICT(dia,evento,origem) DO UPDATE SET quantidade=ca_piloto.evento_diario.quantidade+1",
    [evento,origem]);
}
