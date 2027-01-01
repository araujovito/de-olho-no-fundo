-- Rodar diariamente no banco dedicado, inclusive quando não há tráfego.
BEGIN;
DELETE FROM ca_piloto.convite WHERE expira_em <= now();
DELETE FROM ca_piloto.evento_diario WHERE dia < (now() AT TIME ZONE 'UTC')::date - 29;
COMMIT;
