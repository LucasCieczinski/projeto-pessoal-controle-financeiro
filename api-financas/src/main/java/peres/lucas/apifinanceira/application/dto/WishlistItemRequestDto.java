package peres.lucas.apifinanceira.application.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import peres.lucas.apifinanceira.domain.model.WishlistPriority;
import peres.lucas.apifinanceira.domain.model.WishlistStatus;

import java.math.BigDecimal;

public record WishlistItemRequestDto(
        @NotBlank(message = "Nome do desejo é obrigatório")
        @Size(max = 120, message = "Nome do desejo deve ter no máximo 120 caracteres")
        String nome,

        @NotNull(message = "Valor estimado é obrigatório")
        @DecimalMin(value = "0.01", message = "Valor estimado deve ser maior que zero")
        @Digits(integer = 10, fraction = 2, message = "Valor estimado inválido")
        BigDecimal valorEstimado,

        WishlistPriority prioridade,

        WishlistStatus status,

        @Size(max = 255, message = "Observação deve ter no máximo 255 caracteres")
        String observacao
) {
}
