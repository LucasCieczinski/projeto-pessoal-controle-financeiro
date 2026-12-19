package peres.lucas.apifinanceira.domain.service;

import peres.lucas.apifinanceira.domain.model.CardSuggestion;
import peres.lucas.apifinanceira.domain.model.CreditCard;
import peres.lucas.apifinanceira.domain.model.Debt;
import peres.lucas.apifinanceira.domain.model.DebtStatus;
import peres.lucas.apifinanceira.domain.model.FinancialImpact;
import peres.lucas.apifinanceira.domain.model.FinancialSnapshot;
import peres.lucas.apifinanceira.domain.model.Goal;
import peres.lucas.apifinanceira.domain.model.GoalStatus;
import peres.lucas.apifinanceira.domain.model.Income;
import peres.lucas.apifinanceira.domain.model.IncomeSourceType;
import peres.lucas.apifinanceira.domain.model.PaymentMethod;
import peres.lucas.apifinanceira.domain.model.PurchaseScenario;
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
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Motor determinístico e puro de recomendação de compra (100% Java sem frameworks).
 * <p>
 * Cruza caixa realizado, rendas, gastos recorrentes, dívidas, cartões, metas e desejos
 * para produzir vereditos explicáveis em {@link BigDecimal}.
 */
public class PurchaseRecommendationEngine {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal CEM = new BigDecimal("100.00");
    private static final BigDecimal LIMITE_COMPROMETIMENTO_SAUDAVEL = new BigDecimal("70.00");
    private static final BigDecimal LIMITE_COMPROMETIMENTO_CRITICO = new BigDecimal("85.00");
    private static final BigDecimal PERCENTUAL_RESERVA_SEM_FIXOS = new BigDecimal("0.20");
    private static final int PARCELAS_SUGESTAO_PADRAO = 6;
    private static final Locale LOCALE_PT_BR = Locale.forLanguageTag("pt-BR");

    public FinancialSnapshot buildSnapshot(LocalDate referencia,
                                           BigDecimal saldoAcumulado,
                                           BigDecimal mediaEntradas3Meses,
                                           List<Income> incomes,
                                           List<RecurringExpense> recurringExpenses,
                                           List<Debt> debts,
                                           List<Goal> goals,
                                           List<CreditCard> cards) {
        LocalDate dataRef = Objects.requireNonNull(referencia, "Data de referência é obrigatória");
        BigDecimal saldo = money(saldoAcumulado);
        BigDecimal totalMetas = sumActiveGoalsBalance(goals);
        BigDecimal aporteMetas = sumMonthlyGoalsContribution(dataRef, goals);
        BigDecimal caixaLivre = money(saldo.subtract(totalMetas).max(ZERO));

        BigDecimal rendaAtiva = sumActiveIncomes(incomes);
        BigDecimal mediaHistorica = money(mediaEntradas3Meses);
        BigDecimal rendaBase;
        IncomeSourceType origemRenda;
        if (rendaAtiva.compareTo(ZERO) > 0) {
            rendaBase = rendaAtiva;
            origemRenda = IncomeSourceType.RENDAS_ATIVAS;
        } else if (mediaHistorica.compareTo(ZERO) > 0) {
            rendaBase = mediaHistorica;
            origemRenda = IncomeSourceType.HISTORICO_MOVIMENTACOES;
        } else {
            rendaBase = ZERO;
            origemRenda = IncomeSourceType.SEM_DADOS;
        }

        BigDecimal gastosFixos = sumActiveRecurringExpenses(recurringExpenses);
        DebtTotals debtTotals = summarizeDebts(debts);
        BigDecimal reservaMinima = computeMinimumReserve(gastosFixos, rendaBase);

        BigDecimal compromissos = money(gastosFixos.add(debtTotals.monthlyInstallments()));
        BigDecimal margemLivre = money(rendaBase.subtract(compromissos));
        BigDecimal margemAposMetas = money(margemLivre.subtract(aporteMetas));
        BigDecimal comprometimentoAtual = computeCommitmentPct(compromissos, rendaBase);
        BigDecimal limiteTotalCartoes = sumCardLimits(cards);

        return new FinancialSnapshot(
                dataRef,
                saldo,
                totalMetas,
                caixaLivre,
                reservaMinima,
                rendaBase,
                origemRenda,
                gastosFixos,
                debtTotals.monthlyInstallments(),
                aporteMetas,
                margemLivre,
                margemAposMetas,
                comprometimentoAtual,
                debtTotals.overdueCount() > 0,
                debtTotals.overdueCount(),
                limiteTotalCartoes
        );
    }

