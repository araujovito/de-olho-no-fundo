package br.dev.deolho.fundo.dossie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.fundo.dossie.Devedor.Atributo;
import br.dev.deolho.fundo.dossie.Devedor.TipoAtributo;
import br.dev.deolho.fundo.dossie.Matriz.Estado;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MatrizTest {
    private static final Fonte CARTA = new Fonte(1385016, 11, null, null);
    private static final Fonte DF = new Fonte(1329258, 21, null, null);
    private static final Map<String, Devedor> RECORTE = new HashMap<>();

    static {
        for (var d : Recortes.inventario()) RECORTE.put(d.chave(), d);
    }

    /** Devedor montado: setor, região impressa e culturas, todos da carta. */
    private static Devedor devedor(String tipo, String setor, String regiao, String... culturas) {
        var atributos = new ArrayList<Atributo>();
        if (setor != null) atributos.add(new Atributo(TipoAtributo.SETOR, setor, setor, CARTA));
        if (regiao != null) {
            atributos.add(new Atributo(TipoAtributo.REGIAO, regiao, regiao, CARTA));
            for (var uf : Inventario.ufs(regiao)) atributos.add(new Atributo(TipoAtributo.UF, uf, regiao, CARTA));
        }
        for (var c : culturas) atributos.add(new Atributo(TipoAtributo.CULTURA, c, c, DF));
        return new Devedor(
                "x",
                "X",
                tipo,
                null,
                YearMonth.of(2026, 10),
                List.of(),
                atributos,
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }

    private static Matriz.Celula celula(Devedor d, String fator) {
        return Matriz.celula(d, fator);
    }

    private static Estado estado(Devedor d, String fator) {
        return celula(d, fator).estado();
    }

    @Test
    void fundoNuncaEhLigadoAoFator() {
        var fundo = RECORTE.get("fiagroquatrogeracoes");
        var celulas = Matriz.celulas(fundo);
        assertThat(celulas).hasSize(Matriz.FATORES.size());
        assertThat(celulas).allSatisfy(c -> {
            assertThat(c.estado()).isEqualTo(Estado.NAO_DA_PARA_SABER);
            assertThat(c.regra()).isEqualTo("V0");
            assertThat(c.falta()).containsExactly("devedores finais do fundo investido");
        });
        assertThat(celulas)
                .extracting(Matriz.Celula::fator)
                .containsExactly("enso", "soja", "milho", "algodao", "acucar", "fertilizantes", "diesel", "safra");
    }

    @Test
    void lealAlgodaoEGraosNaBahia() {
        var d = RECORTE.get("leal");
        var enso = celula(d, "enso");
        assertThat(enso.estado()).isEqualTo(Estado.EXPOSTO);
        assertThat(enso.regra()).isEqualTo("E1");
        assertThat(enso.recortes()).containsExactly("BA");
        assertThat(enso.motivo()).contains("Nordeste").contains("algodão");
        // a linha da carta (setor, UF) e a cultura, lida do setor impresso na mesma página
        assertThat(enso.fontes()).hasSize(2).extracting(Fonte::documentoId).containsOnly(1385016L);
        assertThat(enso.fontes().get(1).obs()).contains("Algodão e Grãos");
        assertThat(estado(d, "soja")).isEqualTo(Estado.NAO_DA_PARA_SABER);
        assertThat(celula(d, "soja").falta()).containsExactly("qual grão");
        assertThat(estado(d, "algodao")).isEqualTo(Estado.EXPOSTO);
        assertThat(celula(d, "algodao").regra()).isEqualTo("A1");
        assertThat(celula(d, "algodao").motivo()).isEqualTo("Cultura declarada: algodão.");
        assertThat(estado(d, "acucar")).isEqualTo(Estado.NAO_EXPOSTO);
        var fert = celula(d, "fertilizantes");
        assertThat(fert.estado()).isEqualTo(Estado.EXPOSTO);
        assertThat(fert.regra()).isEqualTo("F2");
        assertThat(celula(d, "diesel").recortes()).containsExactly("BA");
        var safra = celula(d, "safra");
        assertThat(safra.estado()).isEqualTo(Estado.EXPOSTO);
        assertThat(safra.recortes()).containsExactly("BA · ALGOD");
    }

    @Test
    void hohlSoTemDieselPorQueOSetorNaoEhAgricola() {
        var d = RECORTE.get("hohl");
        assertThat(estado(d, "enso")).isEqualTo(Estado.NAO_EXPOSTO);
        assertThat(celula(d, "enso").motivo()).contains("Setor: Máquinas Agrícolas.");
        assertThat(estado(d, "soja")).isEqualTo(Estado.NAO_EXPOSTO);
        assertThat(estado(d, "acucar")).isEqualTo(Estado.NAO_EXPOSTO);
        assertThat(estado(d, "fertilizantes")).isEqualTo(Estado.NAO_EXPOSTO);
        assertThat(estado(d, "safra")).isEqualTo(Estado.NAO_EXPOSTO);
        var diesel = celula(d, "diesel");
        assertThat(diesel.estado()).isEqualTo(Estado.EXPOSTO);
        assertThat(diesel.motivo()).isEqualTo("UF declarada: GO.");
    }

    @Test
    void regiaoDiversasNaoDaParaSaberODiesel() {
        var d = RECORTE.get("solubio");
        var diesel = celula(d, "diesel");
        assertThat(diesel.estado()).isEqualTo(Estado.NAO_DA_PARA_SABER);
        assertThat(diesel.falta()).containsExactly("UF");
        assertThat(diesel.motivo()).contains("Diversas");
        assertThat(diesel.fontes()).isNotEmpty();
        assertThat(celula(d, "fertilizantes").regra()).isEqualTo("F1");
        assertThat(estado(d, "fertilizantes")).isEqualTo(Estado.EXPOSTO);
        assertThat(estado(RECORTE.get("morroverde"), "fertilizantes")).isEqualTo(Estado.EXPOSTO);
    }

    @Test
    void dacaldaAcucarPeloSetor() {
        var d = RECORTE.get("dacalda");
        var c = celula(d, "acucar");
        assertThat(c.estado()).isEqualTo(Estado.EXPOSTO);
        assertThat(c.regra()).isEqualTo("S1");
        assertThat(c.motivo()).isEqualTo("Setor declarado: Açúcar e Etanol.");
        assertThat(estado(d, "enso")).isEqualTo(Estado.NAO_EXPOSTO);
        assertThat(estado(d, "soja")).isEqualTo(Estado.NAO_EXPOSTO);
    }

    @Test
    void canaSemSetorDeAcucarNaoDaParaSaber() {
        var d = RECORTE.get("terrafortecmaa");
        var c = celula(d, "acucar");
        assertThat(c.estado()).isEqualTo(Estado.NAO_DA_PARA_SABER);
        assertThat(c.falta()).containsExactly("destino da cana");
        // cana não está no levantamento de grãos da Conab
        assertThat(estado(d, "safra")).isEqualTo(Estado.NAO_EXPOSTO);
        assertThat(celula(d, "safra").motivo()).contains("fora do levantamento");
        // MG é Sudeste: a fonte diz padrão variável
        var enso = celula(d, "enso");
        assertThat(enso.estado()).isEqualTo(Estado.NAO_DA_PARA_SABER);
        assertThat(enso.falta()).containsExactly("localização dentro da UF");
        assertThat(enso.motivo()).contains("Sudeste (MG)");
    }

    @Test
    void ufNoSudesteENoCentroOesteLigaSoPelaDoCentroOeste() {
        var lot = devedor("PJ", "Produtor Rural - Grãos", "SP - MS", "soja");
        var enso = celula(lot, "enso");
        assertThat(enso.estado()).isEqualTo(Estado.EXPOSTO);
        assertThat(enso.recortes()).containsExactly("MS");
        assertThat(celula(lot, "diesel").recortes()).containsExactly("SP", "MS");
    }

    @Test
    void regraDoEnsoPorRegiao() {
        assertThat(celula(devedor("PJ", "Produtor Rural - Grãos", "RS", "soja"), "enso")
                        .motivo())
                .contains("Sul");
        assertThat(celula(devedor("PJ", "Produtor Rural - Grãos", "PA - MA", "soja"), "enso")
                        .motivo())
                .contains("Norte, Nordeste");
        assertThat(celula(devedor("PJ", "Produtor Rural - Grãos", "SC - SE - RO", "soja"), "enso")
                        .recortes())
                .containsExactly("SC", "SE", "RO");
        var semUf = celula(devedor("PJ", "Produtor Rural - Grãos", "Diversas", "soja"), "enso");
        assertThat(semUf.estado()).isEqualTo(Estado.NAO_DA_PARA_SABER);
        assertThat(semUf.falta()).containsExactly("UF");
        var semNada = celula(devedor("cooperativa", "Cooperativa", null), "enso");
        assertThat(semNada.falta()).containsExactly("cultura", "UF");
        assertThat(semNada.motivo()).isEqualTo("Falta: cultura, UF.");
        assertThat(estado(devedor("PJ", null, "GO"), "enso")).isEqualTo(Estado.NAO_EXPOSTO);
    }

    @Test
    void sojaEMilhoDeclarados() {
        var d = devedor("PJ", "Produtor Rural - Grãos", "MT - BA", "Soja", "milho");
        assertThat(estado(d, "soja")).isEqualTo(Estado.EXPOSTO);
        assertThat(celula(d, "soja").regra()).isEqualTo("G1");
        assertThat(celula(d, "soja").fontes()).containsExactly(DF);
        assertThat(estado(d, "milho")).isEqualTo(Estado.EXPOSTO);
        assertThat(estado(d, "algodao")).isEqualTo(Estado.NAO_EXPOSTO);
        assertThat(celula(d, "algodao").motivo()).contains("não incluem algodão");
        assertThat(celula(d, "safra").recortes()).containsExactly("MT · SOJA", "MT · MILHO", "BA · SOJA", "BA · MILHO");
        var soGraos = devedor("PJ", "Produtor Rural - Grãos", "MT", "grãos (não especificados)");
        assertThat(estado(soGraos, "algodao")).isEqualTo(Estado.NAO_EXPOSTO);
        assertThat(celula(soGraos, "safra").falta()).containsExactly("qual grão");
        var uva = devedor("PJ", "Produtor Rural - Uva", "PE", "uva");
        assertThat(estado(uva, "soja")).isEqualTo(Estado.NAO_EXPOSTO);
        assertThat(celula(uva, "soja").motivo()).contains("não incluem soja");
        assertThat(estado(uva, "acucar")).isEqualTo(Estado.NAO_EXPOSTO);
        var semUf = devedor("PJ", "Produtor Rural - Grãos", "Diversas", "soja");
        assertThat(celula(semUf, "safra").falta()).containsExactly("UF");
    }

    @Test
    void semCulturaEmSetorAgricolaFaltaOAtributo() {
        for (var setor :
                List.of("Produtor Rural - Pecuária", "Cooperativa", "Trading e Beneficiamento", "Revenda Agrícola")) {
            var d = devedor("PJ", setor, "MT");
            assertThat(estado(d, "soja")).as(setor).isEqualTo(Estado.NAO_DA_PARA_SABER);
            assertThat(celula(d, "soja").falta()).containsExactly("cultura");
            assertThat(estado(d, "safra")).as(setor).isEqualTo(Estado.NAO_DA_PARA_SABER);
            assertThat(estado(d, "acucar")).as(setor).isEqualTo(Estado.NAO_DA_PARA_SABER);
        }
        assertThat(celula(devedor("PJ", "Produtor Rural - Pecuária", "GO"), "fertilizantes")
                        .falta())
                .containsExactly("cultura");
        assertThat(celula(devedor("cooperativa", "Cooperativa", "PR"), "fertilizantes")
                        .falta())
                .containsExactly("atividade (o que produz ou revende)");
        assertThat(celula(devedor("PJ", "Revenda Agrícola", "GO"), "fertilizantes")
                        .estado())
                .isEqualTo(Estado.NAO_DA_PARA_SABER);
        var agtech = devedor("PJ", "Agtech", "SP");
        assertThat(estado(agtech, "soja")).isEqualTo(Estado.NAO_EXPOSTO);
        assertThat(celula(agtech, "soja").motivo()).startsWith("Setor declarado sem cultura");
    }

    @Test
    void fertilizanteComoCustoSoParaProdutorComCultura() {
        var comber = devedor("PJ", "Florestal", "GO - MT - TO", "eucalipto");
        assertThat(estado(comber, "fertilizantes")).isEqualTo(Estado.NAO_EXPOSTO);
        assertThat(estado(comber, "enso")).isEqualTo(Estado.NAO_EXPOSTO);
        var f2 = celula(devedor("PJ", "Produtor Rural - Melão", "BA", "melão"), "fertilizantes");
        assertThat(f2.estado()).isEqualTo(Estado.EXPOSTO);
        assertThat(f2.fontes()).containsExactly(CARTA, DF);
        assertThat(f2.motivo()).contains("(melão)");
    }

    @Test
    void auxiliares() {
        assertThat(Matriz.norma(" Açúcar e Etanol ")).isEqualTo("acucar e etanol");
        assertThat(Matriz.agricola("Trading e Beneficiamento")).isTrue();
        assertThat(Matriz.agricola("Agtech")).isFalse();
        assertThat(Matriz.graosSemNome("grãos (não especificados)")).isTrue();
        assertThat(Matriz.regioes(List.of("MT", "PR", "MT", "BA", "AM")))
                .containsExactly("Centro-Oeste", "Sul", "Nordeste", "Norte");
        assertThat(Matriz.regioes(List.of("SP"))).isEmpty();
        assertThatThrownBy(() -> Matriz.celula(RECORTE.get("hohl"), "brent")).hasMessageContaining("fora da matriz");
        assertThat(Matriz.REGRAS)
                .extracting(Matriz.Regra::codigo)
                .containsExactly("V0", "E1", "G1", "A1", "S1", "F1", "F2", "D1", "C1", "X0");
        assertThat(Matriz.REGRAS.get(1).fonteUrl()).isEqualTo(Matriz.MAPA_URL);
        assertThat(Estado.NAO_DA_PARA_SABER.rotulo()).isEqualTo("não dá para saber");
        assertThat(Estado.NAO_EXPOSTO.rotulo()).isEqualTo("não exposto pela regra");
        assertThat(Estado.EXPOSTO.rotulo()).isEqualTo("exposto");
    }
}
