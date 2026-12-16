package peres.lucas.apifinanceira.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Retrato financeiro consolidado do usuário em uma data de referência.
 */
public record FinancialSnapshot(
        LocalDate dataReferencia,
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