    public List<RecommendationReason> buildOverviewAlerts(FinancialSnapshot snapshot) {
        List<RecommendationReason> alerts = new ArrayList<>();
        if (snapshot.possuiDividaAtrasada()) {
            alerts.add(new RecommendationReason(
                    ReasonSeverity.BLOQUEIO,
                    "DIVIDA_ATRASADA",
                    "Você possui " + snapshot.dividasAtrasadasCount()
                            + (snapshot.dividasAtrasadasCount() == 1 ? " dívida atrasada" : " dívidas atrasadas")
                            + ". Regularize as pendências antes de assumir novas compras."
            ));
        }
        if (snapshot.saldoAcumulado().compareTo(ZERO) < 0) {
            alerts.add(new RecommendationReason(
                    ReasonSeverity.BLOQUEIO,
                    "SALDO_NEGATIVO",
                    "Seu saldo realizado acumulado está negativo em " + formatCurrency(snapshot.saldoAcumulado()) + "."
            ));
        }
        if (snapshot.origemRenda() == IncomeSourceType.SEM_DADOS) {
            alerts.add(new RecommendationReason(
                    ReasonSeverity.ATENCAO,
                    "SEM_RENDA_BASE",
                    "Nenhuma fonte de renda ativa ou entrada recente foi encontrada. Cadastre suas rendas em Planejamento."
            ));
        } else if (snapshot.origemRenda() == IncomeSourceType.HISTORICO_MOVIMENTACOES) {
            alerts.add(new RecommendationReason(
                    ReasonSeverity.ATENCAO,
                    "RENDA_ESTIMADA_HISTORICO",
                    "Sem rendas ativas em Planejamento; usando a média de entradas dos últimos 3 meses ("
                            + formatCurrency(snapshot.rendaMensalBase()) + ")."
            ));
        }
        if (snapshot.comprometimentoAtualPct().compareTo(LIMITE_COMPROMETIMENTO_CRITICO) > 0) {
            alerts.add(new RecommendationReason(
                    ReasonSeverity.BLOQUEIO,
                    "COMPROMETIMENTO_CRITICO",
                    "Comprometimento mensal atual em " + formatPercent(snapshot.comprometimentoAtualPct())
                            + " (acima do teto crítico de 85,00%)."
            ));
        } else if (snapshot.comprometimentoAtualPct().compareTo(LIMITE_COMPROMETIMENTO_SAUDAVEL) > 0) {
            alerts.add(new RecommendationReason(
                    ReasonSeverity.ATENCAO,
                    "COMPROMETIMENTO_ELEVADO",
                    "Comprometimento mensal atual em " + formatPercent(snapshot.comprometimentoAtualPct())
                            + " (faixa de atenção entre 70% e 85%)."
            ));
        }
        return List.copyOf(alerts);
    }

    public PurchaseSimulationResult simulate(FinancialSnapshot snapshot,
                                             PurchaseSimulationInput input,
                                             List<CreditCard> cards,
                                             CreditCard selectedCard) {
        Objects.requireNonNull(snapshot, "Panorama financeiro é obrigatório");
        Objects.requireNonNull(input, "Entrada da simulação é obrigatória");

        BigDecimal valor = money(input.valor());
        BigDecimal caixaDisponivel = input.considerarSaldoMetas()
                ? money(snapshot.saldoAcumulado().max(ZERO))
                : snapshot.caixaLivre();

        BigDecimal valorParcela = divideMoney(valor, input.parcelas());
        BigDecimal novaParcelaMensal = input.formaPagamento() == PaymentMethod.A_VISTA ? ZERO : valorParcela;
        BigDecimal caixaDepoisAvista = money(caixaDisponivel.subtract(valor));
        BigDecimal margemDepois = money(snapshot.margemMensalLivre().subtract(novaParcelaMensal));
        BigDecimal compromissosProjetados = money(
                snapshot.gastosFixosMensais()
                        .add(snapshot.parcelasDividasMensais())
                        .add(novaParcelaMensal)
        );
        BigDecimal comprometimentoProjetado = computeCommitmentPct(compromissosProjetados, snapshot.rendaMensalBase());

        Integer mesesParaEconomizar = computeMonthsToSave(snapshot, caixaDisponivel, valor);
        CardEvaluation cardEvaluation = evaluateCards(snapshot.dataReferencia(), valor, cards, selectedCard);

        boolean avistaComReserva = caixaDisponivel.compareTo(valor.add(snapshot.reservaMinimaRecomendada())) >= 0;
        boolean avistaCobreSemReserva = caixaDisponivel.compareTo(valor) >= 0;

        RecommendationVerdict veredito = decideVerdict(
                snapshot,
                input,
                valor,
                novaParcelaMensal,
                comprometimentoProjetado,
                caixaDisponivel,
                avistaComReserva,
                avistaCobreSemReserva,
                cardEvaluation
        );

        int score = calculateScore(
                snapshot,
                input,
                valor,
                novaParcelaMensal,
                comprometimentoProjetado,
                avistaComReserva,
                avistaCobreSemReserva,
                cardEvaluation
        );

        List<RecommendationReason> motivos = buildSimulationReasons(
                snapshot,
                input,
                valor,
                valorParcela,
                novaParcelaMensal,
                comprometimentoProjetado,
                caixaDisponivel,
                avistaComReserva,
                avistaCobreSemReserva,
                mesesParaEconomizar,
                cardEvaluation
        );

        List<PurchaseScenario> cenarios = buildAlternativeScenarios(
                snapshot,
                input,
                valor,
                caixaDisponivel,
                avistaComReserva,
                avistaCobreSemReserva,
                mesesParaEconomizar
        );

        FinancialImpact impact = new FinancialImpact(
                caixaDisponivel,
                caixaDepoisAvista,
                snapshot.margemMensalLivre(),
                margemDepois,
                snapshot.comprometimentoAtualPct(),
                comprometimentoProjetado
        );

        String titulo = verdictTitle(veredito);
        String resumo = buildVerdictSummary(
                veredito,
                input,
                valor,
                valorParcela,
                comprometimentoProjetado,
                mesesParaEconomizar,
                cardEvaluation
        );

        return new PurchaseSimulationResult(
                input.descricao(),
                valor,
                input.formaPagamento(),
                input.parcelas(),
                valorParcela,
                input.considerarSaldoMetas(),
                veredito,
                score,
                titulo,
                resumo,
                mesesParaEconomizar,
                motivos,
                impact,
                cenarios,
                cardEvaluation.suggestion(),
                snapshot
        );
    }

