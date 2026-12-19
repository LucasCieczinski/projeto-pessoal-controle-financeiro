package peres.lucas.apifinanceira.domain.service;

import org.junit.jupiter.api.Test;
import peres.lucas.apifinanceira.domain.exception.InvalidRequestException;
import peres.lucas.apifinanceira.domain.model.CreditCard;
import peres.lucas.apifinanceira.domain.model.Debt;
import peres.lucas.apifinanceira.domain.model.DebtStatus;
import peres.lucas.apifinanceira.domain.model.FinancialSnapshot;
import peres.lucas.apifinanceira.domain.model.Goal;
import peres.lucas.apifinanceira.domain.model.GoalStatus;
import peres.lucas.apifinanceira.domain.model.Income;
import peres.lucas.apifinanceira.domain.model.IncomeSourceType;
import peres.lucas.apifinanceira.domain.model.PaymentMethod;
import peres.lucas.apifinanceira.domain.model.PurchaseSimulationInput;
import peres.lucas.apifinanceira.domain.model.PurchaseSimulationResult;
import peres.lucas.apifinanceira.domain.model.ReasonSeverity;
import peres.lucas.apifinanceira.domain.model.RecommendationReason;
import peres.lucas.apifinanceira.domain.model.RecommendationVerdict;
import peres.lucas.apifinanceira.domain.model.RecurringExpense;
import peres.lucas.apifinanceira.domain.model.WishlistItem;
import peres.lucas.apifinanceira.domain.model.WishlistPriority;
import peres.lucas.apifinanceira.domain.model.WishlistReadiness;
import peres.lucas.apifinanceira.domain.model.WishlistStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PurchaseRecommendationEngineTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final LocalDate REF_DATE = LocalDate.of(2026, 12, 15);

    private final PurchaseRecommendationEngine engine = new PurchaseRecommendationEngine();

    @Test
    void compraAVistaSaudavelPreservaReservaMinimaEMelhorCartao() {
        FinancialSnapshot snapshot = engine.buildSnapshot(
                REF_DATE,
                new BigDecimal("6500.00"),
                BigDecimal.ZERO,
                List.of(new Income(UUID.randomUUID(), USER_ID, "Salário", new BigDecimal("5000.00"), true),
                        new Income(UUID.randomUUID(), USER_ID, "Antigo", new BigDecimal("1000.00"), false)),
                List.of(new RecurringExpense(UUID.randomUUID(), USER_ID, "Aluguel", new BigDecimal("1800.00"), 5, true),
                        new RecurringExpense(UUID.randomUUID(), USER_ID, "Pausado", new BigDecimal("300.00"), 10, false)),
                List.of(new Debt(UUID.randomUUID(), USER_ID, "Notebook", new BigDecimal("2400.00"), 12, 2, DebtStatus.ABERTA),
                        new Debt(UUID.randomUUID(), USER_ID, "Quitada", new BigDecimal("500.00"), 2, 2, DebtStatus.QUITADA)),
                List.of(new Goal(UUID.randomUUID(), USER_ID, "Reserva", new BigDecimal("3000.00"), new BigDecimal("1500.00"),
                        LocalDate.of(2027, 2, 15), GoalStatus.EM_ANDAMENTO, LocalDateTime.now())),
                List.of(
                        new CreditCard(UUID.randomUUID(), USER_ID, "Cartão A", new BigDecimal("4000.00"), 20, 28),
                        new CreditCard(UUID.randomUUID(), USER_ID, "Cartão B", new BigDecimal("6000.00"), 10, 22)
                )
        );

        assertThat(snapshot.caixaLivre()).isEqualByComparingTo("5000.00");
        assertThat(snapshot.reservaMinimaRecomendada()).isEqualByComparingTo("1800.00");
        assertThat(snapshot.rendaMensalBase()).isEqualByComparingTo("5000.00");
        assertThat(snapshot.origemRenda()).isEqualTo(IncomeSourceType.RENDAS_ATIVAS);
        assertThat(snapshot.parcelasDividasMensais()).isEqualByComparingTo("200.00");
        assertThat(snapshot.aporteMensalMetas()).isEqualByComparingTo("500.00");
        assertThat(snapshot.margemMensalLivre()).isEqualByComparingTo("3000.00");
        assertThat(snapshot.margemMensalAposMetas()).isEqualByComparingTo("2500.00");
        assertThat(snapshot.comprometimentoAtualPct()).isEqualByComparingTo("40.00");

        PurchaseSimulationResult result = engine.simulate(
                snapshot,
                new PurchaseSimulationInput("Monitor 27", new BigDecimal("1200.00"), PaymentMethod.A_VISTA, 1, null, false),
                List.of(
                        new CreditCard(UUID.randomUUID(), USER_ID, "Cartão A", new BigDecimal("4000.00"), 20, 28),
                        new CreditCard(UUID.randomUUID(), USER_ID, "Cartão B", new BigDecimal("6000.00"), 10, 22)
                ),
                null
        );

        assertThat(result.veredito()).isEqualTo(RecommendationVerdict.COMPRAR_A_VISTA);
        assertThat(result.scoreSaudeCompra()).isEqualTo(100);
        assertThat(result.mesesParaEconomizar()).isZero();
        assertThat(result.impactoFinanceiro().caixaLivreDepoisAvista()).isEqualByComparingTo("3800.00");
        assertThat(result.melhorCartao()).isNotNull();
        assertThat(result.melhorCartao().nomeCartao()).isEqualTo("Cartão B");
        assertThat(result.melhorCartao().melhorDiaCompra()).isEqualTo(11);
        assertThat(result.cenariosAlternativos()).hasSize(3);
    }

    @Test
    void compraParceladaViavelQuandoAVistaFaltaCaixaMasParcelaCabeNoMes() {
        FinancialSnapshot snapshot = engine.buildSnapshot(
                REF_DATE,
                new BigDecimal("3000.00"),
                BigDecimal.ZERO,
                List.of(new Income(UUID.randomUUID(), USER_ID, "Salário", new BigDecimal("5000.00"), true)),
                List.of(new RecurringExpense(UUID.randomUUID(), USER_ID, "Fixos", new BigDecimal("1800.00"), 5, true)),
                List.of(new Debt(UUID.randomUUID(), USER_ID, "Financiamento", new BigDecimal("4800.00"), 12, 3, DebtStatus.ABERTA)),
                List.of(),
                List.of()
        );

        PurchaseSimulationResult result = engine.simulate(
                snapshot,
                new PurchaseSimulationInput("Notebook", new BigDecimal("3200.00"), PaymentMethod.PARCELADO, 10, null, false),
                List.of(),
                null
        );

        assertThat(result.veredito()).isEqualTo(RecommendationVerdict.COMPRAR_PARCELADO);
        assertThat(result.valorParcela()).isEqualByComparingTo("320.00");
        assertThat(result.impactoFinanceiro().comprometimentoAtualPct()).isEqualByComparingTo("44.00");
        assertThat(result.impactoFinanceiro().comprometimentoProjetadoPct()).isEqualByComparingTo("50.40");
        assertThat(result.mesesParaEconomizar()).isEqualTo(1);
    }

    @Test
    void compraAVistaSemCaixaSugereParcelamentoQuando6xEhSaudavel() {
        FinancialSnapshot snapshot = engine.buildSnapshot(
                REF_DATE,
                new BigDecimal("1000.00"),
                BigDecimal.ZERO,
                List.of(new Income(UUID.randomUUID(), USER_ID, "Salário", new BigDecimal("6000.00"), true)),
                List.of(new RecurringExpense(UUID.randomUUID(), USER_ID, "Fixos", new BigDecimal("2000.00"), 5, true)),
                List.of(),
                List.of(),
                List.of()
        );

        PurchaseSimulationResult result = engine.simulate(
                snapshot,
                new PurchaseSimulationInput("Cadeira", new BigDecimal("1800.00"), PaymentMethod.A_VISTA, 1, null, false),
                List.of(),
                null
        );

        assertThat(result.veredito()).isEqualTo(RecommendationVerdict.COMPRAR_PARCELADO);
        assertThat(result.mesesParaEconomizar()).isEqualTo(1);
    }

    @Test
    void compraComCautelaPorComprometimentoEntre70E85EPorAbaixoDaReserva() {
        FinancialSnapshot snapshot = engine.buildSnapshot(
                REF_DATE,
                new BigDecimal("2500.00"),
                BigDecimal.ZERO,
                List.of(new Income(UUID.randomUUID(), USER_ID, "Salário", new BigDecimal("4000.00"), true)),
                List.of(new RecurringExpense(UUID.randomUUID(), USER_ID, "Fixos", new BigDecimal("2600.00"), 5, true)),
                List.of(),
                List.of(),
                List.of()
        );

        // 2600 + 500 = 3100 -> 77.50% (faixa 70% - 85%)
        PurchaseSimulationResult parceladoCautela = engine.simulate(
                snapshot,
                new PurchaseSimulationInput("Curso", new BigDecimal("3000.00"), PaymentMethod.PARCELADO, 6, null, false),
                List.of(),
                null
        );
        assertThat(parceladoCautela.veredito()).isEqualTo(RecommendationVerdict.COMPRAR_COM_CAUTELA);
        assertThat(parceladoCautela.impactoFinanceiro().comprometimentoProjetadoPct()).isEqualByComparingTo("77.50");

        // À vista de 1000 deixa 1500 < reservaMinima (2600) -> COMPRAR_COM_CAUTELA
        PurchaseSimulationResult avistaCautela = engine.simulate(
                snapshot,
                new PurchaseSimulationInput("Fone", new BigDecimal("1000.00"), PaymentMethod.A_VISTA, 1, null, false),
                List.of(),
                null
        );
        assertThat(avistaCautela.veredito()).isEqualTo(RecommendationVerdict.COMPRAR_COM_CAUTELA);
        assertThat(avistaCautela.scoreSaudeCompra()).isEqualTo(80);
    }

    @Test
    void dividaAtrasadaBloqueiaCompraEmAguardarEEmiteAlerta() {
        FinancialSnapshot snapshot = engine.buildSnapshot(
                REF_DATE,
                new BigDecimal("10000.00"),
                BigDecimal.ZERO,
                List.of(new Income(UUID.randomUUID(), USER_ID, "Salário", new BigDecimal("8000.00"), true)),
                List.of(new RecurringExpense(UUID.randomUUID(), USER_ID, "Fixos", new BigDecimal("2000.00"), 5, true)),
                List.of(new Debt(UUID.randomUUID(), USER_ID, "Cartão antigo", new BigDecimal("500.00"), null, 0, DebtStatus.ATRASADA)),
                List.of(),
                List.of()
        );

        assertThat(snapshot.possuiDividaAtrasada()).isTrue();
        assertThat(snapshot.dividasAtrasadasCount()).isEqualTo(1);
        assertThat(engine.buildOverviewAlerts(snapshot))
                .extracting(RecommendationReason::codigo)
                .contains("DIVIDA_ATRASADA");

        PurchaseSimulationResult result = engine.simulate(
                snapshot,
                new PurchaseSimulationInput("TV", new BigDecimal("1500.00"), PaymentMethod.A_VISTA, 1, null, false),
                List.of(),
                null
        );

        assertThat(result.veredito()).isEqualTo(RecommendationVerdict.AGUARDAR);
        assertThat(result.motivos()).anyMatch(m -> m.severidade() == ReasonSeverity.BLOQUEIO && "DIVIDA_ATRASADA".equals(m.codigo()));
    }

    @Test
    void bloqueiaQuandoCartaoSelecionadoNaoComportaOuComprometimentoExcede85() {
        CreditCard smallCard = new CreditCard(UUID.randomUUID(), USER_ID, "Limite Baixo", new BigDecimal("1000.00"), 31, 7);
        FinancialSnapshot snapshot = engine.buildSnapshot(
                REF_DATE,
                new BigDecimal("1000.00"),
                BigDecimal.ZERO,
                List.of(new Income(UUID.randomUUID(), USER_ID, "Salário", new BigDecimal("3000.00"), true)),
                List.of(new RecurringExpense(UUID.randomUUID(), USER_ID, "Fixos", new BigDecimal("2200.00"), 5, true)),
                List.of(),
                List.of(),
                List.of(smallCard)
        );

        PurchaseSimulationResult cardTooSmall = engine.simulate(
                snapshot,
                new PurchaseSimulationInput("Geladeira", new BigDecimal("1800.00"), PaymentMethod.CARTAO_CREDITO, 6, smallCard.getId(), false),
                List.of(smallCard),
                smallCard
        );

        assertThat(cardTooSmall.veredito()).isEqualTo(RecommendationVerdict.AGUARDAR);
        assertThat(cardTooSmall.motivos()).anyMatch(m -> "LIMITE_CARTAO_INSUFICIENTE".equals(m.codigo()));

        // Comprometimento > 85% (2200 + 600 = 2800 / 3000 = 93.33%)
        PurchaseSimulationResult highCommitment = engine.simulate(
                snapshot,
                new PurchaseSimulationInput("Viagem", new BigDecimal("1800.00"), PaymentMethod.PARCELADO, 3, null, false),
                List.of(smallCard),
                null
        );
        assertThat(highCommitment.veredito()).isEqualTo(RecommendationVerdict.AGUARDAR);
        assertThat(highCommitment.impactoFinanceiro().comprometimentoProjetadoPct()).isEqualByComparingTo("93.33");
    }

    @Test
    void trataUsuarioSemDadosSaldoNegativoDizimaPeriodicaFevereiroEPrazoVencido() {
        // Usuário totalmente vazio -> zero ArithmeticException
        FinancialSnapshot empty = engine.buildSnapshot(REF_DATE, null, null, null, null, null, null, null);
        assertThat(empty.origemRenda()).isEqualTo(IncomeSourceType.SEM_DADOS);
        assertThat(empty.caixaLivre()).isEqualByComparingTo("0.00");
        assertThat(empty.comprometimentoAtualPct()).isEqualByComparingTo("0.00");
        assertThat(engine.buildOverviewAlerts(empty))
                .extracting(RecommendationReason::codigo)
                .contains("SEM_RENDA_BASE");

        PurchaseSimulationResult emptySim = engine.simulate(
                empty,
                new PurchaseSimulationInput("Item", new BigDecimal("100.00"), PaymentMethod.A_VISTA, 1, null, false),
                List.of(),
                null
        );
        assertThat(emptySim.veredito()).isEqualTo(RecommendationVerdict.AGUARDAR);
        assertThat(emptySim.mesesParaEconomizar()).isNull();

        // Saldo negativo + fallback 3 meses + meta vencida + cartão dia 31 em fevereiro não bissexto
        LocalDate febDate = LocalDate.of(2026, 2, 15);
        CreditCard card31 = new CreditCard(UUID.randomUUID(), USER_ID, "Dia 31", new BigDecimal("5000.00"), 31, 10);
        Goal expiredGoal = new Goal(UUID.randomUUID(), USER_ID, "Meta vencida", new BigDecimal("1000.00"),
                new BigDecimal("400.00"), LocalDate.of(2026, 1, 10), GoalStatus.EM_ANDAMENTO, LocalDateTime.now());

        FinancialSnapshot fallbackSnapshot = engine.buildSnapshot(
                febDate,
                new BigDecimal("-250.00"),
                new BigDecimal("4000.00"),
                List.of(),
                List.of(),
                List.of(),
                List.of(expiredGoal),
                List.of(card31)
        );

        assertThat(fallbackSnapshot.caixaLivre()).isEqualByComparingTo("0.00");
        assertThat(fallbackSnapshot.origemRenda()).isEqualTo(IncomeSourceType.HISTORICO_MOVIMENTACOES);
        assertThat(fallbackSnapshot.reservaMinimaRecomendada()).isEqualByComparingTo("800.00"); // 20% de 4000
        assertThat(fallbackSnapshot.aporteMensalMetas()).isEqualByComparingTo("600.00"); // 600 / 1 mes

        PurchaseSimulationResult dizimaResult = engine.simulate(
                fallbackSnapshot,
                new PurchaseSimulationInput("Notebook", new BigDecimal("1000.00"), PaymentMethod.CARTAO_CREDITO, 3, null, true),
                List.of(card31),
                null
        );
        assertThat(dizimaResult.valorParcela()).isEqualByComparingTo("333.33");
        assertThat(dizimaResult.melhorCartao()).isNotNull();
        assertThat(dizimaResult.melhorCartao().melhorDiaCompra()).isEqualTo(1);
        assertThat(dizimaResult.melhorCartao().diasAteVencimentoEstimado()).isPositive();
        assertThat(dizimaResult.veredito()).isEqualTo(RecommendationVerdict.COMPRAR_COM_CAUTELA);
    }

    @Test
    void avaliaProntidaoDaListaDeDesejosOrdenadaPorPrioridadeEValor() {
        FinancialSnapshot snapshot = engine.buildSnapshot(
                REF_DATE,
                new BigDecimal("4000.00"),
                BigDecimal.ZERO,
                List.of(new Income(UUID.randomUUID(), USER_ID, "Salário", new BigDecimal("5000.00"), true)),
                List.of(new RecurringExpense(UUID.randomUUID(), USER_ID, "Fixos", new BigDecimal("1500.00"), 5, true)),
                List.of(),
                List.of(),
                List.of()
        );

        WishlistItem low = new WishlistItem(UUID.randomUUID(), USER_ID, "Mousepad", new BigDecimal("120.00"),
                WishlistPriority.BAIXA, WishlistStatus.DESEJADO, null, LocalDateTime.now());
        WishlistItem highSmall = new WishlistItem(UUID.randomUUID(), USER_ID, "Livro", new BigDecimal("90.00"),
                WishlistPriority.ALTA, WishlistStatus.DESEJADO, null, LocalDateTime.now());
        WishlistItem highBig = new WishlistItem(UUID.randomUUID(), USER_ID, "Notebook", new BigDecimal("3600.00"),
                WishlistPriority.ALTA, WishlistStatus.DESEJADO, null, LocalDateTime.now());
        WishlistItem bought = new WishlistItem(UUID.randomUUID(), USER_ID, "Comprado", new BigDecimal("200.00"),
                WishlistPriority.ALTA, WishlistStatus.COMPRADO, null, LocalDateTime.now());

        List<WishlistReadiness> readiness = engine.evaluateWishlist(snapshot, List.of(low, highBig, bought, highSmall), List.of());

        assertThat(readiness).hasSize(3);
        assertThat(readiness.get(0).nome()).isEqualTo("Livro");
        assertThat(readiness.get(0).vereditoSugerido()).isEqualTo(RecommendationVerdict.COMPRAR_A_VISTA);
        assertThat(readiness.get(1).nome()).isEqualTo("Notebook");
        assertThat(readiness.get(1).melhorFormaPagamento()).isEqualTo(PaymentMethod.PARCELADO);
        assertThat(readiness.get(2).nome()).isEqualTo("Mousepad");
    }

    @Test
    void validaInvariantesDePurchaseSimulationInput() {
        assertThatThrownBy(() -> new PurchaseSimulationInput("   ", BigDecimal.TEN, PaymentMethod.A_VISTA, 1, null, false))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> new PurchaseSimulationInput("Item", BigDecimal.ZERO, PaymentMethod.A_VISTA, 1, null, false))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> new PurchaseSimulationInput("Item", BigDecimal.TEN, PaymentMethod.A_VISTA, 2, null, false))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> new PurchaseSimulationInput("Item", BigDecimal.TEN, PaymentMethod.PARCELADO, 49, null, false))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void evitaOverflowDeIntEmMesesParaEconomizarComMargemMinimaEValorExtremo() {
        FinancialSnapshot snapshot = engine.buildSnapshot(
                REF_DATE,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                List.of(new Income(UUID.randomUUID(), USER_ID, "Renda", new BigDecimal("100.01"), true)),
                List.of(new RecurringExpense(UUID.randomUUID(), USER_ID, "Fixos", new BigDecimal("100.00"), 5, true)),
                List.of(),
                List.of(),
                List.of()
        );

        PurchaseSimulationResult result = engine.simulate(
                snapshot,
                new PurchaseSimulationInput("Imóvel", new BigDecimal("30000000.00"), PaymentMethod.A_VISTA, 1, null, false),
                List.of(),
                null
        );

        assertThat(result.veredito()).isEqualTo(RecommendationVerdict.AGUARDAR);
        assertThat(result.mesesParaEconomizar()).isEqualTo(Integer.MAX_VALUE);
    }
}
