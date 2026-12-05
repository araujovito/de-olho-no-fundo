package br.dev.deolho.fundo;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * Quem deve ao RURA11, pelo Relatório Gerencial, ligado à CDA pela conciliação. Cada número sai com o documento do
 * Fundos.NET de onde veio, a competência e a data de coleta; cada linha do relatório, com a página e o retângulo; cada
 * posição da CDA, com o nó do XML. Sem {@code versao}, a conciliação mais recente da competência.
 */
@RestController
@RequestMapping("/api/fundos/rura11")
class DevedoresController {
    private final ConciliacaoServida conciliacoes;
    private final DevedoresServidos devedores;

    DevedoresController(ConciliacaoServida conciliacoes, DevedoresServidos devedores) {
        this.conciliacoes = conciliacoes;
        this.devedores = devedores;
    }

    /** Relatórios Gerenciais guardados, um por mês (o vigente), aceitos ou recusados, com as verificações. */
    @GetMapping("/relatorios-gerenciais")
    List<DevedoresServidos.RelatorioDoMes> relatorios() {
        return devedores.relatorios(InformeCvm.CNPJ);
    }

    /** Competências trimestrais conciliadas, com o percentual conciliado e as versões. */
    @GetMapping("/conciliacoes")
    List<ConciliacaoServida.Resumo> conciliacoes() {
        return conciliacoes.competencias(InformeCvm.CNPJ);
    }

    /** Pares (etapa, confiança, evidência e as duas proveniências), sobras e linhas de caixa. */
    @GetMapping("/conciliacoes/{competencia}")
    ConciliacaoServida.Conciliacao conciliacao(
            @PathVariable String competencia, @RequestParam(required = false) Integer versao) {
        return existe(
                conciliacoes.conciliacao(InformeCvm.CNPJ, mes(competencia), versao),
                "Sem conciliação gravada nessa competência (ou nessa versão); só há conciliação em mês com CDA");
    }

    /** O livro de divergências, com os dois lados, o documento e a página de cada um. */
    @GetMapping("/divergencias/{competencia}")
    ConciliacaoServida.Divergencias divergencias(
            @PathVariable String competencia, @RequestParam(required = false) Integer versao) {
        return existe(
                conciliacoes.divergencias(InformeCvm.CNPJ, mes(competencia), versao),
                "Sem conciliação gravada nessa competência (ou nessa versão); só há conciliação em mês com CDA");
    }

    /** Exposição por devedor e concentração (top 5 e top 10); em mês sem CDA, a ligação vem do último trimestre. */
    @GetMapping("/exposicao/{competencia}")
    DevedoresServidos.Exposicao exposicao(@PathVariable String competencia) {
        return existe(
                devedores.exposicao(InformeCvm.CNPJ, mes(competencia)),
                "Sem Relatório Gerencial aceito nessa competência");
    }

    @GetMapping("/devedores")
    List<DevedoresServidos.DevedorResumo> listarDevedores() {
        return devedores.devedores(InformeCvm.CNPJ);
    }

    /** Em que relatórios o devedor aparece, valor e %PL por mês, quando entrou e quando saiu. */
    @GetMapping("/devedores/{chave}/linha-do-tempo")
    DevedoresServidos.LinhaDoTempoServida linhaDoTempo(@PathVariable String chave) {
        if (!chave.matches("[a-z0-9]{1,200}"))
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Use a chave de /devedores (letras minúsculas e dígitos)");
        return existe(devedores.linhaDoTempo(InformeCvm.CNPJ, chave), "Devedor não encontrado nos relatórios aceitos");
    }

    private static YearMonth mes(String competencia) {
        try {
            if (!competencia.matches("[0-9]{4}-[0-9]{2}"))
                throw new DateTimeParseException("Formato de competência", competencia, 0);
            return YearMonth.parse(competencia);
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use AAAA-MM");
        }
    }

    private static <T> T existe(Optional<T> resposta, String motivo) {
        return resposta.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, motivo));
    }
}
