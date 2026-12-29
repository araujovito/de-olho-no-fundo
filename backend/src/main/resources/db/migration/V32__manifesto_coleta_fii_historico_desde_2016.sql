ALTER TABLE manifesto_coleta_fii DROP CONSTRAINT manifesto_coleta_fii_ano_check;
ALTER TABLE manifesto_coleta_fii ADD CONSTRAINT manifesto_coleta_fii_ano_check CHECK (ano >= 2016);
