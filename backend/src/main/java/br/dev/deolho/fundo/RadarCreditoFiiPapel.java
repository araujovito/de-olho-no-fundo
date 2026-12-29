package br.dev.deolho.fundo;

import br.dev.deolho.fundo.InformeCriCvm.Tipo;
import br.dev.deolho.fundo.carteira.CodigoDoTitulo;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Radar documental, não classificação de solvência nem recomendação de investimento. */
@Service
class RadarCreditoFiiPapel {
    private final JdbcTemplate banco;
    private final ConciliacaoMxrf11 conciliacaoMxrf;

    RadarCreditoFiiPapel(JdbcTemplate banco, ConciliacaoMxrf11 conciliacaoMxrf) {
        this.banco = banco;
        this.conciliacaoMxrf = conciliacaoMxrf;
    }

    enum Vinculo {
        CONFIRMADO_CODIGO_CHAVE,
        SEM_CODIGO_DIRETO,
        SEM_LOTE_CRI,
        SEM_REGISTRO_CRI,
        SEM_LOTE_CRA,
        SEM_REGISTRO_CRA,
        CODIGO_AMBIGUO,
        IDENTIDADE_DIVERGENTE,
        FONTE_CONTESTADA
    }

    enum EstadoLastro {
        SINAL_DECLARADO,
        SEM_SINAL_NOS_CAMPOS,
        NAO_VERIFICADO,
        NAO_VERIFICADO_DIVERGENCIA
    }

    enum EstadoClasse {
        ADIMPLENTE_DECLARADO,
        EM_ATRASO_DECLARADO,
        NAO_VERIFICADO
    }

    enum EstadoFundo {
        NAO_VERIFICADO
    }

    record FonteFii(
            LocalDate dataReferencia,
            int versao,
            LocalDate dataEntrega,
            String fonteUrl,
            String arquivosCsv,
            String arquivoSha256,
            OffsetDateTime coletadoEm) {}

    record FonteMensal(
            LocalDate competencia,
            String fonteUrl,
            String arquivoSha256,
            OffsetDateTime coletadoEm,
            int emissoes,
            int classes,
            List<String> arquivosCsv) {}

    record Classe(EstadoClasse estado, String situacaoDeclarada, String classe, String codigoIsin, int registroCsv) {}

    record Lastro(
            EstadoLastro estado,
            BigDecimal creditos,
            BigDecimal creditosAVencerSemAtraso,
            BigDecimal creditosAVencerComAtraso,
            BigDecimal creditosVencidos,
            BigDecimal reducaoValorRecuperacao,
            BigDecimal parcelasAtraso,
            BigDecimal naoPagos,
            Integer registroAtivoPassivo,
            Integer registroCreditos) {}

    record Evidencia(
            String cnpjEmissora,
            String certificado,
            String emissao,
            String serie,
            int versao,
            LocalDate dataEntrega,
            int registroGeral,
            Classe classe,
            Lastro lastro) {}

    record Posicao(
            int ordem,
            Integer registroCsv,
            String codigo,
            String tipo,
            String emissor,
            String cnpjEmissor,
            String emissao,
            String serie,
            BigDecimal valorFii,
            Vinculo vinculo,
            Tipo tipoInforme,
            Evidencia evidencia,
            ConciliacaoMxrf11.CodigoRevisado conciliacaoRevisada) {}

    record Cobertura(
            int posicoesCriCra,
            int posicoesLigadas,
            BigDecimal valorCriCra,
            BigDecimal valorLigado,
            BigDecimal fracaoValorLigado) {}

    record Filtro(String codigo, Vinculo vinculo, EstadoClasse estadoClasse, EstadoLastro estadoLastro) {
        Filtro {
            if (codigo != null && !CodigoDoTitulo.valido(codigo))
                throw new IllegalArgumentException("Código de título inválido");
        }

        boolean ativo() {
            return codigo != null || vinculo != null || estadoClasse != null || estadoLastro != null;
        }

