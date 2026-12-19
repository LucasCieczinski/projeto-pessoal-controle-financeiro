package peres.lucas.apifinanceira.domain.model;

import java.math.BigDecimal;

/**
 * Comparativo numérico Antes x Depois da compra simulada.
 */
public record FinancialImpact(
        BigDecimal caixaLivreAntes,
        BigDecimal caixaLivreDepoisAvista,
        BigDecimal margemMensalAntes,
        BigDecimal margemMensalDepois,
        BigDecimal comprometimentoAtualPct,
        BigDecimal comprometimentoProjetadoPct
) {
}
