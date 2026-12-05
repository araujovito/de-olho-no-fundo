package br.dev.deolho.fundo.fundosnet;

import java.net.URI;
import java.time.Instant;

/** O arquivo de um documento, como o Fundos.NET o entregou, com o hash calculado na coleta. */
public record ArquivoBaixado(long id, URI fonte, byte[] conteudo, Formato formato, String sha256, Instant coletadoEm) {
}
