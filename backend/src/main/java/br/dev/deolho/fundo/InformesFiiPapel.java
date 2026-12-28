package br.dev.deolho.fundo;

import java.time.LocalDate;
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

    public void registrarColeta(ManifestoColetaFii.Resultado manifesto, String resultado, String erro, CargaAno carga) {
        banco.update(
                """
                insert into manifesto_coleta_fii(ticker, cnpj_classe, ano, iniciado_em, resultado, detalhe)
                values (?, ?, ?, ?, ?, cast(? as jsonb))
                """,
                manifesto.coleta().ticker(),
                CLASSES.get(manifesto.coleta().ticker()),
                manifesto.coleta().ano(),
                java.time.OffsetDateTime.ofInstant(manifesto.coleta().inicio(), java.time.ZoneOffset.UTC),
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