        boolean aceita(Posicao p) {
            return (codigo == null || codigo.equals(p.codigo()))
                    && (vinculo == null || vinculo == p.vinculo())
                    && (estadoClasse == null
                            || (p.evidencia() != null
                                    && estadoClasse == p.evidencia().classe().estado()))
                    && (estadoLastro == null
                            || (p.evidencia() != null
                                    && estadoLastro == p.evidencia().lastro().estado()));
        }
    }

    record Paginacao(
            int pagina,
            int tamanhoPagina,
            int totalPaginas,
            int totalPosicoes,
            Cobertura coberturaFiltrada,
            Filtro filtro) {
        static final int TAMANHO_PADRAO = 50;
        static final int TAMANHO_MAXIMO = 100;

        static void validar(int pagina, int tamanho) {
            if (pagina < 1 || tamanho < 1 || tamanho > TAMANHO_MAXIMO)
                throw new IllegalArgumentException("Página deve ser positiva e tamanhoPagina deve estar entre 1 e 100");
        }
    }

    record Radar(
            String ticker,
            String cnpjClasse,
            LocalDate dataReferenciaSolicitada,
            FonteFii fonteFii,
            FonteMensal fonteCri,
            FonteMensal fonteCra,
            EstadoFundo situacaoFundo,
            Cobertura cobertura,
            List<Posicao> posicoes,
            List<String> lacunas,
            String aviso,
            Paginacao paginacao) {
        Radar recortar(Filtro filtro, Integer pagina, Integer tamanhoPagina) {
            if (!filtro.ativo() && pagina == null && tamanhoPagina == null) return this;
            int numero = pagina == null ? 1 : pagina;
            int tamanho = tamanhoPagina == null ? Paginacao.TAMANHO_PADRAO : tamanhoPagina;
            Paginacao.validar(numero, tamanho);
            var filtradas = posicoes.stream().filter(filtro::aceita).toList();
            int inicio = (int) Math.min(filtradas.size(), (numero - 1L) * tamanho);
            int fim = inicio + Math.min(tamanho, filtradas.size() - inicio);
            int totalPaginas = Math.ceilDiv(filtradas.size(), tamanho);
            var metadados = new Paginacao(
                    numero,
                    tamanho,
                    totalPaginas,
                    filtradas.size(),
                    cobertura == null ? null : RadarCreditoFiiPapel.cobertura(filtradas),
                    filtro);
            return new Radar(
                    ticker,
                    cnpjClasse,
                    dataReferenciaSolicitada,
                    fonteFii,
                    fonteCri,
                    fonteCra,
                    situacaoFundo,
                    cobertura,
                    filtradas.subList(inicio, fim),
                    lacunas,
                    aviso,
                    metadados);
        }
    }

    static final String AVISO =
            "A posição do fundo é trimestral; a declaração da securitizadora é do mesmo mês. Vínculo"
                    + " documental exige código direto ou conciliação revisada e chave confirmada. Classe e"
                    + " lastro têm escopos distintos. Valores do lastro não são exposição, atraso, pagamento"
                    + " ou perda do fundo. Sem sinal não significa ausência de risco.";

    record Ativo(
            int ordem,
            Integer registro,
            String codigo,
            String tipo,
            String emissor,
            String cnpj,
            String emissao,
            String serie,
            BigDecimal valor) {}

