package br.dev.deolho.fundo.fundosnet;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.http.HttpClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PropriedadesFundosNet.class)
class ConfiguracaoFundosNet {

    @Bean
    ClienteFundosNet clienteFundosNet(PropriedadesFundosNet propriedades) {
        var http = HttpClient.newBuilder()
                .connectTimeout(propriedades.timeout())
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        return new ClienteFundosNet(propriedades, http, Tempo.SISTEMA);
    }
}
