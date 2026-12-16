package peres.lucas.apifinanceira.application.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import peres.lucas.apifinanceira.domain.model.PaymentMethod;

import java.math.BigDecimal;
import java.util.UUID;

public record PurchaseSimulationRequestDto(
        UUID desejoId,

        @Size(max = 120, message = "Descrição da compra deve ter no máximo 120 caracteres")
        String descricao,

        @DecimalMin(value = "0.01", message = "Valor da compra deve ser maior que zero")
        @Digits(integer = 10, fraction = 2, message = "Valor da compra inválido")
        BigDecimal valor,

        @NotNull(message = "Forma de pagamento é obrigatória")
        PaymentMethod formaPagamento,

        @Min(value = 1, message = "Número mínimo de parcelas é 1")
        @Max(value = 48, message = "Número máximo de parcelas é 48")
        Integer parcelas,

        UUID cartaoId,

        Boolean considerarSaldoMetas
) {
}
