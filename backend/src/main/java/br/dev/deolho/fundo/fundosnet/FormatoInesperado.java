package br.dev.deolho.fundo.fundosnet;

import java.io.IOException;

/**
 * O Fundos.NET respondeu, mas não no formato conhecido: JSON sem a lista, campo obrigatório ausente, arquivo
 * que não é PDF nem XML. As rotas usadas não são API documentada e podem mudar sem aviso; quando mudam, a
 * coleta para com o motivo, em vez de seguir com uma lista vazia que pareceria "o fundo não tem documentos".
 */
public class FormatoInesperado extends IOException {
    public FormatoInesperado(String mensagem) {
        super(mensagem);
    }

    public FormatoInesperado(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
