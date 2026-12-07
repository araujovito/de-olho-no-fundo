package br.dev.deolho.fundo.alerta;

import java.io.IOException;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

/** Lê a lista de acompanhamento na subida: um arquivo inválido impede a aplicação de subir, em vez de vigiar nada. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ConfiguracaoAlertas.Propriedades.class)
class ConfiguracaoAlertas {

    /**
     * @param lista            o arquivo da lista; o padrão é o versionado junto do código
     * @param limiteDownloads  documentos baixados por execução, no máximo. O que passar disso fica para a execução
     *                         seguinte (a fila vai do id mais antigo ao mais novo), para que uma lista grande não vire
     *                         uma rajada de downloads no Fundos.NET
     */
    @ConfigurationProperties("alertas")
    record Propriedades(
            @DefaultValue("classpath:alertas/acompanhamento.json") Resource lista,
            @DefaultValue("40") int limiteDownloads) {
        Propriedades {
            if (limiteDownloads < 0) throw new IllegalArgumentException("alertas.limite-downloads negativo");
        }
    }

    @Bean
    ListaDeAcompanhamento listaDeAcompanhamento(Propriedades propriedades) throws IOException {
        try (var entrada = propriedades.lista().getInputStream()) {
            return ListaDeAcompanhamento.ler(entrada);
        }
    }
}
