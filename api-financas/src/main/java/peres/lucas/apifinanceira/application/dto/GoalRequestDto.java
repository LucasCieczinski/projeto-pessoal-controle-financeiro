package peres.lucas.apifinanceira.application.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import peres.lucas.apifinanceira.domain.model.GoalStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

public record GoalRequestDto(
        @NotBlank(message = "Nome da meta é obrigatório")
        @Size(max = 100, message = "Nome da meta deve ter no máximo 100 caracteres")
        String nome,

        @NotNull(message = "Valor alvo é obrigatório")
        @DecimalMin(value = "0.01", message = "Valor alvo deve ser maior que zero")
        @Digits(integer = 10, fraction = 2, message = "Valor alvo inválido")
        BigDecimal valorAlvo,

        @DecimalMin(value = "0.00", message = "Valor atual não pode ser negativo")
        @Digits(integer = 10, fraction = 2, message = "Valor atual inválido")
        BigDecimal valorAtual,

        LocalDate prazo,

        GoalStatus status
) {
}
