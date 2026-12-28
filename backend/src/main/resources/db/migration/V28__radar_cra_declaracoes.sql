-- Os universos CRI e CRA são independentes, inclusive quando compartilham emissora ou competência.
-- LIKE copia a estrutura e suas restrições locais. As referências são declaradas para o universo CRA.
CREATE TABLE radar_cra_lote (LIKE radar_cri_lote INCLUDING ALL);
CREATE TABLE radar_cra_emissao (LIKE radar_cri_emissao INCLUDING ALL);
ALTER TABLE radar_cra_emissao ADD FOREIGN KEY (competencia) REFERENCES radar_cra_lote;
CREATE TABLE radar_cra_classe (LIKE radar_cri_classe INCLUDING ALL);
ALTER TABLE radar_cra_classe ADD FOREIGN KEY (competencia, cnpj_emissora, certificado) REFERENCES radar_cra_emissao;