    record Registro(String codigo, Evidencia evidencia) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<Radar> consultar(String ticker, LocalDate referencia) {
        String t = ticker == null ? "" : ticker.toUpperCase(Locale.ROOT);
        String cnpj = InformesFiiPapel.CLASSES.get(t);
        if (cnpj == null) return Optional.empty();
        var parametros = new ArrayList<Object>();
        parametros.add(cnpj);
        String filtro = "";
        if (referencia != null) {
            filtro = " and data_referencia=?";
            parametros.add(referencia);
        }
        FonteFii fii = banco
                .query(
                        """
                select data_referencia,versao,data_entrega,fonte_url,arquivos_csv,arquivo_sha256,coletado_em
                from informe_trimestral_fii where cnpj_classe=?
                """
                                + filtro + " order by data_referencia desc,versao desc limit 1",
                        (rs, i) -> new FonteFii(
                                data(rs, "data_referencia"),
                                rs.getInt("versao"),
                                data(rs, "data_entrega"),
                                rs.getString("fonte_url"),
                                rs.getString("arquivos_csv"),
                                rs.getString("arquivo_sha256"),
                                hora(rs, "coletado_em")),
                        parametros.toArray())
                .stream()
                .findFirst()
                .orElse(null);
        var lacunas = new ArrayList<String>();
        if (fii == null) {
            lacunas.add("SEM_INFORME_TRIMESTRAL_NA_REFERENCIA");
            return Optional.of(new Radar(
                    t,
                    cnpj,
                    referencia,
                    null,
                    null,
                    null,
                    EstadoFundo.NAO_VERIFICADO,
                    null,
                    List.of(),
                    List.copyOf(lacunas),
                    AVISO,
                    null));
        }
        LocalDate mes = fii.dataReferencia().withDayOfMonth(1);
        FonteMensal cri = fonteMensal(Tipo.CRI, mes);
        FonteMensal cra = fonteMensal(Tipo.CRA, mes);
        if (cri == null) lacunas.add("SEM_LOTE_CRI_MES_CORRESPONDENTE");
        // Mesmo sem substituir a fonte arquivada, a observação de conflito suspende o vínculo.
        // Uma data posterior só invalida a consulta à última carteira; histórico explícito conserva sua
        // data.
        boolean fiiContestada = VigenciaInformeFii.evidenciaDivergente(
                banco, cnpj, fii.dataReferencia(), fii.versao(), referencia == null);
        boolean criContestada =
                VigenciaSecuritizacao.situacao(banco, Tipo.CRI, mes).bloqueada();
        boolean craContestada =
                VigenciaSecuritizacao.situacao(banco, Tipo.CRA, mes).bloqueada();
        if (fiiContestada) lacunas.add("FONTE_TRIMESTRAL_CONTESTADA");
        if (criContestada) lacunas.add("FONTE_CRI_CONTESTADA");
        if (craContestada) lacunas.add("FONTE_CRA_CONTESTADA");
        var ativos = banco.query(
                """
                select ordem,registro_csv,codigo_titulo,tipo,emissor,cnpj_emissor,emissao,serie,valor
                from ativo_trimestral_fii where cnpj_classe=? and data_referencia=? and versao=?
                and upper(tipo) in ('CRI','CRA','CRI/CRA') order by ordem
                """,
                (rs, i) -> new Ativo(
                        rs.getInt("ordem"),
                        rs.getObject("registro_csv", Integer.class),
                        rs.getString("codigo_titulo"),
                        rs.getString("tipo"),
                        rs.getString("emissor"),
                        rs.getString("cnpj_emissor"),
                        rs.getString("emissao"),
                        rs.getString("serie"),
                        rs.getBigDecimal("valor")),
                cnpj,
                fii.dataReferencia(),
                fii.versao());
        Map<Integer, ConciliacaoMxrf11.CodigoRevisado> revisados =
                "MXRF11".equals(t) && !fiiContestada && !criContestada
                        ? conciliacaoMxrf.codigosParaRadar(fii.dataReferencia(), fii.versao(), fii.arquivoSha256())
                        : Map.of();
        var registrosCri = fiiContestada || criContestada
                ? Map.<String, List<Registro>>of()
                : registros(Tipo.CRI, mes, cri, ativos, revisados);
        var registrosCra = fiiContestada || craContestada
                ? Map.<String, List<Registro>>of()
                : registros(Tipo.CRA, mes, cra, ativos, Map.of());
        var posicoes = ativos.stream()
                .map(a -> {
                    var codigo = codigoDireto(a);
                    var tipo = tipoCodigo(codigo);
                    if (fiiContestada
                            || tipo == Tipo.CRI && criContestada
                            || tipo == Tipo.CRA && craContestada
                            || codigo == null && "MXRF11".equals(t) && criContestada) return fonteContestada(a);
                    var revisado = revisado(a, revisados);
                    return tipo == Tipo.CRA
                            ? associar(a, Tipo.CRA, cra != null, registrosCra)
                            : associar(a, Tipo.CRI, cri != null, registrosCri, revisado);
                })
                .toList();
        if (cra == null
                && ativos.stream()
                        .anyMatch(a -> "CRA".equalsIgnoreCase(a.tipo()) || tipoCodigo(codigoDireto(a)) == Tipo.CRA))
            lacunas.add("SEM_LOTE_CRA_MES_CORRESPONDENTE");
        if (ativos.isEmpty()) lacunas.add("SEM_POSICOES_CRI_CRA_NO_INFORME");
        if (posicoes.stream().anyMatch(p -> p.vinculo() != Vinculo.CONFIRMADO_CODIGO_CHAVE))
            lacunas.add("POSICOES_SEM_VINCULO_CONFIRMADO");
        if (posicoes.stream()
                .anyMatch(p -> p.evidencia() != null
                        && (p.evidencia().classe().estado() == EstadoClasse.NAO_VERIFICADO
                                || p.evidencia().lastro().estado() == EstadoLastro.NAO_VERIFICADO
                                || p.evidencia().lastro().estado() == EstadoLastro.NAO_VERIFICADO_DIVERGENCIA)))
            lacunas.add("DECLARACOES_COM_DADOS_LIMITADOS_OU_DIVERGENTES");
        return Optional.of(new Radar(
                t,
                cnpj,
                referencia,
                fii,
                cri,
                cra,
                EstadoFundo.NAO_VERIFICADO,
                cobertura(posicoes),
                posicoes,
                List.copyOf(lacunas),
                fiiContestada || criContestada || craContestada
                        ? AVISO
                                + " Fontes contestadas: posições e origem arquivadas são históricas. Não provam"
                                + " exposição atual nem ausência de risco."
                        : AVISO,
                null));
    }

