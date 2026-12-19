package peres.lucas.apifinanceira.application.dto;

import peres.lucas.apifinanceira.domain.model.IncomeSourceType;

import java.math.BigDecimal;

public record FinancialPanoramaDto(
        BigDecimal saldoAcumulado,
        BigDecimal totalReservadoMetas,
        BigDecimal caixaLivre,
        BigDecimal reservaMinimaRecomendada,
        BigDecimal rendaMensalBase,
        IncomeSourceType origemRenda,
        BigDecimal gastosFixosMensais,
        BigDecimal parcelasDividasMensais,
        BigDecimal aporteMensalMetas,
        BigDecimal margemMensalLivre,
        BigDecimal margemMensalAposMetas,
        BigDecimal comprometimentoAtualPct,
        boolean possuiDividaAtrasada,
        int dividasAtrasadasCount,
        BigDecimal limiteTotalCartoes
) {
}
