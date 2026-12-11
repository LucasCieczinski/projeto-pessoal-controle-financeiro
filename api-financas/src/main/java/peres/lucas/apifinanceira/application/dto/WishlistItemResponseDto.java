package peres.lucas.apifinanceira.application.dto;

import peres.lucas.apifinanceira.domain.model.WishlistPriority;
import peres.lucas.apifinanceira.domain.model.WishlistStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record WishlistItemResponseDto(
        UUID id,
        String nome,
        BigDecimal valorEstimado,
        WishlistPriority prioridade,
        WishlistStatus status,
        String observacao,
        LocalDateTime dataCriacao
) {
}
