package peres.lucas.apifinanceira.application.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record CardSuggestionDto(
        UUID cartaoId,
        String nomeCartao,
        BigDecimal limiteNominal,
        int melhorDiaCompra,
        int diasAteVencimentoEstimado,
        String observacao
) {
}
