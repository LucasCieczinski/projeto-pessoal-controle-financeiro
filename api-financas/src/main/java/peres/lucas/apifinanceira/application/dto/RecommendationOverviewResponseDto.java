package peres.lucas.apifinanceira.application.dto;

import java.time.LocalDate;
import java.util.List;

public record RecommendationOverviewResponseDto(
        LocalDate dataReferencia,
        FinancialPanoramaDto panoramaAtual,
        List<RecommendationReasonDto> alertas,
        List<WishlistReadinessDto> desejosAvaliados
) {
}
