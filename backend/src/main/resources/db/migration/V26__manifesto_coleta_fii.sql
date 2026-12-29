create table manifesto_coleta_fii (
    id bigint generated always as identity primary key,
    ticker text not null,
    cnpj_classe text not null check (cnpj_classe ~ '^[0-9]{14}$'),
    ano integer not null check (ano >= 2021),
    iniciado_em timestamptz not null,
    resultado text not null check (resultado in ('APLICADA', 'CLASSE_AUSENTE', 'FALHA_COLETA',
                                                 'FALHA_LEITURA', 'PAR_INCOMPLETO', 'FALHA_GRAVACAO')),
    detalhe jsonb not null check (jsonb_typeof(detalhe) = 'object')
);

create index manifesto_coleta_fii_classe_ano on manifesto_coleta_fii (cnpj_classe, ano, id desc);
