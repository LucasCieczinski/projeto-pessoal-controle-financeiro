package peres.lucas.apifinanceira.domain.model;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Avaliação automática de prontidão de compra para um item pendente da lista de desejos.
 */
public record WishlistReadiness(
        UUID desejoId,
        String nome,
        BigDecimal valorEstimado,
        WishlistPriority prioridade,
        RecommendationVerdict vereditoSugerido,
        int scoreSaudeCompra,
        PaymentMethod melhorFormaPagamento,
        Integer mesesParaEconomizar,
        String resumo
) {
}
