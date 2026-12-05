package br.dev.deolho.fundo.fundosnet;

import java.time.YearMonth;

/** Um documento já guardado no banco, com o arquivo original, pronto para um {@link ProcessadorDocumento}. */
public record DocumentoGuardado(long id, String cnpjFundo, String tipo, YearMonth competencia, Formato formato,
                                byte[] conteudo, String sha256) {
}
