package br.dev.deolho.fundo;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Pilotos com identidade conferida em informes oficiais. Não altera a série histórica RURA11. */
@Service
class InformesFiiPapel {
    static final Map<String, String> CLASSES = IdentidadesFiiPapel.CLASSES;

    private final JdbcTemplate banco;

    InformesFiiPapel(JdbcTemplate banco) {
        this.banco = banco;
    }

    @Transactional
    public int gravarMensal(String ticker, InformeFiiCvm.LoteMensal lote) {
        validar(ticker, lote.cnpjClasse());
        var ultimo = lote.meses().getLast();
        travar(ticker, lote.cnpjClasse(), ultimo.nome(), lote.fonte().toString(), ultimo.competencia());
        return new GravadorInformeFii(banco).gravarMensal(lote);
    }

    @Transactional
    public int gravarTrimestral(String ticker, InformeFiiCvm.LoteTrimestral lote) {
        validar(ticker, lote.cnpjClasse());
        var ultimo = lote.trimestres().getLast();
        travar(ticker, lote.cnpjClasse(), ultimo.nome(), lote.fonte().toString(), ultimo.dataReferencia());
        return new GravadorInformeFii(banco).gravarTrimestral(lote);
    }

    record CargaAno(int mensais, int trimestrais) {}

    /**
     * Importa os dois lotes de uma única classe e ano, na mesma transação. A leitura e os downloads acontecem
     * antes desta chamada. Um conflito em um dos lotes não deixa o outro parcialmente aplicado.
     */
    @Transactional
    public CargaAno gravarAno(
            String ticker, int ano, InformeFiiCvm.LoteMensal mensal, InformeFiiCvm.LoteTrimestral trimestral) {
        validar(ticker, mensal.cnpjClasse());
        validar(ticker, trimestral.cnpjClasse());
        if (mensal.meses().isEmpty()
                || trimestral.trimestres().isEmpty()
                || mensal.meses().stream().anyMatch(m -> m.competencia().getYear() != ano)
                || trimestral.trimestres().stream()
                        .anyMatch(t -> t.dataReferencia().getYear() != ano))
            throw new IllegalArgumentException("Lote vazio ou de ano diferente");
        return new CargaAno(gravarMensal(ticker, mensal), gravarTrimestral(ticker, trimestral));
    }

    @Transactional
    public CargaAno gravarAno(
            String ticker,
            int ano,
            InformeFiiCvm.LoteMensal mensal,
            InformeFiiCvm.LoteTrimestral trimestral,
            ManifestoColetaFii.Resultado manifesto) {
        var carga = gravarAno(ticker, ano, mensal, trimestral);
        registrarColeta(manifesto, "APLICADA", null, carga);
        return carga;
    }

    static boolean permiteAnoSemMensal(String ticker, int ano) {
        return ano == 2016 && ("KNCR11".equals(ticker) || "MXRF11".equals(ticker));
    }

    /** Exceção documentada do primeiro ano da série trimestral da CVM. */
    @Transactional
    public CargaAno gravarAnoSemMensal(
            String ticker, InformeFiiCvm.LoteTrimestral trimestral, ManifestoColetaFii.Resultado manifesto) {
        var coleta = manifesto.coleta();
        if (!permiteAnoSemMensal(ticker, coleta.ano())
                || !ticker.equals(coleta.ticker())
                || coleta.recorte() != null
                || coleta.mensal().sha256() == null
                || coleta.trimestral().sha256() == null
                || manifesto.coberturaMensal() == null
                || !manifesto.coberturaMensal().informes().isEmpty()
                || trimestral.trimestres().isEmpty()
                || trimestral.trimestres().stream()
                        .anyMatch(t -> t.dataReferencia().getYear() != coleta.ano()))
            throw new IllegalArgumentException("A carga trimestral isolada exige a lacuna anual documentada de 2016");
        var carga = new CargaAno(0, gravarTrimestral(ticker, trimestral));
        registrarColeta(manifesto, "APLICADA", "Classe ausente no informe mensal oficial de 2016", carga);
        return carga;
    }

    @Transactional
    public CargaAno gravarRecorte(
            String ticker,
            int ano,
            InformeFiiCvm.LoteMensal mensal,
            InformeFiiCvm.LoteTrimestral trimestral,
            ManifestoColetaFii.Resultado manifesto) {
        if (manifesto.coleta().recorte() == null
                || manifesto.temLacuna()
                || (mensal == null && trimestral == null)
                || (mensal != null
                        && mensal.meses().stream().anyMatch(m -> m.competencia().getYear() != ano))
                || (trimestral != null
                        && trimestral.trimestres().stream()
                                .anyMatch(t -> t.dataReferencia().getYear() != ano)))
            throw new IllegalArgumentException("Recorte sem cobertura ou com ano divergente");
        var carga = new CargaAno(
                mensal == null ? 0 : gravarMensal(ticker, mensal),
                trimestral == null ? 0 : gravarTrimestral(ticker, trimestral));
        registrarColeta(manifesto, "APLICADA", null, carga);
        return carga;
    }