    public List<WishlistReadiness> evaluateWishlist(FinancialSnapshot snapshot,
                                                    List<WishlistItem> items,
                                                    List<CreditCard> cards) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        return items.stream()
                .filter(item -> item.getStatus() == WishlistStatus.DESEJADO)
                .sorted(Comparator
                        .comparingInt((WishlistItem item) -> priorityRank(item.getPrioridade()))
                        .thenComparing(WishlistItem::getValorEstimado))
                .map(item -> evaluateWishlistItem(snapshot, item, cards))
                .toList();
    }

    private WishlistReadiness evaluateWishlistItem(FinancialSnapshot snapshot,
                                                   WishlistItem item,
                                                   List<CreditCard> cards) {
        PurchaseSimulationResult cashResult = simulate(
                snapshot,
                new PurchaseSimulationInput(item.getNome(), item.getValorEstimado(), PaymentMethod.A_VISTA, 1, null, false),
                cards,
                null
        );
        if (cashResult.veredito() == RecommendationVerdict.COMPRAR_A_VISTA) {
            return new WishlistReadiness(
                    item.getId(),
                    item.getNome(),
                    item.getValorEstimado(),
                    item.getPrioridade(),
                    cashResult.veredito(),
                    cashResult.scoreSaudeCompra(),
                    PaymentMethod.A_VISTA,
                    cashResult.mesesParaEconomizar(),
                    cashResult.resumo()
            );
        }

        PurchaseSimulationResult installmentResult = simulate(
                snapshot,
                new PurchaseSimulationInput(
                        item.getNome(),
                        item.getValorEstimado(),
                        PaymentMethod.PARCELADO,
                        PARCELAS_SUGESTAO_PADRAO,
                        null,
                        false
                ),
                cards,
                null
        );

        boolean chooseInstallment = verdictRank(installmentResult.veredito()) < verdictRank(cashResult.veredito())
                || (verdictRank(installmentResult.veredito()) == verdictRank(cashResult.veredito())
                && installmentResult.scoreSaudeCompra() > cashResult.scoreSaudeCompra());

        PurchaseSimulationResult chosen = chooseInstallment ? installmentResult : cashResult;
        PaymentMethod bestMethod = chooseInstallment ? PaymentMethod.PARCELADO : PaymentMethod.A_VISTA;
        return new WishlistReadiness(
                item.getId(),
                item.getNome(),
                item.getValorEstimado(),
                item.getPrioridade(),
                chosen.veredito(),
                chosen.scoreSaudeCompra(),
                bestMethod,
                chosen.mesesParaEconomizar(),
                chosen.resumo()
        );
    }

    private RecommendationVerdict decideVerdict(FinancialSnapshot snapshot,
                                                PurchaseSimulationInput input,
                                                BigDecimal valor,
                                                BigDecimal novaParcelaMensal,
                                                BigDecimal comprometimentoProjetado,
                                                BigDecimal caixaDisponivel,
                                                boolean avistaComReserva,
                                                boolean avistaCobreSemReserva,
                                                CardEvaluation cardEvaluation) {
        if (snapshot.possuiDividaAtrasada()) {
            return RecommendationVerdict.AGUARDAR;
        }
        if (input.formaPagamento() == PaymentMethod.CARTAO_CREDITO && !cardEvaluation.cardCoversPurchase()) {
            return RecommendationVerdict.AGUARDAR;
        }

        boolean incompletePlanning = snapshot.origemRenda() != IncomeSourceType.RENDAS_ATIVAS
                || input.considerarSaldoMetas();

        if (input.formaPagamento() == PaymentMethod.A_VISTA) {
            if (avistaComReserva && snapshot.margemMensalLivre().compareTo(ZERO) >= 0) {
                return incompletePlanning
                        ? RecommendationVerdict.COMPRAR_COM_CAUTELA
                        : RecommendationVerdict.COMPRAR_A_VISTA;
            }
            if (avistaCobreSemReserva) {
                return RecommendationVerdict.COMPRAR_COM_CAUTELA;
            }
            if (snapshot.rendaMensalBase().compareTo(ZERO) == 0) {
                return RecommendationVerdict.AGUARDAR;
            }
            BigDecimal parcelaAlt = divideMoney(valor, PARCELAS_SUGESTAO_PADRAO);
            BigDecimal compAlt = computeCommitmentPct(
                    snapshot.gastosFixosMensais().add(snapshot.parcelasDividasMensais()).add(parcelaAlt),
                    snapshot.rendaMensalBase()
            );
            if (snapshot.margemMensalLivre().compareTo(parcelaAlt) >= 0
                    && compAlt.compareTo(LIMITE_COMPROMETIMENTO_SAUDAVEL) <= 0
                    && snapshot.margemMensalAposMetas().compareTo(parcelaAlt) >= 0) {
                return incompletePlanning
                        ? RecommendationVerdict.COMPRAR_COM_CAUTELA
                        : RecommendationVerdict.COMPRAR_PARCELADO;
            }
            return RecommendationVerdict.AGUARDAR;
        }

        if (snapshot.margemMensalLivre().compareTo(novaParcelaMensal) < 0
                || comprometimentoProjetado.compareTo(LIMITE_COMPROMETIMENTO_CRITICO) > 0) {
            return RecommendationVerdict.AGUARDAR;
        }
        if (comprometimentoProjetado.compareTo(LIMITE_COMPROMETIMENTO_SAUDAVEL) > 0
                || snapshot.margemMensalAposMetas().compareTo(novaParcelaMensal) < 0
                || incompletePlanning) {
            return RecommendationVerdict.COMPRAR_COM_CAUTELA;
        }
        return RecommendationVerdict.COMPRAR_PARCELADO;
    }

    private int calculateScore(FinancialSnapshot snapshot,
                               PurchaseSimulationInput input,
                               BigDecimal valor,
                               BigDecimal novaParcelaMensal,
                               BigDecimal comprometimentoProjetado,
                               boolean avistaComReserva,
                               boolean avistaCobreSemReserva,
                               CardEvaluation cardEvaluation) {
        int score = 100;
        if (snapshot.possuiDividaAtrasada()) {
            score -= 45;
        }
        if (input.formaPagamento() == PaymentMethod.A_VISTA) {
            if (!avistaCobreSemReserva) {
                score -= 30;
            } else if (!avistaComReserva) {
                score -= 20;
            }
        }
        if (comprometimentoProjetado.compareTo(LIMITE_COMPROMETIMENTO_CRITICO) > 0) {
            score -= 35;
        } else if (comprometimentoProjetado.compareTo(LIMITE_COMPROMETIMENTO_SAUDAVEL) > 0) {
            score -= 15;
        }
        if (input.formaPagamento() != PaymentMethod.A_VISTA) {
            if (snapshot.margemMensalLivre().compareTo(novaParcelaMensal) < 0) {
                score -= 15;
            } else if (snapshot.margemMensalAposMetas().compareTo(novaParcelaMensal) < 0) {
                score -= 10;
            }
        }
        if (input.considerarSaldoMetas() || snapshot.origemRenda() != IncomeSourceType.RENDAS_ATIVAS) {
            score -= 10;
        }
        if (input.formaPagamento() == PaymentMethod.CARTAO_CREDITO && !cardEvaluation.cardCoversPurchase()) {
            score -= 25;
        }
        return Math.clamp(score, 0, 100);
    }

    private List<RecommendationReason> buildSimulationReasons(FinancialSnapshot snapshot,
                                                              PurchaseSimulationInput input,
                                                              BigDecimal valor,
                                                              BigDecimal valorParcela,
                                                              BigDecimal novaParcelaMensal,
                                                              BigDecimal comprometimentoProjetado,
                                                              BigDecimal caixaDisponivel,
                                                              boolean avistaComReserva,
                                                              boolean avistaCobreSemReserva,
                                                              Integer mesesParaEconomizar,
                                                              CardEvaluation cardEvaluation) {
        List<RecommendationReason> motivos = new ArrayList<>();

        if (snapshot.possuiDividaAtrasada()) {
            motivos.add(new RecommendationReason(
                    ReasonSeverity.BLOQUEIO,
                    "DIVIDA_ATRASADA",
                    "Há " + snapshot.dividasAtrasadasCount()
                            + (snapshot.dividasAtrasadasCount() == 1 ? " dívida em atraso" : " dívidas em atraso")
                            + ". Priorize a regularização antes de novos gastos."
            ));
        }

        if (input.considerarSaldoMetas() && snapshot.totalReservadoMetas().compareTo(ZERO) > 0) {
            motivos.add(new RecommendationReason(
                    ReasonSeverity.ATENCAO,
                    "USO_RESERVA_METAS",
                    "A simulação está considerando os " + formatCurrency(snapshot.totalReservadoMetas())
                            + " acumulados no seu Cofrinho de Metas."
            ));
        }

        if (snapshot.origemRenda() == IncomeSourceType.HISTORICO_MOVIMENTACOES) {
            motivos.add(new RecommendationReason(
                    ReasonSeverity.ATENCAO,
                    "RENDA_ESTIMADA_HISTORICO",
                    "Como não há rendas ativas em Planejamento, a base mensal usou a média de entradas dos últimos 3 meses ("
                            + formatCurrency(snapshot.rendaMensalBase()) + ")."
            ));
        } else if (snapshot.origemRenda() == IncomeSourceType.SEM_DADOS) {
            motivos.add(new RecommendationReason(
                    ReasonSeverity.ATENCAO,
                    "SEM_RENDA_BASE",
                    "Nenhuma renda ativa ou entrada recente foi informada para compor sua margem mensal."
            ));
        }

        if (avistaComReserva) {
            motivos.add(new RecommendationReason(
                    ReasonSeverity.POSITIVO,
                    "CAIXA_LIVRE_SUFICIENTE",
                    "Seu caixa disponível (" + formatCurrency(caixaDisponivel) + ") cobre o valor à vista e ainda mantém a reserva mínima de "
                            + formatCurrency(snapshot.reservaMinimaRecomendada()) + "."
            ));
        } else if (avistaCobreSemReserva) {
            motivos.add(new RecommendationReason(
                    ReasonSeverity.ATENCAO,
                    "RESERVA_MINIMA_AVISTA",
                    "Pagar à vista deixaria seu caixa livre abaixo da reserva mínima recomendada de "
                            + formatCurrency(snapshot.reservaMinimaRecomendada()) + "."
            ));
        } else {
            String savingHint = mesesParaEconomizar == null
                    ? " Hoje não há sobra mensal livre para poupar essa diferença."
                    : " Poupando sua sobra mensal, você alcança esse valor com reserva em " + mesesParaEconomizar + " mês(es).";
            motivos.add(new RecommendationReason(
                    ReasonSeverity.ATENCAO,
                    "CAIXA_INSUFICIENTE_AVISTA",
                    "O valor de " + formatCurrency(valor) + " supera o caixa disponível atual ("
                            + formatCurrency(caixaDisponivel) + ")." + savingHint
            ));
        }

        if (input.formaPagamento() != PaymentMethod.A_VISTA) {
            if (snapshot.margemMensalLivre().compareTo(novaParcelaMensal) < 0) {
                motivos.add(new RecommendationReason(
                        ReasonSeverity.BLOQUEIO,
                        "PARCELA_EXCEDE_MARGEM",
                        "A parcela de " + formatCurrency(valorParcela) + " supera sua margem mensal livre ("
                                + formatCurrency(snapshot.margemMensalLivre()) + ")."
                ));
            } else if (comprometimentoProjetado.compareTo(LIMITE_COMPROMETIMENTO_CRITICO) > 0) {
                motivos.add(new RecommendationReason(
                        ReasonSeverity.BLOQUEIO,
                        "COMPROMETIMENTO_CRITICO",
                        "Com a parcela de " + formatCurrency(valorParcela) + ", o comprometimento vai de "
                                + formatPercent(snapshot.comprometimentoAtualPct()) + " para "
                                + formatPercent(comprometimentoProjetado) + " (acima de 85%)."
                ));
            } else if (comprometimentoProjetado.compareTo(LIMITE_COMPROMETIMENTO_SAUDAVEL) > 0) {
                motivos.add(new RecommendationReason(
                        ReasonSeverity.ATENCAO,
                        "COMPROMETIMENTO_CAUTELA",
                        "O comprometimento mensal sobe de " + formatPercent(snapshot.comprometimentoAtualPct()) + " para "
                                + formatPercent(comprometimentoProjetado) + " (faixa de cautela entre 70% e 85%)."
                ));
            } else {
                motivos.add(new RecommendationReason(
                        ReasonSeverity.POSITIVO,
                        "MARGEM_SAUDAVEL",
                        "Com a parcela de " + formatCurrency(valorParcela) + ", seu comprometimento vai de "
                                + formatPercent(snapshot.comprometimentoAtualPct()) + " para "
                                + formatPercent(comprometimentoProjetado) + " (dentro do teto saudável de 70%)."
                ));
            }

            if (snapshot.aporteMensalMetas().compareTo(ZERO) > 0
                    && snapshot.margemMensalLivre().compareTo(novaParcelaMensal) >= 0
                    && snapshot.margemMensalAposMetas().compareTo(novaParcelaMensal) < 0) {
                motivos.add(new RecommendationReason(
                        ReasonSeverity.ATENCAO,
                        "IMPACTO_METAS",
                        "A parcela cabe na margem livre, mas reduz o ritmo necessário de "
                                + formatCurrency(snapshot.aporteMensalMetas()) + "/mês para suas metas com prazo."
                ));
            }
        }

        if (input.formaPagamento() == PaymentMethod.CARTAO_CREDITO && !cardEvaluation.cardCoversPurchase()) {
            String msg = cardEvaluation.hasAnyCard()
                    ? "O limite nominal cadastrado no cartão não comporta o valor total de " + formatCurrency(valor) + "."
                    : "Nenhum cartão de crédito cadastrado para validar o limite.";
            motivos.add(new RecommendationReason(ReasonSeverity.BLOQUEIO, "LIMITE_CARTAO_INSUFICIENTE", msg));
        } else if (cardEvaluation.suggestion() != null && input.formaPagamento() == PaymentMethod.CARTAO_CREDITO) {
            motivos.add(new RecommendationReason(
                    ReasonSeverity.POSITIVO,
                    "LIMITE_CARTAO_COMPATIVEL",
                    "O cartão " + cardEvaluation.suggestion().nomeCartao() + " comporta a compra no limite nominal cadastrado ("
                            + formatCurrency(cardEvaluation.suggestion().limiteNominal()) + ")."
            ));
        }

        return List.copyOf(motivos);
    }

    private List<PurchaseScenario> buildAlternativeScenarios(FinancialSnapshot snapshot,
                                                             PurchaseSimulationInput input,
                                                             BigDecimal valor,
                                                             BigDecimal caixaDisponivel,
                                                             boolean avistaComReserva,
                                                             boolean avistaCobreSemReserva,
                                                             Integer mesesParaEconomizar) {
        List<PurchaseScenario> scenarios = new ArrayList<>();

        RecommendationVerdict cashVerdict;
        String cashObs;
        if (snapshot.possuiDividaAtrasada()) {
            cashVerdict = RecommendationVerdict.AGUARDAR;
            cashObs = "Bloqueado enquanto houver dívida em atraso.";
        } else if (avistaComReserva) {
            cashVerdict = RecommendationVerdict.COMPRAR_A_VISTA;
            cashObs = "Preserva a reserva mínima de " + formatCurrency(snapshot.reservaMinimaRecomendada()) + ".";
        } else if (avistaCobreSemReserva) {
            cashVerdict = RecommendationVerdict.COMPRAR_COM_CAUTELA;
            cashObs = "Cobre o valor, mas reduz o caixa abaixo da reserva mínima.";
        } else {
            cashVerdict = RecommendationVerdict.AGUARDAR;
            cashObs = "Excede o caixa disponível (" + formatCurrency(caixaDisponivel) + ").";
        }
        scenarios.add(new PurchaseScenario("À vista hoje", PaymentMethod.A_VISTA, 1, valor, cashVerdict, cashObs));

        int altInstallments = input.formaPagamento() != PaymentMethod.A_VISTA && input.parcelas() > 1
                ? input.parcelas()
                : PARCELAS_SUGESTAO_PADRAO;
        BigDecimal altInstallmentValue = divideMoney(valor, altInstallments);
        BigDecimal altCommit = computeCommitmentPct(
                snapshot.gastosFixosMensais().add(snapshot.parcelasDividasMensais()).add(altInstallmentValue),
                snapshot.rendaMensalBase()
        );
        RecommendationVerdict instVerdict;
        String instObs;
        if (snapshot.possuiDividaAtrasada()
                || snapshot.margemMensalLivre().compareTo(altInstallmentValue) < 0
                || altCommit.compareTo(LIMITE_COMPROMETIMENTO_CRITICO) > 0) {
            instVerdict = RecommendationVerdict.AGUARDAR;
            instObs = "Parcela de " + formatCurrency(altInstallmentValue) + " comprometeria " + formatPercent(altCommit) + " da renda.";
        } else if (altCommit.compareTo(LIMITE_COMPROMETIMENTO_SAUDAVEL) > 0
                || snapshot.margemMensalAposMetas().compareTo(altInstallmentValue) < 0) {
            instVerdict = RecommendationVerdict.COMPRAR_COM_CAUTELA;
            instObs = "Cabe no mês, levando o comprometimento a " + formatPercent(altCommit) + ".";
        } else {
            instVerdict = RecommendationVerdict.COMPRAR_PARCELADO;
            instObs = "Mantém comprometimento mensal em " + formatPercent(altCommit) + ".";
        }
        scenarios.add(new PurchaseScenario(
                "Parcelado em " + altInstallments + "x",
                PaymentMethod.PARCELADO,
                altInstallments,
                altInstallmentValue,
                instVerdict,
                instObs
        ));

        String saveObs;
        RecommendationVerdict saveVerdict;
        if (snapshot.possuiDividaAtrasada()) {
            saveVerdict = RecommendationVerdict.AGUARDAR;
            saveObs = "Priorize quitar as dívidas atrasadas antes de iniciar a reserva para esta compra.";
        } else if (mesesParaEconomizar == null) {
            saveVerdict = RecommendationVerdict.AGUARDAR;
            saveObs = "Sem sobra mensal positiva hoje para acumular o valor sem comprometer contas.";
        } else if (mesesParaEconomizar == 0) {
            saveVerdict = RecommendationVerdict.COMPRAR_A_VISTA;
            saveObs = "Você já possui o valor integral preservando sua reserva mínima.";
        } else {
            saveVerdict = RecommendationVerdict.COMPRAR_A_VISTA;
            saveObs = "Poupando sua margem livre, você compra à vista preservando a reserva em "
                    + mesesParaEconomizar + (mesesParaEconomizar == 1 ? " mês." : " meses.");
        }
        scenarios.add(new PurchaseScenario("Poupar para pagar à vista", PaymentMethod.A_VISTA, 1, valor, saveVerdict, saveObs));

        return List.copyOf(scenarios);
    }

    private CardEvaluation evaluateCards(LocalDate referencia,
                                         BigDecimal valor,
                                         List<CreditCard> cards,
                                         CreditCard selectedCard) {
        if (selectedCard != null) {
            CardSuggestion suggestion = buildCardSuggestion(referencia, selectedCard);
            boolean covers = selectedCard.getLimite().compareTo(valor) >= 0;
            return new CardEvaluation(true, covers, suggestion);
        }
        if (cards == null || cards.isEmpty()) {
            return new CardEvaluation(false, false, null);
        }
        CardSuggestion best = cards.stream()
                .filter(card -> card.getLimite().compareTo(valor) >= 0)
                .map(card -> buildCardSuggestion(referencia, card))
                .max(Comparator.comparingInt(CardSuggestion::diasAteVencimentoEstimado)
                        .thenComparing(CardSuggestion::limiteNominal))
                .orElse(null);

        return new CardEvaluation(true, best != null, best);
    }

    private CardSuggestion buildCardSuggestion(LocalDate referencia, CreditCard card) {
        YearMonth ym = YearMonth.from(referencia);
        int closingDay = Math.min(card.getDiaFechamento(), ym.lengthOfMonth());
        YearMonth closingYm = referencia.getDayOfMonth() <= closingDay ? ym : ym.plusMonths(1);
        YearMonth dueYm = card.getDiaVencimento() > card.getDiaFechamento() ? closingYm : closingYm.plusMonths(1);
        int dueDay = Math.min(card.getDiaVencimento(), dueYm.lengthOfMonth());
        LocalDate dueDate = dueYm.atDay(dueDay);
        int daysUntilDue = (int) Math.max(0L, ChronoUnit.DAYS.between(referencia, dueDate));
        int bestPurchaseDay = card.getDiaFechamento() >= 31 ? 1 : card.getDiaFechamento() + 1;

        return new CardSuggestion(
                card.getId(),
                card.getNomeCartao(),
                money(card.getLimite()),
                bestPurchaseDay,
                daysUntilDue,
                "Considera o limite nominal cadastrado no À Tona (sem rastreio de fatura em aberto)."
        );
    }

    private Integer computeMonthsToSave(FinancialSnapshot snapshot, BigDecimal caixaDisponivel, BigDecimal valor) {
        BigDecimal necessarioTotal = valor.add(snapshot.reservaMinimaRecomendada());
        if (caixaDisponivel.compareTo(necessarioTotal) >= 0) {
            return 0;
        }
        BigDecimal faltante = necessarioTotal.subtract(caixaDisponivel);
        BigDecimal capacidade = snapshot.margemMensalAposMetas().compareTo(ZERO) > 0
                ? snapshot.margemMensalAposMetas()
                : snapshot.margemMensalLivre();
        if (capacidade.compareTo(ZERO) <= 0) {
            return null;
        }
        BigDecimal meses = faltante.divide(capacidade, 0, RoundingMode.CEILING);
        return meses.min(BigDecimal.valueOf(Integer.MAX_VALUE)).intValue();
    }

    private BigDecimal sumActiveIncomes(List<Income> incomes) {
        if (incomes == null) {
            return ZERO;
        }
        return money(incomes.stream()
                .filter(Income::isAtivo)
                .map(Income::getValorBase)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private BigDecimal sumActiveRecurringExpenses(List<RecurringExpense> expenses) {
        if (expenses == null) {
            return ZERO;
        }
        return money(expenses.stream()
                .filter(RecurringExpense::isAtivo)
                .map(RecurringExpense::getValor)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private DebtTotals summarizeDebts(List<Debt> debts) {
        if (debts == null) {
            return new DebtTotals(ZERO, 0);
        }
        BigDecimal monthlyTotal = BigDecimal.ZERO;
        int overdueCount = 0;
        for (Debt debt : debts) {
            if (debt.getStatus() == DebtStatus.QUITADA) {
                continue;
            }
            if (debt.getStatus() == DebtStatus.ATRASADA) {
                overdueCount++;
            }
            Integer totalInstallments = debt.getTotalParcelas();
            if (totalInstallments != null && totalInstallments > 0) {
                if (debt.getParcelasPagas() < totalInstallments) {
                    monthlyTotal = monthlyTotal.add(divideMoney(debt.getValorTotal(), totalInstallments));
                }
            } else {
                monthlyTotal = monthlyTotal.add(money(debt.getValorTotal()));
            }
        }
        return new DebtTotals(money(monthlyTotal), overdueCount);
    }

    private BigDecimal sumActiveGoalsBalance(List<Goal> goals) {
        if (goals == null) {
            return ZERO;
        }
        return money(goals.stream()
                .filter(goal -> goal.getStatus() == GoalStatus.EM_ANDAMENTO)
                .map(Goal::getValorAtual)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private BigDecimal sumMonthlyGoalsContribution(LocalDate referencia, List<Goal> goals) {
        if (goals == null) {
            return ZERO;
        }
        YearMonth refYm = YearMonth.from(referencia);
        BigDecimal total = BigDecimal.ZERO;
        for (Goal goal : goals) {
            if (goal.getStatus() != GoalStatus.EM_ANDAMENTO || goal.getPrazo() == null) {
                continue;
            }
            BigDecimal remaining = goal.getValorAlvo().subtract(goal.getValorAtual());
            if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            long monthsRemaining = Math.max(1L, ChronoUnit.MONTHS.between(refYm, YearMonth.from(goal.getPrazo())) + 1L);
            total = total.add(remaining.divide(BigDecimal.valueOf(monthsRemaining), 2, RoundingMode.HALF_UP));
        }
        return money(total);
    }

    private BigDecimal sumCardLimits(List<CreditCard> cards) {
        if (cards == null) {
            return ZERO;
        }
        return money(cards.stream()
                .map(CreditCard::getLimite)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private BigDecimal computeMinimumReserve(BigDecimal gastosFixos, BigDecimal rendaBase) {
        if (gastosFixos.compareTo(ZERO) > 0) {
            return gastosFixos;
        }
        if (rendaBase.compareTo(ZERO) > 0) {
            return rendaBase.multiply(PERCENTUAL_RESERVA_SEM_FIXOS).setScale(2, RoundingMode.HALF_UP);
        }
        return ZERO;
    }

    private BigDecimal computeCommitmentPct(BigDecimal compromissos, BigDecimal rendaBase) {
        if (rendaBase.compareTo(ZERO) > 0) {
            return compromissos.multiply(CEM).divide(rendaBase, 2, RoundingMode.HALF_UP);
        }
        return compromissos.compareTo(ZERO) > 0 ? CEM : ZERO;
    }

    private String verdictTitle(RecommendationVerdict veredito) {
        return switch (veredito) {
            case COMPRAR_A_VISTA -> "Compra saudável à vista";
            case COMPRAR_PARCELADO -> "Compra viável no parcelamento";
            case COMPRAR_COM_CAUTELA -> "Compra possível com cautela";
            case AGUARDAR -> "Recomendado aguardar";
        };
    }

    private String buildVerdictSummary(RecommendationVerdict veredito,
                                       PurchaseSimulationInput input,
                                       BigDecimal valor,
                                       BigDecimal valorParcela,
                                       BigDecimal comprometimentoProjetado,
                                       Integer mesesParaEconomizar,
                                       CardEvaluation cardEvaluation) {
        return switch (veredito) {
            case COMPRAR_A_VISTA ->
                    "Seu caixa disponível comporta " + formatCurrency(valor) + " à vista preservando sua reserva mínima.";
            case COMPRAR_PARCELADO -> input.formaPagamento() == PaymentMethod.A_VISTA
                    ? "À vista comprometeria seu caixa; parcelar em 6x preserva sua reserva com margem livre."
                    : "Em " + input.parcelas() + "x de " + formatCurrency(valorParcela)
                    + ", o comprometimento fica em " + formatPercent(comprometimentoProjetado) + ".";
            case COMPRAR_COM_CAUTELA ->
                    "A compra não gera bloqueio imediato, mas reduz sua reserva ou aproxima o orçamento do limite de atenção.";
            case AGUARDAR -> {
                if (input.formaPagamento() == PaymentMethod.CARTAO_CREDITO && !cardEvaluation.cardCoversPurchase()) {
                    yield "Nenhum cartão selecionado ou cadastrado comporta o valor no limite nominal.";
                }
                if (mesesParaEconomizar != null && mesesParaEconomizar > 0) {
                    yield "No momento a compra pressiona seu orçamento; poupando sua margem livre você chega lá em "
                            + mesesParaEconomizar + (mesesParaEconomizar == 1 ? " mês." : " meses.");
                }
                yield "No momento existem restrições de margem, comprometimento ou pendências que recomendam adiar a compra.";
            }
        };
    }

    private static BigDecimal divideMoney(BigDecimal total, int divisor) {
        return money(total).divide(BigDecimal.valueOf(divisor), 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private static int priorityRank(WishlistPriority priority) {
        if (priority == null) {
            return 1;
        }
        return switch (priority) {
            case ALTA -> 0;
            case MEDIA -> 1;
            case BAIXA -> 2;
        };
    }

    private static int verdictRank(RecommendationVerdict verdict) {
        return switch (verdict) {
            case COMPRAR_A_VISTA -> 0;
            case COMPRAR_PARCELADO -> 1;
            case COMPRAR_COM_CAUTELA -> 2;
            case AGUARDAR -> 3;
        };
    }

    private static String formatCurrency(BigDecimal value) {
        NumberFormat format = NumberFormat.getCurrencyInstance(LOCALE_PT_BR);
        return format.format(money(value));
    }

    private static String formatPercent(BigDecimal value) {
        NumberFormat format = NumberFormat.getNumberInstance(LOCALE_PT_BR);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return format.format(money(value)) + "%";
    }

    private record DebtTotals(BigDecimal monthlyInstallments, int overdueCount) {
    }

    private record CardEvaluation(boolean hasAnyCard, boolean cardCoversPurchase, CardSuggestion suggestion) {
    }
}