    private static Posicao fonteContestada(Ativo a) {
        // Retém apenas o código literal do informe; jamais a atribuição pela conciliação revisada.
        return new Posicao(
                a.ordem(),
                a.registro(),
                codigoDireto(a),
                a.tipo(),
                a.emissor(),
                a.cnpj(),
                a.emissao(),
                a.serie(),
                a.valor(),
                Vinculo.FONTE_CONTESTADA,
                null,
                null,
                null);
    }

    private FonteMensal fonteMensal(Tipo tipo, LocalDate mes) {
        return banco
                .query(
                        """
                select competencia,fonte_url,arquivo_sha256,coletado_em,emissoes,classes
                from %s where competencia=?
                """
                                .formatted(tipo.tabela("lote")),
                        (rs, i) -> new FonteMensal(
                                data(rs, "competencia"),
                                rs.getString("fonte_url"),
                                rs.getString("arquivo_sha256"),
                                hora(rs, "coletado_em"),
                                rs.getInt("emissoes"),
                                rs.getInt("classes"),
                                tipo.arquivosCsv(mes.getYear())),
                        mes)
                .stream()
                .findFirst()
                .orElse(null);
    }

    private Map<String, List<Registro>> registros(
            Tipo tipo,
            LocalDate mes,
            FonteMensal fonte,
            List<Ativo> ativos,
            Map<Integer, ConciliacaoMxrf11.CodigoRevisado> revisados) {
        if (fonte == null) return Map.of();
        var codigos = ativos.stream()
                .map(a -> {
                    var revisado = revisado(a, revisados);
                    return revisado == null ? codigoDireto(a) : revisado.codigo();
                })
                .filter(codigo -> tipoCodigo(codigo) == tipo)
                .distinct()
                .toArray(String[]::new);
        if (codigos.length == 0) return Map.of();
        return banco
                .query(
                        """
                select c.codigo_cetip,c.codigo_isin,c.serie,c.classe,c.situacao,c.registro_classe,e.*
                from %s c join %s e using(competencia,cnpj_emissora,certificado)
                where c.competencia=? and c.codigo_cetip=any(?)
                """
                                .formatted(tipo.tabela("classe"), tipo.tabela("emissao")),
                        (rs, i) -> registro(rs),
                        mes,
                        codigos)
                .stream()
                .collect(Collectors.groupingBy(Registro::codigo));
    }

