package br.dev.deolho.fundo.fundosnet;

import java.time.OffsetDateTime;
import java.time.YearMonth;

/**
 * Um item da listagem do Fundos.NET, já normalizado.
 *
 * @param tipo                tipo do documento sem espaços nas pontas (o site devolve, por exemplo,
 *                            {@code "Informe Mensal Estruturado "}); pode ser vazio (Fato Relevante, Regulamento)
 * @param dataReferenciaTexto a data de referência como veio, porque o formato varia por tipo de documento
 *                            ({@code 09/2026}, {@code 30/09/2026}, {@code 27/11/2026 09:00})
 * @param competencia         o mês de referência, quando a data indica um período; nulo quando ela indica um
 *                            evento com hora (assembleia), falta ou não pôde ser lida
 * @param dataEntrega         entrega à CVM, no fuso de Brasília em que o site a informa
 * @param status              código de situação do Fundos.NET: {@code AC} ativo, {@code IC} inativo (versão
 *                            substituída), {@code CC} cancelado
 */
public record DocumentoListado(long id, String categoria, String tipo, String dataReferenciaTexto,
                               YearMonth competencia, OffsetDateTime dataEntrega, int versao,
                               String status, String descricaoFundo) {
}
