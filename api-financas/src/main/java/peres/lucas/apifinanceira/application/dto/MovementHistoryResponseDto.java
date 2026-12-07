package peres.lucas.apifinanceira.application.dto;

import java.util.List;

public record MovementHistoryResponseDto(
        String referencia,
        int meses,
        List<MonthlyHistoryItemDto> itens
) {
}
