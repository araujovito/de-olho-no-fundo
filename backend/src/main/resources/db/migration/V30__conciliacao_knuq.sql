ALTER TABLE conciliacao_fii_papel_versao DROP CONSTRAINT conciliacao_fii_papel_classes_validadas;
ALTER TABLE conciliacao_fii_papel_versao ADD CONSTRAINT conciliacao_fii_papel_classes_validadas
    CHECK (cnpj_classe IN ('16706958000132','35864448000138','42754362000118'));