    private static Tipo tipoCodigo(String codigo) {
        if (codigo == null) return null;
        return codigo.startsWith("CRA") ? Tipo.CRA : Tipo.CRI;
    }

    private static String codigoDireto(Ativo a) {
        return a.codigo() != null
                        && a.registro() != null
                        && CodigoDoTitulo.extrair(a.emissor())
                                .filter(a.codigo()::equals)
                                .isPresent()
                ? a.codigo()
                : null;
    }

    private static ConciliacaoMxrf11.CodigoRevisado revisado(
            Ativo a, Map<Integer, ConciliacaoMxrf11.CodigoRevisado> revisados) {
        return a.codigo() == null && a.registro() != null ? revisados.get(a.registro()) : null;
    }

    static Posicao associar(Ativo a, Tipo tipo, boolean lote, Map<String, List<Registro>> registros) {
        return associar(a, tipo, lote, registros, null);
    }

    private static Posicao associar(
            Ativo a,
            Tipo tipo,
            boolean lote,
            Map<String, List<Registro>> registros,
            ConciliacaoMxrf11.CodigoRevisado revisado) {
        var codigo = revisado == null ? codigoDireto(a) : revisado.codigo();
        Vinculo v;
        Evidencia evidencia = null;
        if (codigo == null) v = Vinculo.SEM_CODIGO_DIRETO;
        else if (tipoCodigo(codigo) != tipo
                || (!"CRI/CRA".equalsIgnoreCase(a.tipo()) && !tipo.name().equalsIgnoreCase(a.tipo())))
            v = Vinculo.IDENTIDADE_DIVERGENTE;
        else if (!lote) v = tipo == Tipo.CRA ? Vinculo.SEM_LOTE_CRA : Vinculo.SEM_LOTE_CRI;
        else {
            var lista = registros.getOrDefault(codigo, List.of());
            if (lista.isEmpty()) v = tipo == Tipo.CRA ? Vinculo.SEM_REGISTRO_CRA : Vinculo.SEM_REGISTRO_CRI;
            else if (lista.size() != 1) v = Vinculo.CODIGO_AMBIGUO;
            else {
                var e = lista.getFirst().evidencia();
                if (a.cnpj() == null
                        || !a.cnpj().equals(e.cnpjEmissora())
                        || !numeroIgual(a.emissao(), e.emissao())
                        || !numeroIgual(a.serie(), e.serie())
                        || revisado != null
                                && !revisado.registrosClasseCri()
                                        .contains(e.classe().registroCsv())) v = Vinculo.IDENTIDADE_DIVERGENTE;
                else {
                    v = Vinculo.CONFIRMADO_CODIGO_CHAVE;
                    evidencia = e;
                }
            }
        }
        return new Posicao(
                a.ordem(),
                a.registro(),
                revisado != null && evidencia == null ? null : codigo,
                a.tipo(),
                a.emissor(),
                a.cnpj(),
                a.emissao(),
                a.serie(),
                a.valor(),
                v,
                evidencia == null ? null : tipo,
                evidencia,
                evidencia == null ? null : revisado);
    }

    private static boolean numeroIgual(String a, String b) {
        if (a == null || b == null || !a.matches("[0-9]{1,30}") || !b.matches("[0-9]{1,30}")) return false;
        var n = new BigInteger(a);
        return n.signum() > 0 && n.equals(new BigInteger(b));
    }

