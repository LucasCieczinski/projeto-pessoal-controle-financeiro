package peres.lucas.apifinanceira.domain.model;

/**
 * Motivo explicável ou alerta gerado por uma regra do motor de recomendação.
 */
public record RecommendationReason(
        ReasonSeverity severidade,
        String codigo,
        String mensagem
) {
}
