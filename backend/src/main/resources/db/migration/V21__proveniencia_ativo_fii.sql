-- Derivados da linha original, não alteram hashes nem presumem código de posições antigas.
ALTER TABLE ativo_trimestral_fii
    ADD COLUMN codigo_titulo text,
    ADD COLUMN registro_csv integer CHECK (registro_csv >= 2);
