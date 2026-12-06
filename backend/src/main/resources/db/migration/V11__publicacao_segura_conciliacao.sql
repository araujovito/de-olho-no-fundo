-- Totais e vínculos antigos não registram se a CDA tinha posição confidencial.
-- Preservar para auditoria, mas só publicar resultados reprocessados pelo novo código.
alter table conciliacao_versao add column apto_publicacao boolean not null default false;
alter table rastreabilidade_trimestral add column apto_publicacao boolean not null default false;
-- O V9 valida a origem da exposição genérica, não o segundo cruzamento dos investidos
-- feito pelo V10. Invalidar toda versão antiga do cruzamento, inclusive as indiretas.
alter table lookthrough_devedor_versao add column apto_publicacao boolean not null default false;
