package br.dev.deolho.fundo.companhia.societario;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A camada funda Itaúsa (docs/ROTEIRO-itausa.md, seção 0): a holding e cada sociedade com CNPJ em que ela declara
 * participação no FRE lido. É uma exceção registrada à regra de cobertura por tipo de empresa, e vale só para a
 * Itaúsa.
 */
public final class CamadaFunda {
    public static final String ITAUSA = "61532644000115";

    private CamadaFunda() {}

    /** Itaúsa e os CNPJs válidos que ela declara; sociedades sem CNPJ (no exterior) não têm FRE a importar. */
    public static Set<String> cnpjs(List<ParticipacaoDeclarada> participacoes) {
        var cnpjs = new LinkedHashSet<String>();
        cnpjs.add(ITAUSA);
        for (var p : participacoes)
            if (p.cnpjCompanhia().equals(ITAUSA) && p.cnpjSociedade() != null) cnpjs.add(p.cnpjSociedade());
        return Set.copyOf(cnpjs);
    }
}
