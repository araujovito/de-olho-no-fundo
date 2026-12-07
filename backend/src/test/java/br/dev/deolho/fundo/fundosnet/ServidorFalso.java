package br.dev.deolho.fundo.fundosnet;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;

/**
 * Um Fundos.NET de mentira, com o servidor HTTP do próprio JDK: responde o que o teste mandar e registra cada
 * pedido (endereço e cabeçalhos) para o teste conferir o que o cliente enviou.
 */
public final class ServidorFalso implements AutoCloseable {
    public record Resposta(int status, byte[] corpo, long atrasoMs) {
        public static Resposta ok(String corpo) {
            return new Resposta(200, corpo.getBytes(StandardCharsets.UTF_8), 0);
        }

        public static Resposta ok(byte[] corpo) {
            return new Resposta(200, corpo, 0);
        }

        public static Resposta status(int status) {
            return new Resposta(status, ("erro " + status).getBytes(StandardCharsets.UTF_8), 0);
        }
    }

    public record Pedido(URI uri, Map<String, List<String>> cabecalhos) {
        String cabecalho(String nome) {
            return cabecalhos.entrySet().stream()
                    .filter(e -> e.getKey().equalsIgnoreCase(nome))
                    .map(e -> e.getValue().getFirst())
                    .findFirst()
                    .orElse(null);
        }

        public String parametro(String nome) {
            for (var par : uri.getRawQuery().split("&")) {
                var partes = par.split("=", 2);
                if (partes[0].equals(nome)) return partes.length > 1 ? partes[1] : "";
            }
            return null;
        }
    }

    private final HttpServer servidor;
    private final ExecutorService executor = Executors.newCachedThreadPool();
    public final List<Pedido> pedidos = new CopyOnWriteArrayList<>();

    public ServidorFalso(Function<Pedido, Resposta> responder) {
        try {
            servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        servidor.createContext("/fnet/publico/", troca -> {
            var pedido = new Pedido(troca.getRequestURI(), Map.copyOf(troca.getRequestHeaders()));
            pedidos.add(pedido);
            var resposta = responder.apply(pedido);
            try {
                if (resposta.atrasoMs() > 0) Thread.sleep(resposta.atrasoMs());
                troca.sendResponseHeaders(
                        resposta.status(), resposta.corpo().length == 0 ? -1 : resposta.corpo().length);
                if (resposta.corpo().length > 0) troca.getResponseBody().write(resposta.corpo());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (IOException e) {
                // o cliente pode ter desistido (tempo esgotado, limite de tamanho)
            } finally {
                troca.close();
            }
        });
        servidor.setExecutor(executor);
        servidor.start();
    }

    public URI base() {
        return URI.create("http://127.0.0.1:" + servidor.getAddress().getPort() + "/fnet");
    }

    public long pedidosA(String rota) {
        return pedidos.stream().filter(p -> p.uri().getPath().endsWith(rota)).count();
    }

    @Override
    public void close() {
        servidor.stop(0);
        executor.shutdownNow();
    }
}
