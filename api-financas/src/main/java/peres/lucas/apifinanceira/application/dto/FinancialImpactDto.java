package peres.lucas.apifinanceira.application.dto;

import java.math.BigDecimal;

public record FinancialImpactDto(
        BigDecimal caixaLivreAntes,
        BigDecimal caixaLivreDepoisAvista,
        BigDecimal margemMensalAntes,
        BigDecimal margemMensalDepois,
        BigDecimal comprometimentoAtualPct,
        BigDecimal comprometimentoProjetadoPct
) {
}
