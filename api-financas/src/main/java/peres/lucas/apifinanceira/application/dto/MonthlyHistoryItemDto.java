package peres.lucas.apifinanceira.application.dto;

import java.math.BigDecimal;

public record MonthlyHistoryItemDto(
        int ano,
        int mes,
        BigDecimal entradas,
        BigDecimal saidas,
        BigDecimal resultado
) {
}
