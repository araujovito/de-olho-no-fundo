package br.dev.deolho.fundo;

import br.dev.deolho.fundo.carteira.Verificacao;
import br.dev.deolho.fundo.holding.Conciliacao;
import br.dev.deolho.fundo.holding.Importacao;
import br.dev.deolho.fundo.holding.Investida;
import br.dev.deolho.fundo.holding.MotorHolding;
import br.dev.deolho.fundo.holding.Origem;
import br.dev.deolho.fundo.holding.SomaDasPartes;
import br.dev.deolho.fundo.holding.Valor;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Motor da holding (docs/itausa-motor.md): conciliações de participação, equivalência e proventos, e a soma das
 * partes com desconto e sensibilidade. O CNPJ pode ser o da holding (tudo o que ela tem) ou o de uma investida (o que
 * diz respeito a ela, em cada holding que a declara), com {@code papel} dizendo qual dos dois.
 */
@RestController
@RequestMapping("/api/holdings")
class HoldingsController {
    static final String CALCULO = "cálculo, não projeção";
    private final HoldingsGravadas gravadas;

    HoldingsController(HoldingsGravadas gravadas) {
        this.gravadas = gravadas;
    }

    record OrigemJson(
            String arquivo,
            Integer linha,
            Integer pagina,
            Integer versao,
            String documento,
            LocalDate entregaEm,
            String sha256,
            String url,
            String rotulo) {
        static OrigemJson de(Origem o) {
            return o == null
                    ? null
                    : new OrigemJson(
                            o.arquivo(),
                            o.linha(),
                            o.pagina(),
                            o.versao(),
                            o.documento(),
                            o.entregaEm(),
                            o.sha256(),
                            o.url(),
                            o.rotulo());
        }
    }

    record ValorJson(BigDecimal valor, String unidade, String estado, String motivo, OrigemJson origem) {
        static ValorJson de(Valor v) {
            return v == null
                    ? null
                    : new ValorJson(v.valor(), v.unidade(), v.estado().codigo(), v.motivo(), OrigemJson.de(v.origem()));
        }
    }

    record EmpresaJson(String chave, String nome, String cnpj) {
        static EmpresaJson de(String chave) {
            return chave == null
                    ? null
                    : Investida.porChave(chave)
                            .map(i -> new EmpresaJson(i.chave(), i.nome(), i.cnpj()))
                            .orElse(new EmpresaJson(chave, chave, null));
        }
    }

    record EtapaJson(int ordem, String descricao, LocalDate data, ValorJson valor) {}

    record CausaJson(String texto, OrigemJson origem) {}

    record ConciliacaoJson(
            String tipo,
            EmpresaJson investida,
            String comparacao,
            String estado,
            List<EtapaJson> etapas,
            ValorJson diferenca,
            ValorJson tolerancia,
            List<CausaJson> causas,
            String observacao) {
        static ConciliacaoJson de(Conciliacao c) {
            return new ConciliacaoJson(
                    c.tipo().codigo(),
                    EmpresaJson.de(c.investida()),
                    c.comparacao(),
                    c.estado().codigo(),
                    c.etapas().stream()
                            .map(e -> new EtapaJson(e.ordem(), e.descricao(), e.data(), ValorJson.de(e.valor())))
                            .toList(),
                    ValorJson.de(c.diferenca()),
                    ValorJson.de(c.tolerancia()),
                    c.causas().stream()
                            .map(x -> new CausaJson(x.texto(), OrigemJson.de(x.origem())))
                            .toList(),
                    c.observacao());
        }
    }

    record VerificacaoJson(String regra, String gravidade, boolean aprovada, String detalhe) {
        static VerificacaoJson de(Verificacao v) {
            return new VerificacaoJson(v.regra(), v.gravidade().name().toLowerCase(), v.aprovada(), v.detalhe());
        }
    }

    record HoldingJson(String cnpj, String nome) {
        static HoldingJson de(String cnpj) {
            return new HoldingJson(cnpj, cnpj.equals(Investida.CNPJ_ITAUSA) ? "Itaúsa S.A." : null);
        }
    }

    record ConciliacoesResposta(
            HoldingJson holding,
            String papel,
            EmpresaJson investida,
            LocalDate periodo,
            List<LocalDate> periodosDisponiveis,
            Instant importadoEm,
            Map<String, Long> resumo,
            List<ConciliacaoJson> conciliacoes,
            List<VerificacaoJson> verificacoes,
            List<String> avisos) {}

