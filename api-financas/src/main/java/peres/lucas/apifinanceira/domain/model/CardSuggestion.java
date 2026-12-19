package peres.lucas.apifinanceira.domain.model;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Sugestão do cartão de crédito mais vantajoso considerando limite nominal cadastrado e dias até vencimento.
 */
public record CardSuggestion(
        UUID cartaoId,
        String nomeCartao,
        BigDecimal limiteNominal,
        int melhorDiaCompra,
        int diasAteVencimentoEstimado,
        String observacao
) {
}
