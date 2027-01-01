-- Execute em banco dedicado, pelo operador de migração, nunca como o papel HTTP.
-- O login ca_piloto_web deve existir previamente (sem privilégios administrativos).
BEGIN;
CREATE SCHEMA ca_piloto;
REVOKE ALL ON SCHEMA ca_piloto FROM PUBLIC;
CREATE TABLE ca_piloto.convite (
  email text PRIMARY KEY CHECK (length(email) <= 254 AND email = lower(email)),
  segredo_sha256 text NOT NULL CHECK (segredo_sha256 ~ '^[0-9a-f]{64}$'),
  consentimento text NOT NULL CHECK (consentimento = 'convite-v1'),
  criado_em timestamptz NOT NULL DEFAULT now(),
  expira_em timestamptz NOT NULL DEFAULT now() + interval '30 days'
);
CREATE INDEX convite_expiracao ON ca_piloto.convite (expira_em);
CREATE TABLE ca_piloto.evento_diario (
  dia date NOT NULL,
  evento text NOT NULL CHECK (evento IN ('visita','exemplo','fonte','simulacao','cadastro_confirmado')),
  origem text NOT NULL CHECK (origem IN ('direto','instagram','nao_informada')),
  quantidade bigint NOT NULL CHECK (quantidade > 0),
  PRIMARY KEY (dia,evento,origem)
);
REVOKE ALL ON ALL TABLES IN SCHEMA ca_piloto FROM PUBLIC;
GRANT USAGE ON SCHEMA ca_piloto TO ca_piloto_web;
GRANT SELECT,INSERT,DELETE ON ca_piloto.convite TO ca_piloto_web;
GRANT SELECT,INSERT,UPDATE,DELETE ON ca_piloto.evento_diario TO ca_piloto_web;
COMMIT;
