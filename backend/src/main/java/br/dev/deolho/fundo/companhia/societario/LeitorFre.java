package br.dev.deolho.fundo.companhia.societario;

import br.dev.deolho.fundo.companhia.Cnpj;
import br.dev.deolho.fundo.companhia.LinhasCsv;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lê os CSVs do FRE ({@code CIA_ABERTA/DOC/FRE}) já decodificados: o índice de entregas e as cinco tabelas da cadeia
 * societária ({@code participacao_sociedade}, {@code posicao_acionaria}, {@code capital_social},
 * {@code capital_social_classe_acao} e {@code distribuicao_capital}), só das companhias pedidas.
 *
 * <p>Dado pessoal: a posição acionária identifica pessoas físicas com nome e CPF. Aqui a pessoa física é reconhecida
 * na leitura ({@link TipoAcionista#classificar}) e entra só na soma do seu nível; nome, CPF, nacionalidade, UF e
 * representante legal não são copiados para nenhum objeto. O que está abaixo de uma pessoa física (a CVM pede a
 * composição de cada acionista) também não entra: é contado em {@link Leitura#linhasAbaixoDePessoaFisica()}.
 */
public final class LeitorFre {
    public static final List<String> TABELAS = List.of(
            "participacao_sociedade",
            "posicao_acionaria",
            "capital_social",
            "capital_social_classe_acao",
            "distribuicao_capital");

    static final List<String> COLUNAS_INDICE = List.of(
            "CNPJ_CIA", "DT_REFER", "VERSAO", "DENOM_CIA", "CD_CVM", "CATEG_DOC", "ID_DOC", "DT_RECEB", "LINK_DOC");
    static final List<String> CHAVE = List.of("CNPJ_Companhia", "Data_Referencia", "Versao", "ID_Documento");
    static final List<String> COLUNAS_PARTICIPACAO = List.of(
            "ID_Sociedade",
            "Razao_Social",
            "CNPJ",
            "Tipo_Sociedade",
            "Pais_Sede",
            "UF_Sede",
            "Municipio_Sede",
            "Participacao_Emissor",
            "Possui_Registro_CVM",
            "Codigo_CVM",
            "Data_Valor_Mercado",
            "Valor_Mercado",
            "Data_Valor_Contabil",
            "Valor_Contabil");
    static final List<String> COLUNAS_POSICAO = List.of(
            "ID_Acionista",
            "Acionista",
            "Tipo_Pessoa_Acionista",
            "CPF_CNPJ_Acionista",
            "ID_Acionista_Relacionado",
            "Quantidade_Acao_Ordinaria_Circulacao",
            "Percentual_Acao_Ordinaria_Circulacao",
            "Quantidade_Acao_Preferencial_Circulacao",
            "Percentual_Acao_Preferencial_Circulacao",
            "Quantidade_Total_Acoes_Circulacao",
            "Percentual_Total_Acoes_Circulacao",
            "Data_Composicao_Capital_Social",
            "Data_Ultima_Alteracao",
            "Acionista_Controlador",
            "Participante_Acordo_Acionistas");
    static final List<String> COLUNAS_CAPITAL = List.of(
            "ID_Capital_Social",
            "Tipo_Capital",
            "Data_Autorizacao_Aprovacao",
            "Valor_Capital",
            "Prazo_Integralizacao",
            "Quantidade_Acoes_Ordinarias",
            "Quantidade_Acoes_Preferenciais",
            "Quantidade_Total_Acoes");
    static final List<String> COLUNAS_CLASSE =
            List.of("ID_Capital_Social", "Tipo_Classe_Acao_Preferencial", "Quantidade_Acoes");
    static final List<String> COLUNAS_DISTRIBUICAO = List.of(
            "Quantidade_Acionistas_PF",
            "Quantidade_Acionistas_PJ",
            "Quantidade_Acionistas_Investidores_Institucionais",
            "Quantidade_Acoes_Ordinarias_Circulacao",
            "Percentual_Acoes_Ordinarias_Circulacao",
            "Quantidade_Acoes_Preferenciais_Circulacao",
            "Percentual_Acoes_Preferenciais_Circulacao",
            "Quantidade_Total_Acoes_Circulacao",
            "Percentual_Total_Acoes_Circulacao",
            "Data_Ultima_Assembleia");

    private LeitorFre() {}

    public static String indice(int ano) {
        return "fre_cia_aberta_" + ano + ".csv";
    }

    public static String arquivo(String tabela, int ano) {
        if (!TABELAS.contains(tabela)) throw new IllegalArgumentException("Tabela do FRE não usada: " + tabela);
        return "fre_cia_aberta_" + tabela + "_" + ano + ".csv";
    }

    /** O índice: todas as versões entregues pelas companhias pedidas. */
    public static List<EntregaFre> lerIndice(String arquivo, String texto, Set<String> cnpjs) {
        var entregas = new ArrayList<EntregaFre>();
        var porDocumento = new HashMap<Long, Integer>();
        LinhasCsv.percorrer(texto, arquivo, COLUNAS_INDICE, (n, c) -> {
            var cnpj = Cnpj.normalizar(c.get("CNPJ_CIA"));
            if (cnpj == null || !cnpjs.contains(cnpj)) return;
            try {
                var versao = Integer.parseInt(c.get("VERSAO"));
                var id = Long.parseLong(c.get("ID_DOC"));
                var link = c.get("LINK_DOC");
                if (versao < 1 || id < 1 || !link.matches("https?://.+"))
                    throw new IllegalArgumentException("versão, documento ou link inválidos");
                var anterior = porDocumento.put(id, n);
                if (anterior != null) throw new IllegalArgumentException("documento repetido da linha " + anterior);
                entregas.add(new EntregaFre(
                        cnpj,
                        LocalDate.parse(c.get("DT_REFER")),
                        versao,
                        c.get("DENOM_CIA"),
                        c.get("CD_CVM"),
                        c.get("CATEG_DOC"),
                        id,
                        LocalDate.parse(c.get("DT_RECEB")),
                        link,
                        arquivo,
                        n));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Linha " + n + " de " + arquivo + ": " + e.getMessage(), e);
            }
        });
        return List.copyOf(entregas);
    }

    /** O documento de uma linha de conteúdo: companhia, data de referência e versão, para conferir com o índice. */
    public record Chave(String cnpj, LocalDate dataReferencia, int versao) {}

    /**
     * O que foi lido das tabelas de conteúdo, por documento. Um documento com uma linha que a regra não aceita (tipo de
     * acionista desconhecido, por exemplo) fica em {@link #recusas()} e não é gravado; o resto do arquivo segue.
     */
    public static final class Leitura {
        private final Map<Long, Chave> chaves = new HashMap<>();
        private final Map<Long, String> recusas = new LinkedHashMap<>();
        private final List<ParticipacaoDeclarada> participacoes = new ArrayList<>();
        private final List<Bruta> posicoes = new ArrayList<>();
        private final List<CapitalSocial> capitais = new ArrayList<>();
        private final List<CapitalSocial.Classe> classes = new ArrayList<>();
        private final List<DistribuicaoCapital> distribuicoes = new ArrayList<>();
        private Map<Long, Integer> abaixoDePessoaFisica = Map.of();

        public Map<Long, Chave> chaves() {
            return Map.copyOf(chaves);
        }

        public Map<Long, String> recusas() {
            return Map.copyOf(recusas);
        }

        public List<ParticipacaoDeclarada> participacoes() {
            return List.copyOf(participacoes);
        }

        public List<CapitalSocial> capitais() {
            return List.copyOf(capitais);
        }

        public List<CapitalSocial.Classe> classes() {
            return List.copyOf(classes);
        }

        public List<DistribuicaoCapital> distribuicoes() {
            return List.copyOf(distribuicoes);
        }

        /** As linhas lidas antes da agregação; para os testes conferirem que pessoa física já chega sem nome. */
        List<Bruta> brutas() {
            return List.copyOf(posicoes);
        }

        /** Linhas que detalham a composição de uma pessoa física: não entram, só são contadas, por documento. */
        public Map<Long, Integer> linhasAbaixoDePessoaFisica() {
            posicoes();
            return abaixoDePessoaFisica;
        }

        /** A posição acionária já agregada: pessoas físicas somadas por acionista de cima. */
        public List<PosicaoAcionaria> posicoes() {
            var resultado = new ArrayList<PosicaoAcionaria>();
            var porDocumento = new LinkedHashMap<Long, List<Bruta>>();
            for (var b : posicoes)
                porDocumento
                        .computeIfAbsent(b.idDocumento(), k -> new ArrayList<>())
                        .add(b);
            var descartadas = new HashMap<Long, Integer>();
            for (var d : porDocumento.entrySet()) {
                var agregado = AgregacaoPessoasFisicas.agregar(d.getValue());
                descartadas.put(d.getKey(), agregado.descartadas());
                resultado.addAll(agregado.posicoes());
            }
            abaixoDePessoaFisica = Map.copyOf(descartadas);
            return List.copyOf(resultado);
        }

        private boolean aceitar(Chave chave, long id, String arquivo, int linha) {
            var anterior = chaves.putIfAbsent(id, chave);
            if (anterior != null && !anterior.equals(chave))
                recusar(
                        id,
                        "linha " + linha + " de " + arquivo + " traz o documento com outra companhia, data ou versão");
            return !recusas.containsKey(id);
        }

        void recusar(long id, String motivo) {
            recusas.putIfAbsent(id, motivo);
        }
    }

    /** Uma linha da posição acionária antes da agregação, já sem nome nem documento de pessoa física. */
    record Bruta(
            long idDocumento,
            long idAcionista,
            Long idPai,
            TipoAcionista tipo,
            String nome,
            String cnpj,
            BigDecimal quantidadeOrdinarias,
            BigDecimal percentualOrdinarias,
            BigDecimal quantidadePreferenciais,
            BigDecimal percentualPreferenciais,
            BigDecimal quantidadeTotal,
            BigDecimal percentualTotal,
            boolean controlador,
            boolean participanteAcordo,
            LocalDate dataComposicaoCapital,
            LocalDate dataUltimaAlteracao,
            String arquivo,
            int linha) {}

    private interface Linha {
        void ler(long idDocumento, int numero, LinhasCsv.Campos campos);
    }

    private static void percorrer(
            Leitura leitura, String arquivo, String texto, Set<String> cnpjs, List<String> colunas, Linha linha) {
        var obrigatorias = new ArrayList<>(CHAVE);
        obrigatorias.addAll(colunas);
        LinhasCsv.percorrer(texto, arquivo, obrigatorias, (n, c) -> {
            var cnpj = Cnpj.normalizar(c.get("CNPJ_Companhia"));
            if (cnpj == null || !cnpjs.contains(cnpj)) return;
            long id;
            Chave chave;
            try {
                id = Long.parseLong(c.get("ID_Documento"));
                chave = new Chave(cnpj, LocalDate.parse(c.get("Data_Referencia")), Integer.parseInt(c.get("Versao")));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Linha " + n + " de " + arquivo + ": documento inválido", e);
            }
            if (!leitura.aceitar(chave, id, arquivo, n)) return;
            try {
                linha.ler(id, n, c);
            } catch (NumberFormatException | java.time.format.DateTimeParseException e) {
                // sem o texto da exceção, que repete o valor lido (ver Numeros.ler)
                leitura.recusar(id, "linha " + n + " de " + arquivo + ": número ou data inválidos");
            } catch (IllegalArgumentException e) {
                leitura.recusar(id, "linha " + n + " de " + arquivo + ": " + e.getMessage());
            }
        });
    }

    public static void lerParticipacoes(Leitura leitura, String arquivo, String texto, Set<String> cnpjs) {
        percorrer(leitura, arquivo, texto, cnpjs, COLUNAS_PARTICIPACAO, (id, n, c) -> {
            var informado = c.get("CNPJ");
            var cnpj = informado.replaceAll("[^0-9]", "").length() == 14 ? Cnpj.normalizar(informado) : null;
            leitura.participacoes.add(new ParticipacaoDeclarada(
                    Cnpj.normalizar(c.get("CNPJ_Companhia")),
                    id,
                    Long.parseLong(c.get("ID_Sociedade")),
                    c.get("Razao_Social"),
                    cnpj,
                    cnpj == null ? vazioNulo(informado) : null,
                    vazioNulo(c.get("Tipo_Sociedade")),
                    vazioNulo(c.get("Pais_Sede")),
                    vazioNulo(c.get("UF_Sede")),
                    vazioNulo(c.get("Municipio_Sede")),
                    Numeros.ler(c.get("Participacao_Emissor")),
                    vazioNulo(c.get("Possui_Registro_CVM")),
                    vazioNulo(c.get("Codigo_CVM")),
                    data(c.get("Data_Valor_Mercado")),
                    Numeros.ler(c.get("Valor_Mercado")),
                    data(c.get("Data_Valor_Contabil")),
                    Numeros.ler(c.get("Valor_Contabil")),
                    arquivo,
                    n));
        });
    }

    public static void lerPosicoes(Leitura leitura, String arquivo, String texto, Set<String> cnpjs) {
        percorrer(leitura, arquivo, texto, cnpjs, COLUNAS_POSICAO, (id, n, c) -> {
            var documento = c.get("CPF_CNPJ_Acionista");
            var tipo = TipoAcionista.classificar(c.get("Tipo_Pessoa_Acionista"), documento, c.get("Acionista"));
            if (tipo == null) throw new IllegalArgumentException("tipo de acionista não reconhecido");
            var pf = tipo == TipoAcionista.PESSOAS_FISICAS;
            var digitos = documento.replaceAll("[^0-9]", "");
            leitura.posicoes.add(new Bruta(
                    id,
                    Long.parseLong(c.get("ID_Acionista")),
                    Numeros.inteiro(c.get("ID_Acionista_Relacionado")),
                    tipo,
                    pf ? null : c.get("Acionista"),
                    pf || digitos.length() != 14 ? null : Cnpj.normalizar(documento),
                    Numeros.ler(c.get("Quantidade_Acao_Ordinaria_Circulacao")),
                    Numeros.ler(c.get("Percentual_Acao_Ordinaria_Circulacao")),
                    Numeros.ler(c.get("Quantidade_Acao_Preferencial_Circulacao")),
                    Numeros.ler(c.get("Percentual_Acao_Preferencial_Circulacao")),
                    Numeros.ler(c.get("Quantidade_Total_Acoes_Circulacao")),
                    Numeros.ler(c.get("Percentual_Total_Acoes_Circulacao")),
                    c.get("Acionista_Controlador").equals("S"),
                    c.get("Participante_Acordo_Acionistas").equals("S"),
                    pf ? null : data(c.get("Data_Composicao_Capital_Social")),
                    pf ? null : data(c.get("Data_Ultima_Alteracao")),
                    arquivo,
                    n));
        });
    }

    public static void lerCapitais(Leitura leitura, String arquivo, String texto, Set<String> cnpjs) {
        percorrer(
                leitura,
                arquivo,
                texto,
                cnpjs,
                COLUNAS_CAPITAL,
                (id, n, c) -> leitura.capitais.add(new CapitalSocial(
                        id,
                        Long.parseLong(c.get("ID_Capital_Social")),
                        c.get("Tipo_Capital"),
                        data(c.get("Data_Autorizacao_Aprovacao")),
                        Numeros.ler(c.get("Valor_Capital")),
                        vazioNulo(c.get("Prazo_Integralizacao")),
                        Numeros.ler(c.get("Quantidade_Acoes_Ordinarias")),
                        Numeros.ler(c.get("Quantidade_Acoes_Preferenciais")),
                        Numeros.ler(c.get("Quantidade_Total_Acoes")),
                        arquivo,
                        n)));
    }

    public static void lerClasses(Leitura leitura, String arquivo, String texto, Set<String> cnpjs) {
        percorrer(
                leitura,
                arquivo,
                texto,
                cnpjs,
                COLUNAS_CLASSE,
                (id, n, c) -> leitura.classes.add(new CapitalSocial.Classe(
                        id,
                        Long.parseLong(c.get("ID_Capital_Social")),
                        c.get("Tipo_Classe_Acao_Preferencial"),
                        Numeros.ler(c.get("Quantidade_Acoes")),
                        arquivo,
                        n)));
    }

    public static void lerDistribuicoes(Leitura leitura, String arquivo, String texto, Set<String> cnpjs) {
        percorrer(
                leitura,
                arquivo,
                texto,
                cnpjs,
                COLUNAS_DISTRIBUICAO,
                (id, n, c) -> leitura.distribuicoes.add(new DistribuicaoCapital(
                        id,
                        Numeros.inteiro(c.get("Quantidade_Acionistas_PF")),
                        Numeros.inteiro(c.get("Quantidade_Acionistas_PJ")),
                        Numeros.inteiro(c.get("Quantidade_Acionistas_Investidores_Institucionais")),
                        Numeros.ler(c.get("Quantidade_Acoes_Ordinarias_Circulacao")),
                        Numeros.ler(c.get("Percentual_Acoes_Ordinarias_Circulacao")),
                        Numeros.ler(c.get("Quantidade_Acoes_Preferenciais_Circulacao")),
                        Numeros.ler(c.get("Percentual_Acoes_Preferenciais_Circulacao")),
                        Numeros.ler(c.get("Quantidade_Total_Acoes_Circulacao")),
                        Numeros.ler(c.get("Percentual_Total_Acoes_Circulacao")),
                        data(c.get("Data_Ultima_Assembleia")),
                        arquivo,
                        n)));
    }

    private static String vazioNulo(String s) {
        return s.isEmpty() ? null : s;
    }

    private static LocalDate data(String s) {
        return s.isEmpty() ? null : LocalDate.parse(s);
    }
}