    private static Registro registro(ResultSet rs) throws SQLException {
        var situacao = rs.getString("situacao");
        var classe = new Classe(
                estadoClasse(situacao),
                situacao,
                rs.getString("classe"),
                rs.getString("codigo_isin"),
                rs.getInt("registro_classe"));
        var creditos = rs.getBigDecimal("creditos");
        var sem = rs.getBigDecimal("creditos_a_vencer_sem_atraso");
        var com = rs.getBigDecimal("creditos_a_vencer_com_atraso");
        var vencidos = rs.getBigDecimal("creditos_vencidos");
        var reducao = rs.getBigDecimal("reducao_valor_recuperacao");
        var parcelas = rs.getBigDecimal("parcelas_atraso");
        var nao = rs.getBigDecimal("nao_pagos");
        var lastro = new Lastro(
                estadoLastro(creditos, sem, com, vencidos, parcelas, nao),
                creditos,
                sem,
                com,
                vencidos,
                reducao,
                parcelas,
                nao,
                rs.getObject("registro_ativo_passivo", Integer.class),
                rs.getObject("registro_creditos", Integer.class));
        return new Registro(
                rs.getString("codigo_cetip"),
                new Evidencia(
                        rs.getString("cnpj_emissora"),
                        rs.getString("certificado"),
                        rs.getString("emissao"),
                        rs.getString("serie"),
                        rs.getInt("versao"),
                        data(rs, "data_entrega"),
                        rs.getInt("registro_geral"),
                        classe,
                        lastro));
    }

    static EstadoClasse estadoClasse(String s) {
        if ("Adimplente".equals(s)) return EstadoClasse.ADIMPLENTE_DECLARADO;
        if ("Em atraso".equals(s)) return EstadoClasse.EM_ATRASO_DECLARADO;
        return EstadoClasse.NAO_VERIFICADO;
    }

    static EstadoLastro estadoLastro(
            BigDecimal total,
            BigDecimal sem,
            BigDecimal com,
            BigDecimal vencidos,
            BigDecimal parcelas,
            BigDecimal nao) {
        if (Arrays.asList(total, sem, com, vencidos, parcelas, nao).stream().anyMatch(n -> n == null || n.signum() < 0))
            return EstadoLastro.NAO_VERIFICADO;
        boolean sinalAp = com.signum() > 0 || vencidos.signum() > 0,
                sinalCr = parcelas.signum() > 0 || nao.signum() > 0;
        if (sinalAp != sinalCr
                || total.subtract(sem.add(com).add(vencidos)).abs().compareTo(new BigDecimal("0.02")) > 0)
            return EstadoLastro.NAO_VERIFICADO_DIVERGENCIA;
        if (sinalAp) return EstadoLastro.SINAL_DECLARADO;
        return total.signum() > 0 && sem.signum() > 0 ? EstadoLastro.SEM_SINAL_NOS_CAMPOS : EstadoLastro.NAO_VERIFICADO;
    }

    static Cobertura cobertura(List<Posicao> posicoes) {
        var ligadas = posicoes.stream()
                .filter(p -> p.vinculo() == Vinculo.CONFIRMADO_CODIGO_CHAVE)
                .toList();
        var total = posicoes.stream().map(Posicao::valorFii).reduce(BigDecimal.ZERO, BigDecimal::add);
        var ligado = ligadas.stream().map(Posicao::valorFii).reduce(BigDecimal.ZERO, BigDecimal::add);
        var fracao = total.signum() <= 0
                        || posicoes.stream().anyMatch(p -> p.valorFii().signum() < 0)
                ? null
                : ligado.divide(total, 8, RoundingMode.HALF_UP);
        return new Cobertura(posicoes.size(), ligadas.size(), total, ligado, fracao);
    }

    private static LocalDate data(ResultSet rs, String campo) throws SQLException {
        return rs.getObject(campo, LocalDate.class);
    }

    private static OffsetDateTime hora(ResultSet rs, String campo) throws SQLException {
        return rs.getObject(campo, OffsetDateTime.class);
    }
}
