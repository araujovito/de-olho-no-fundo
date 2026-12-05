package br.dev.deolho.fundo.fundosnet;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

import java.net.URI;
import java.time.Duration;

/**
 * Ritmo e limites do coletor (prefixo {@code fundosnet.}). Os padrões seguem as decisões de
 * {@code docs/fontes.md}: o Fundos.NET é o site de um terceiro, sem API documentada, e a coleta deve ter o
 * ritmo de uma pessoa navegando, não de um robô.
 *
 * @param base             raiz das rotas públicas
 * @param intervaloMinimo  tempo mínimo entre o fim de uma chamada e o início da seguinte
 * @param tentativas       total de tentativas por chamada (a primeira incluída) em erro 5xx, 429 ou rede
 * @param esperaInicial    espera antes da 2ª tentativa; dobra a cada nova tentativa
 * @param tamanhoPagina    itens por página da listagem. Em 04/12/2026, {@code l=400} devolveu HTTP 200 com
 *                         corpo vazio, e {@code l=100} funcionou: o limite fica em 100
 * @param timeout          tempo máximo de uma chamada
 * @param limiteResposta   tamanho máximo de uma resposta; os maiores relatórios gerenciais têm ~1 MB
 */
@ConfigurationProperties("fundosnet")
public record PropriedadesFundosNet(
        @DefaultValue("https://fnet.bmfbovespa.com.br/fnet") URI base,
        @DefaultValue("1500ms") Duration intervaloMinimo,
        @DefaultValue("4") int tentativas,
        @DefaultValue("2s") Duration esperaInicial,
        @DefaultValue("100") int tamanhoPagina,
        @DefaultValue("60s") Duration timeout,
        @DefaultValue("20MB") DataSize limiteResposta) {

    public PropriedadesFundosNet {
        if (tentativas < 1) throw new IllegalArgumentException("fundosnet.tentativas deve ser ao menos 1");
        if (tamanhoPagina < 1 || tamanhoPagina > 100)
            throw new IllegalArgumentException("fundosnet.tamanho-pagina deve ficar entre 1 e 100");
        if (intervaloMinimo.isNegative() || esperaInicial.isNegative() || !timeout.isPositive())
            throw new IllegalArgumentException("durações do coletor inválidas");
        if (limiteResposta.toBytes() < 1 || limiteResposta.toBytes() > Integer.MAX_VALUE - 8)
            throw new IllegalArgumentException("fundosnet.limite-resposta fora do intervalo");
    }
}
