-- Documento que o PDFBox não consegue ler (docs/alertas.md, "Ritmo e falhas").
--
-- Antes, um PDF que derrubava a leitura não era gravado e voltava a ser baixado a cada execução, gastando um dos
-- downloads do limite e uma chamada ao Fundos.NET para dar o mesmo erro. A leitura do mesmo arquivo dá sempre o
-- mesmo resultado, então a falha fica registrada na própria linha do documento (a tabela da V16), com o motivo, e
-- o documento não é baixado de novo.
--
-- Por que alterar alerta_documento em vez de criar outra tabela: o documento ilegível tem os mesmos metadados
-- (origem, versão, status atualizado a cada listagem, sha256 e tamanho do arquivo baixado) e o mesmo id; numa tabela
-- à parte, metadados e atualização de status ficariam duplicados. A V16 não é editada porque já foi aplicada.
--
-- Por que não guardar texto vazio: texto '' quer dizer "documento lido, sem texto", e a verificação gravaria "código
-- não citado" para cada código, uma afirmação que ninguém fez. Com texto nulo nenhuma verificação é gravada: o
-- código continua sem cobertura nesse documento, que é o que de fato aconteceu.
--
-- Para tentar de novo (biblioteca atualizada, por exemplo): apagar a linha do documento com texto nulo.
ALTER TABLE alerta_documento ALTER COLUMN texto DROP NOT NULL;
ALTER TABLE alerta_documento ADD COLUMN falha_na_leitura text
    CHECK (falha_na_leitura IS NULL OR (btrim(falha_na_leitura) <> '' AND char_length(falha_na_leitura) <= 500));
-- exatamente um dos dois: o texto lido ou o motivo de não ter lido
ALTER TABLE alerta_documento ADD CONSTRAINT alerta_documento_texto_ou_falha
    CHECK ((texto IS NULL) <> (falha_na_leitura IS NULL));
