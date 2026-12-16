package peres.lucas.apifinanceira.application.dto;

import peres.lucas.apifinanceira.domain.model.ReasonSeverity;

public record RecommendationReasonDto(
        ReasonSeverity severidade,
        String codigo,
        String mensagem
) {
}