    record EntradaJson(
            int ordem,
            String tipo,
            EmpresaJson investida,
            String rotulo,
            String metodo,
            LocalDate dataBase,
            ValorJson participacao,
            ValorJson valor,
            String nota) {
        static EntradaJson de(SomaDasPartes.Entrada e) {
            return e == null
                    ? null
                    : new EntradaJson(
                            e.ordem(),
                            e.tipo().codigo(),
                            EmpresaJson.de(e.investida()),
                            e.rotulo(),
                            e.metodo(),
                            e.dataBase(),
                            ValorJson.de(e.participacao()),
                            ValorJson.de(e.valor()),
                            e.nota());
        }
    }

    record SensibilidadeJson(
            EmpresaJson investida, String rotulo, ValorJson variacao, ValorJson efeito, ValorJson efeitoPercentual) {}

    record SomaDasPartesResposta(
            HoldingJson holding,
            String papel,
            EmpresaJson investida,
            LocalDate data,
            List<LocalDate> datasDisponiveis,
            String rotulo,
            List<EntradaJson> entradas,
            ValorJson pesoNoValorLiquido,
            ValorJson valorLiquido,
            EntradaJson valorLiquidoPublicado,
            boolean valorLiquidoConfere,
            EntradaJson valorMercadoHolding,
            ValorJson desconto,
            EntradaJson descontoPublicado,
            ValorJson diferencaDescontoPublicado,
            String rotuloSensibilidade,
            List<SensibilidadeJson> sensibilidade,
            List<LocalDate> datasBase,
            List<String> avisos) {}

    record Erro(String erro, String mensagem) {}

