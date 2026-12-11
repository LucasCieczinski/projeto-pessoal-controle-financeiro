package peres.lucas.apifinanceira.application.dto;

import peres.lucas.apifinanceira.domain.model.GoalStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

public record GoalResponseDto(
        UUID id,
        String nome,
        BigDecimal valorAlvo,
        BigDecimal valorAtual,
        LocalDate prazo,
        GoalStatus status,
        LocalDateTime dataCriacao
) {
}
