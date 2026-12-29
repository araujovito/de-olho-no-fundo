import com.sun.tools.attach.VirtualMachine;
import java.lang.management.ManagementFactory;
import java.lang.management.RuntimeMXBean;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.management.ObjectName;
import javax.management.remote.JMXConnectorFactory;
import javax.management.remote.JMXServiceURL;

/** Cliente de diagnóstico local: PID explicitamente selecionado, sem URL de conexão fornecida pelo usuário. */
class LerMetricasJmx {
    private static final Set<String> FAMILIAS = Set.of(
            "fundos-papel",
            "fundos-rura",
            "credito",
            "devedores",
            "companhias",
            "fatores",
            "comparador",
            "alertas",
            "operacao",
            "outras");
    private static final Set<String> RESULTADOS =
            Set.of("2xx", "3xx", "4xx", "429", "5xx", "503", "sobrecarga", "outro");

    public static void main(String[] args) {
        if (args.length != 1 || !args[0].matches("[1-9][0-9]{0,9}")) {
            System.err.println("Informe o PID local da JVM.");
            System.exit(2);
        }
        try {
            var maquina = VirtualMachine.attach(args[0]);
            String endereco;
            try {
                endereco = maquina.startLocalManagementAgent();
            } finally {
                maquina.detach();
            }
            // Conecta somente ao agente de gestão LOCAL, iniciado pelo Attach API da JVM selecionada.
            try (var conector = JMXConnectorFactory.connect(new JMXServiceURL(endereco))) {
                var servidor = conector.getMBeanServerConnection();
                var runtime = ManagementFactory.newPlatformMXBeanProxy(
                        servidor, ManagementFactory.RUNTIME_MXBEAN_NAME, RuntimeMXBean.class);
                var nome = new ObjectName("org.springframework.boot:type=Endpoint,name=Metricasoperacionais");
                var resposta = servidor.invoke(nome, "ler", new Object[0], new String[0]);
                System.out.print(serializar(resposta, runtime.getStartTime()));
            }
        } catch (Exception e) {
            // Não imprime mensagens de exceções: podem conter endereço JMX ou detalhes do ambiente.
            System.err.println("Falha de leitura JMX local; confira PID, permissão e perfil metricas-locais.");
            System.exit(1);
        }
    }

    static String serializar(Object resposta, long inicio) {
        if (!(resposta instanceof List<?> linhas) || linhas.size() > 80)
            throw new IllegalStateException("Resposta de métricas inválida");
        var texto = new StringBuilder().append("V1\t").append(inicio).append('\n');
        for (Object linha : linhas) {
            if (!(linha instanceof Map<?, ?> valores)) throw new IllegalStateException("Série inválida");
            Object familia = valores.get("familia"), resultado = valores.get("resultado");
            if (!FAMILIAS.contains(familia) || !RESULTADOS.contains(resultado))
                throw new IllegalStateException("Etiqueta não autorizada");
            long contagem = inteiro(valores.get("contagem"));
            double total = decimal(valores.get("totalMs")), maximo = decimal(valores.get("maxMs"));
            texto.append(familia)
                    .append('\t')
                    .append(resultado)
                    .append('\t')
                    .append(contagem)
                    .append('\t')
                    .append(total)
                    .append('\t')
                    .append(maximo)
                    .append('\n');
        }
        return texto.toString();
    }

    private static long inteiro(Object valor) {
        if (!(valor instanceof Long || valor instanceof Integer) || ((Number) valor).longValue() < 0)
            throw new IllegalStateException("Contagem inválida");
        return ((Number) valor).longValue();
    }

    private static double decimal(Object valor) {
        if (!(valor instanceof Number n) || !Double.isFinite(n.doubleValue()) || n.doubleValue() < 0)
            throw new IllegalStateException("Duração inválida");
        return n.doubleValue();
    }
}