    public boolean reutilizarColetaAnual(ManifestoColetaFii manifesto) {
        if (manifesto.recorte() != null) return false;
        // A cobertura usa a data de avaliação. Ao virar o mês, o par precisa ser lido novamente.
        var detalhe = manifesto.comLotes(null, null, false, false).json(null, new CargaAno(0, 0));
        return banco.update(
                        """
                insert into manifesto_coleta_fii(ticker, cnpj_classe, ano, iniciado_em, resultado, detalhe)
                select ticker, cnpj_classe, ano, ?, 'APLICADA',
                       detalhe || (cast(? as jsonb) - 'coberturaMensal' - 'coberturaTrimestral' - 'inconsistencia')
                               || jsonb_build_object('reutilizadoDe', id)
                from manifesto_coleta_fii
                where cnpj_classe=? and ano=? and resultado='APLICADA'
                  and not jsonb_exists(detalhe, 'recorte') and not jsonb_exists(detalhe, 'reutilizadoDe')
                  and detalhe #>> '{fonteMensal,sha256}' = ?
                  and detalhe #>> '{fonteTrimestral,sha256}' = ?
                  and left(detalhe->>'dataAvaliacao', 7) = ?
                order by id desc limit 1
                """,
                        manifesto.inicio().atOffset(ZoneOffset.UTC),
                        detalhe,
                        CLASSES.get(manifesto.ticker()),
                        manifesto.ano(),
                        manifesto.mensal().sha256(),
                        manifesto.trimestral().sha256(),
                        java.time.YearMonth.from(manifesto.dataAvaliacao()).toString())
                == 1;
    }

    @Transactional
    public void registrarColeta(ManifestoColetaFii.Resultado manifesto, String resultado, String erro, CargaAno carga) {
        if (!"APLICADA".equals(resultado) && (manifesto.loteTrimestral() != null || manifesto.loteMensal() != null)) {
            var ticker = manifesto.coleta().ticker();
            var cnpj = CLASSES.get(ticker);
            if (manifesto.loteTrimestral() != null)
                validar(ticker, manifesto.loteTrimestral().cnpjClasse());
            if (manifesto.loteMensal() != null)
                validar(ticker, manifesto.loteMensal().cnpjClasse());
            // Uma tentativa falha não cria fundo; compara todas as versões já existentes sob a mesma trava.
            var classes = banco.queryForList("select ticker from fundo where cnpj=? for update", String.class, cnpj);
            if (!classes.isEmpty()) {
                var gravador = new GravadorInformeFii(banco);
                if (manifesto.loteTrimestral() != null)
                    manifesto = manifesto.comConflitos(gravador.conflitosTrimestrais(manifesto.loteTrimestral()));
                if (manifesto.loteMensal() != null)
                    manifesto = manifesto.comConflitosMensais(gravador.conflitosMensais(manifesto.loteMensal()));
            }
        }
        banco.update(
                """
                insert into manifesto_coleta_fii(ticker, cnpj_classe, ano, iniciado_em, resultado, detalhe)
                values (?, ?, ?, ?, ?, cast(? as jsonb))
                """,
                manifesto.coleta().ticker(),
                CLASSES.get(manifesto.coleta().ticker()),
                manifesto.coleta().ano(),
                manifesto.coleta().inicio().atOffset(ZoneOffset.UTC),
                resultado,
                manifesto.json(erro, carga));
    }

    private static void validar(String ticker, String cnpj) {
        if (ticker == null
                || !CLASSES.containsKey(ticker)
                || !CLASSES.get(ticker).equals(cnpj))
            throw new IllegalArgumentException("Ticker não cadastrado ou lote de outra classe");
    }

    private void travar(String ticker, String cnpj, String nome, String fonte, LocalDate referencia) {
        banco.update(
                """
                insert into fundo(cnpj,nome,categoria,ticker,fonte_url,data_referencia)
                values (?,?,'FII',?,?,?) on conflict (cnpj) do nothing
                """,
                cnpj,
                nome,
                ticker,
                fonte,
                referencia);
        var gravado = banco.queryForObject("select ticker from fundo where cnpj=? for update", String.class, cnpj);
        if (!Objects.equals(ticker, gravado))
            throw new IllegalStateException("Classe já cadastrada com outro ticker; revisar identidade");
    }
}