    @ExceptionHandler(SomaDasPartes.DatasDiferentes.class)
    ResponseEntity<Erro> datasDiferentes(SomaDasPartes.DatasDiferentes e) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(new Erro("datas-diferentes", e.getMessage()));
    }

    /** Holding e papel do CNPJ pedido: a própria holding, ou a primeira holding que declara a investida. */
    private record Alvo(String holding, String papel, String investida) {}

    private Alvo alvo(String cnpjInformado) {
        var cnpj = cnpjInformado.replaceAll("[^0-9]", "");
        if (cnpj.length() != 14) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CNPJ com 14 dígitos");
        var holdings = gravadas.holdings();
        if (holdings.contains(cnpj)) return new Alvo(cnpj, "holding", null);
        var investida = Investida.porCnpj(cnpj);
        if (investida.isPresent() && holdings.contains(Investida.CNPJ_ITAUSA))
            return new Alvo(Investida.CNPJ_ITAUSA, "investida", investida.get().chave());
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Nenhuma holding importada com este CNPJ");
    }

    static LocalDate data(String texto, String nome) {
        if (texto == null || texto.isBlank()) return null;
        try {
            return LocalDate.parse(texto);
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, nome + " no formato AAAA-MM-DD");
        }
    }

    @GetMapping("/{cnpj}/conciliacoes")
    ConciliacoesResposta conciliacoes(@PathVariable String cnpj, @RequestParam(required = false) String periodo) {
        var alvo = alvo(cnpj);
        var periodos = gravadas.periodos(alvo.holding());
        var pedido = Optional.ofNullable(data(periodo, "periodo")).orElse(periodos.getLast());
        var gravada = gravadas.recente(alvo.holding(), pedido)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sem importação neste período"));
        var todas = MotorHolding.conciliar(gravada.insumos());
        var escolhidas = todas.stream()
                .filter(c -> alvo.investida() == null || alvo.investida().equals(c.investida()))
                .toList();
        var resumo = new LinkedHashMap<String, Long>();
        for (var e : Conciliacao.Estado.values())
            resumo.put(
                    e.codigo(), escolhidas.stream().filter(c -> c.estado() == e).count());
        return new ConciliacoesResposta(
                HoldingJson.de(alvo.holding()),
                alvo.papel(),
                EmpresaJson.de(alvo.investida()),
                pedido,
                periodos,
                gravada.importadoEm(),
                resumo,
                escolhidas.stream().map(ConciliacaoJson::de).toList(),
                gravada.verificacoes().stream().map(VerificacaoJson::de).toList(),
                List.of(
                        "A diferença é mostrada, não corrigida; a causa só aparece quando um documento a declara, com"
                                + " o trecho e a página.",
                        "Números com rótulo \"gerencial, RI\" são do relatório da holding, não das demonstrações"
                                + " contábeis.",
                        "Resultado da investida, equivalência, provento e valor justo são medidas diferentes e nunca"
                                + " se somam."));
    }

    @GetMapping("/{cnpj}/soma-das-partes")
    SomaDasPartesResposta somaDasPartes(
            @PathVariable String cnpj,
            @RequestParam(required = false) String data,
            @RequestParam(required = false) String dataValorDeMercado) {
        var alvo = alvo(cnpj);
        var datas = gravadas.datasDeQuadro(alvo.holding());
        if (datas.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Sem quadro de soma das partes");
        var pedida = Optional.ofNullable(data(data, "data")).orElse(datas.getLast());
        var dataVm = Optional.ofNullable(data(dataValorDeMercado, "dataValorDeMercado"))
                .orElse(pedida);
        var quadro = gravadas.quadro(alvo.holding(), pedida);
        if (quadro.isEmpty())
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Sem quadro nesta data; datas disponíveis: " + datas);
        var vmQuadro = dataVm.equals(pedida) ? quadro : gravadas.quadro(alvo.holding(), dataVm);
        var vm = vmQuadro.stream()
                .filter(e -> e.tipo() == SomaDasPartes.TipoEntrada.VALOR_MERCADO_HOLDING)
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Sem valor de mercado da holding em " + dataVm));
        var partes = quadro.stream()
                .filter(e -> e.tipo() != SomaDasPartes.TipoEntrada.VALOR_MERCADO_HOLDING)
                .toList();
        var r = SomaDasPartes.calcular(partes, vm);
        var entradas = r.partes().stream()
                .filter(e -> alvo.investida() == null || alvo.investida().equals(e.investida()))
                .map(EntradaJson::de)
                .toList();
        ValorJson peso = null;
        if (alvo.investida() != null)
            peso = r.partes().stream()
                    .filter(e -> alvo.investida().equals(e.investida()))
                    .findFirst()
                    .map(e -> ValorJson.de(Valor.calculado(
                            e.valor()
                                    .valor()
                                    .multiply(BigDecimal.valueOf(100))
                                    .divide(r.valorLiquido().valor(), 2, RoundingMode.HALF_EVEN),
                            Valor.PERCENTUAL,
                            "valor da linha ÷ valor líquido calculado × 100")))
                    .orElse(ValorJson.de(Valor.naoLocalizado(Valor.PERCENTUAL, "investida fora deste quadro")));
        var sensibilidade = r.sensibilidade().stream()
                .filter(s -> alvo.investida() == null || alvo.investida().equals(s.investida()))
                .map(s -> new SensibilidadeJson(
                        EmpresaJson.de(s.investida()),
                        s.rotulo(),
                        ValorJson.de(s.variacao()),
                        ValorJson.de(s.efeito()),
                        ValorJson.de(s.efeitoPercentual())))
                .toList();
        var avisos = new java.util.ArrayList<String>();
        avisos.add("Só o que a holding publica, rótulo \"gerencial, RI\". Sem preço da B3: o valor de mercado vem do"
                + " quadro publicado, com a data.");
        if (r.datasBase().size() > 1)
            avisos.add("Fotografia híbrida declarada pela holding: as linhas têm datas-base diferentes ("
                    + String.join(
                            ", ",
                            r.datasBase().stream()
                                    .map(d -> d.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")))
                                    .toList())
                    + "). O desconto usa só linhas do mesmo quadro.");
        avisos.add("Sensibilidade: " + CALCULO + "; mostra o efeito de uma variação hipotética de uma linha só.");
        return new SomaDasPartesResposta(
                HoldingJson.de(alvo.holding()),
                alvo.papel(),
                EmpresaJson.de(alvo.investida()),
                pedida,
                datas,
                Importacao.ROTULO_RI,
                entradas,
                peso,
                ValorJson.de(r.valorLiquido()),
                EntradaJson.de(r.valorLiquidoPublicado()),
                r.valorLiquidoConfere(),
                EntradaJson.de(r.valorMercadoHolding()),
                ValorJson.de(r.desconto()),
                EntradaJson.de(r.descontoPublicado()),
                ValorJson.de(r.diferencaDescontoPublicado()),
                CALCULO,
                sensibilidade,
                r.datasBase(),
                List.copyOf(avisos));
    }
}
