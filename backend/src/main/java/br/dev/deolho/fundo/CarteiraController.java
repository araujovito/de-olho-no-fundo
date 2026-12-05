package br.dev.deolho.fundo;

import br.dev.deolho.fundo.fundosnet.TipoColetado;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/fundos/rura11/carteira")
class CarteiraController {
    private final JdbcTemplate banco;

    CarteiraController(JdbcTemplate banco) { this.banco = banco; }

    record Posicao(int ordem, String caminhoXml, String emissorNome, String emissorCnpj,
                   LocalDate vencimento, BigDecimal valor, String estadoDevedor) {}

    record Carteira(LocalDate competencia, long documentoId, int versao, String fonteUrl,
                    BigDecimal patrimonioLiquido, int posicoesRestritas, List<Posicao> posicoes) {}

    @GetMapping
    Carteira consultar(@RequestParam(name = "competencia", required = false) String competencia) {
        LocalDate data = null;
        if (competencia != null) {
            try {
                if (!competencia.matches("[0-9]{4}-[0-9]{2}"))
                    throw new DateTimeParseException("Formato de competência", competencia, 0);
                data = YearMonth.parse(competencia).atDay(1);
            } catch (DateTimeParseException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use AAAA-MM");
            }
        }
        // Seleciona a versão mais nova conhecida antes de testar se foi aceita. Uma versão
        // recusada ou cancelada não pode trazer a anterior como se ainda estivesse vigente.
        return banco.query("""
            with atual as (
                select id, status, versao, competencia from documento_fundosnet
                where cnpj_fundo=? and tipo=? and competencia is not null
                  and (cast(? as date) is null or competencia=cast(? as date))
                order by competencia desc, versao desc, data_entrega desc, id desc limit 1
            )
            select c.documento_id, c.competencia, c.patrimonio_liquido, a.versao,
                   p.ordem, p.caminho_xml, p.emissor_nome, p.emissor_cnpj, p.vencimento, p.valor,
                   (select count(*) from posicao_cda r
                       where r.documento_id=c.documento_id and r.bloco='TIT_AGRO_CRED_PRIV'
                         and r.natureza='ATIVO' and r.dias_confidencialidade > 0) as restritas
            from atual a join carteira_cda c on c.documento_id=a.id
            left join posicao_cda p on p.documento_id=c.documento_id and p.bloco='TIT_AGRO_CRED_PRIV'
                 and p.natureza='ATIVO' and p.dias_confidencialidade=0
            where a.status='AC' and c.competencia=a.competencia
            order by p.valor desc nulls last, p.ordem
            """, rs -> {
                if (!rs.next()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Sem CDA aceita para a versão mais recente");
                var id = rs.getLong("documento_id");
                var ref = rs.getObject("competencia", LocalDate.class);
                var patrimonio = rs.getBigDecimal("patrimonio_liquido");
                int versao = rs.getInt("versao"), restritas = rs.getInt("restritas");
                var linhas = new ArrayList<Posicao>();
                do {
                    var ordem = rs.getObject("ordem", Integer.class);
                    if (ordem != null) linhas.add(new Posicao(ordem, rs.getString("caminho_xml"),
                            rs.getString("emissor_nome"), rs.getString("emissor_cnpj"),
                            rs.getObject("vencimento", LocalDate.class), rs.getBigDecimal("valor"), "NAO_CONFIRMADO"));
                } while (rs.next());
                return new Carteira(ref, id, versao,
                        "https://fnet.bmfbovespa.com.br/fnet/publico/exibirDocumento?id=" + id,
                        patrimonio, restritas, List.copyOf(linhas));
            }, InformeCvm.CNPJ, TipoColetado.CDA.rotulo(), data, data);
    }
}
