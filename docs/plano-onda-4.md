# 🧠 Plano de Implementação — Onda 4: Motor de Recomendação de Compra (`À Tona`)

> **Princípio de Domínio da Onda 4 (Motor 100% Stateless e Explicável — [ADR-006](./adr/ADR-006-motor-recomendacao-compra-deterministico.md)):**
> - O **Motor de Recomendação de Compra** é estritamente **somente leitura e stateless** sobre as sete entidades existentes do usuário (`Movement`, `Income`, `RecurringExpense`, `Debt`, `CreditCard`, `Goal` e `WishlistItem`). Ele **não altera** o saldo realizado em `tb_movimentacoes` nem cria snapshots persistidos em banco.
> - A única operação mutável opcional acionada pela jornada do simulador é o atalho explícito do usuário **"Salvar como desejo"** após uma simulação livre, que reutiliza diretamente o fluxo autenticado e protegido por CSRF de `POST /api/v1/desejos` (Onda 3).

---

## 🏗️ 1. Arquitetura, Governança e Guardrails (Sem Migration `V6`)

Todas as entregas da Onda 4 respeitam integralmente as decisões arquiteturais vigentes:
- **4 Camadas Canônicas da Clean Architecture & Hexagonal** ([ADR-001](./adr/ADR-001-clean-architecture-e-ports-and-adapters.md) e [ADR-006](./adr/ADR-006-motor-recomendacao-compra-deterministico.md)):
  - `domain` (100% Java puro): modelos/value objects em `domain.model` e motor determinístico em `domain.service` (`PurchaseRecommendationEngine`).
  - `application`: `PurchaseRecommendationUseCase` (`@Transactional(readOnly = true)`) e DTOs imutáveis em `application.dto`.
  - `adapter`: `PurchaseRecommendationController` em `/api/v1/recomendacoes` (`ApiPaths.RECOMMENDATIONS`).
  - `infrastructure`: pré-registro das séries `("recommendation", "overview")` e `("recommendation", "simulate")` em `MicrometerTelemetryAdapter` (prevenção ao *Counter Creation Problem* no Prometheus/Grafana).
- **Fitness Function (`CleanArchitectureTest.java`):** validar que `domain.service` não importa Spring/JPA/Jackson/camadas externas e que `PurchaseRecommendationUseCase` depende exclusivamente de portas do domínio.
- **Banco de Dados (Zero alteração de schema):** nenhuma migration `V6` é criada nesta onda; `V1` a `V5` permanecem intactas.
- **Segurança & Multi-Tenancy:**
  - Identidade extraída exclusivamente de `Principal` (`principal.getName()`).
  - Referências opcionais a `desejoId` ou `cartaoId` consultadas via `findByIdAndUserId(id, userId)` — tentativa de acessar ID de outro usuário retorna **`404 Not Found`** (Anti-IDOR).
  - `POST /api/v1/recomendacoes/simular` protegido por cookie `HttpOnly` (`atona_access`) + cabeçalho `X-XSRF-TOKEN` (`authService.ensureCsrf()` no Angular).
- **Precisão Contábil & Frontend Guardrails:**
  - Backend usa exclusivamente `java.math.BigDecimal` (`RoundingMode.HALF_UP`).
  - Frontend usa aritmética em centavos inteiros (`parseAmount`), formulários `NonNullableFormBuilder`, `ChangeDetectionStrategy.OnPush`, Signals e tokens OKLCH do [`DESIGN.md`](../web-financas/DESIGN.md) (zero hex hardcoded).
  - Em `<input type="number">` com `NumberValueAccessor` (ex.: número de parcelas), tipar o `FormControl` como `string | number | null`, normalizar com `String(... ?? '').trim()` e cobrir com teste DOM disparando `new Event('input')`.
  - **Navegação mobile limpa:** manter a `.bottom-nav` com exatamente 5 slots; adicionar `/simulador` na sidebar desktop e no menu `#mobile-account-menu` (`Mais`) em [`private-header.component.html`](../web-financas/src/app/shared/private-header/private-header.component.html).

---

## 🧮 2. Especificação Matemática e Regras do Motor (`PurchaseRecommendationEngine`)

### 2.1. Entradas Extraídas das 7 Fontes do Usuário

| Fonte de Domínio | Dados Extraídos | Papel no Motor |
| :--- | :--- | :--- |
| `Movement` ([`MovementRepositoryPort`](../api-financas/src/main/java/peres/lucas/apifinanceira/domain/port/MovementRepositoryPort.java)) | `saldoAcumulado` até o fim do mês de referência + entradas dos últimos 3 meses | Base do caixa disponível e fallback da renda mensal média |
| `Income` (`ativo = true`) | Soma de `valorBase` (`totalRendaFixa`) | Renda mensal base primária (`IncomeSourceType.RENDAS_ATIVAS`) |
| `RecurringExpense` (`ativo = true`) | Soma de `valor` (`totalGastosFixos`) | Custo de vida fixo mensal e piso da reserva mínima |
| `Debt` (`status != QUITADA`) | Contagem de dívidas `ATRASADA` + parcela mensal estimada das ativas | Bloqueio crítico se houver atraso e cálculo de comprometimento mensal |
| `Goal` (`status == EM_ANDAMENTO`) | Soma de `valorAtual` (`totalReservadoMetas`) + aporte mensal necessário até `prazo` | Protege reservas dos cofrinhos no cálculo do caixa livre e verifica impacto nas metas |
| `CreditCard` | `id`, `nomeCartao`, `limite`, `diaFechamento`, `diaVencimento` | Validação de limite nominal e recomendação do melhor cartão/melhor dia |
| `WishlistItem` (`status == DESEJADO`) | `id`, `nome`, `valorEstimado`, `prioridade` | Preenchimento rápido da simulação e ranking de prontidão no panorama |

### 2.2. Fórmulas Determinísticas (`BigDecimal`, escala 2 em moeda e escala 2 em percentuais)

1. **Parcela mensal estimada de dívidas ativas (`parcelasDividasMensais`):**
   - Para cada `Debt` com `status != QUITADA`:
     - Se `totalParcelas != null && totalParcelas > 0` e `parcelasPagas < totalParcelas`: soma $\frac{\text{valorTotal}}{\text{totalParcelas}}$ (`scale = 2, HALF_UP`).
     - Se `totalParcelas == null` (dívida sem parcelamento explícito): considera `valorTotal` como compromisso imediato no ciclo atual.
2. **Aporte mensal planejado para metas (`aporteMensalMetas`):**
   - Para cada `Goal` com `status == EM_ANDAMENTO`, `valorAtual < valorAlvo` e `prazo != null`:
     - `mesesRestantes` = $\max(1,\; \text{ChronoUnit.MONTHS.between}(\text{YearMonth.from(referencia)},\; \text{YearMonth.from(prazo)}) + 1)$.
     - Soma $\frac{\text{valorAlvo} - \text{valorAtual}}{\text{mesesRestantes}}$ (`scale = 2, HALF_UP`).
3. **Caixa Livre (`caixaLivre`):**
   - Por padrão (`considerarSaldoMetas = false`): $\max(0,\; \text{saldoAcumulado} - \text{totalReservadoMetas})$.
   - Quando `considerarSaldoMetas = true`: $\max(0,\; \text{saldoAcumulado})$.
4. **Renda Mensal Base (`rendaMensalBase`) e Origem (`origemRenda`):**
   - Se soma das rendas ativas (`Income.ativo == true`) $> 0$: usa essa soma (`IncomeSourceType.RENDAS_ATIVAS`).
   - Senão, calcula a média aritmética das entradas realizadas nos últimos 3 meses fechados/corrente via `MovementRepositoryPort.summarizeByMonth` dividida por 3 (`scale = 2, HALF_UP`):
     - Se $> 0$: usa essa média (`IncomeSourceType.HISTORICO_MOVIMENTACOES`).
     - Caso contrário: `0.00` (`IncomeSourceType.SEM_DADOS`).
5. **Reserva Mínima de Segurança (`reservaMinima`):**
   - Se `totalGastosFixos > 0`: `reservaMinima = totalGastosFixos` (`1x` gastos fixos mensais).
   - Senão, se `rendaMensalBase > 0`: `reservaMinima = rendaMensalBase * 0.20` (`20%` da renda base).
   - Senão: `0.00`.
6. **Margem Mensal Livre e Comprometimento:**
   - `compromissosFixosMensais` = `totalGastosFixos + parcelasDividasMensais`.
   - `margemMensalLivre` = `rendaMensalBase - compromissosFixosMensais`.
   - `margemMensalAposMetas` = `margemMensalLivre - aporteMensalMetas`.
   - `novaParcela` = `0.00` quando à vista (`A_VISTA`) ou $\frac{\text{valorCompra}}{\text{parcelas}}$ (`scale = 2, HALF_UP`) quando parcelado/cartão.
   - Se `rendaMensalBase > 0`:
     - `comprometimentoAtualPct` = $\frac{\text{compromissosFixosMensais}}{\text{rendaMensalBase}} \times 100$.
     - `comprometimentoProjetadoPct` = $\frac{\text{compromissosFixosMensais} + \text{novaParcela}}{\text{rendaMensalBase}} \times 100$.
   - Se `rendaMensalBase == 0`: percentuais ficam `0.00` (quando sem compromissos) ou `100.00` (quando há compromissos sem renda cadastrada), sem divisão por zero.
7. **Meses para Economizar (`mesesParaEconomizar`):**
   - Se `caixaLivre >= valorCompra + reservaMinima`: `0`.
   - Senão, `valorFaltante` = $(\text{valorCompra} + \text{reservaMinima}) - \text{caixaLivre}$.
   - Capacidade de poupança mensal = `margemMensalAposMetas` (se $> 0$), fallback `margemMensalLivre` (se $> 0$).
   - Se houver capacidade $> 0$: `ceil(valorFaltante / capacidade)` (teto inteiro). Caso contrário: `null` (sinalizando necessidade de aumentar renda ou reduzir custos fixos).
8. **Melhor Cartão & Melhor Dia de Compra:**
   - Data de fechamento do ciclo corrente segura para meses curtos: `min(diaFechamento, referencia.lengthOfMonth())` via `YearMonth.atDay(...)` / `lengthOfMonth()`.
   - Se `referencia.getDayOfMonth() <= fechamentoAjustado`, o fechamento próximo ocorre no mês atual (pouco prazo até a fatura); se já passou do fechamento (`>`), a compra cai na próxima fatura (**melhor janela**).
   - Calcula os dias estimados até o próximo vencimento correspondente e recomenda o cartão com limite nominal suficiente (`limite >= valorCompra`) que ofereça **maior folga de dias até o vencimento** e indica o **melhor dia de compra** (`diaFechamento + 1`, ajustado para `1` se exceder os dias do mês).
   - Deixa explícito que a validação considera o **limite nominal cadastrado** (pois faturas em aberto não são rastreadas no schema atual).

### 2.3. Matriz de Vereditos (`RecommendationVerdict`)

| Veredito | Condições Determinísticas |
| :--- | :--- |
| **`AGUARDAR`** | Existe qualquer dívida `ATRASADA` **OU** (`formaPagamento == CARTAO_CREDITO` e nenhum cartão possui limite suficiente / cartão escolhido não comporta `valorCompra`) **OU** (`rendaMensalBase == 0` e `caixaLivre < valorCompra`) **OU** (`formaPagamento == A_VISTA` com `caixaLivre < valorCompra` e cenário parcelado inviável / `comprometimentoProjetadoPct > 85%`) **OU** (`formaPagamento != A_VISTA` e (`margemMensalLivre < novaParcela` ou `comprometimentoProjetadoPct > 85%`)). |
| **`COMPRAR_A_VISTA`** | Sem dívida `ATRASADA`, `caixaLivre >= valorCompra`, `caixaLivre - valorCompra >= reservaMinima` e `margemMensalLivre >= 0` (além de dados mínimos suficientes). |
| **`COMPRAR_PARCELADO`** | Sem dívida `ATRASADA`, limite do cartão comporta (se `CARTAO_CREDITO`), `margemMensalLivre >= novaParcela`, `comprometimentoProjetadoPct <= 70%`, e **ou** a simulação foi parcelada em condições saudáveis **ou** à vista comprometeria a `reservaMinima` enquanto o parcelamento preserva a reserva e não atrasa metas com prazo. |
| **`COMPRAR_COM_CAUTELA`** | Sem bloqueio crítico (`AGUARDAR`), porém ocorre ao menos um fator de atenção: à vista reduz o caixa abaixo da `reservaMinima` (mas ainda $\ge 0$), comprometimento projetado está na faixa `70.01%–85.00%`, a nova parcela aperta `margemMensalAposMetas < 0` (atrasando aporte de metas), `considerarSaldoMetas == true` está invadindo reserva de objetivos, ou `origemRenda == HISTORICO_MOVIMENTACOES` (sem planejamento fixo cadastrado). |

### 2.4. Cálculo Transparente de `scoreSaudeCompra` (`0..100`)

Inicia em `100` pontos e aplica deduções/bônus determinísticos (limitado em `[0, 100]`):
- `-45` se houver dívida `ATRASADA`;
- `-30` se à vista deixar `caixaLivre < valorCompra` ou `-20` se ficar abaixo de `reservaMinima`;
- `-15` se `comprometimentoProjetadoPct` estiver entre `70.01%` e `85.00%`, ou `-35` se $> 85.00\%$;
- `-15` se `novaParcela > margemMensalLivre`, ou `-10` se comprimir `aporteMensalMetas`;
- `-10` se estiver usando saldo das metas (`considerarSaldoMetas == true`) ou `-10` se faltar planejamento de renda/gastos fixos;
- `-25` se o valor exceder o limite nominal do cartão selecionado.

### 2.5. Casos de Borda Obrigatórios na Suíte de Testes
- Usuário recém-cadastrado sem movimentações, rendas, gastos, dívidas, cartões ou metas (zero `ArithmeticException`).
- `saldoAcumulado` negativo (deve truncar `caixaLivre` em `0.00`, nunca negativo).
- Meta `EM_ANDAMENTO` com `prazo` no passado ou no mês corrente (`mesesRestantes = 1`).
- Divisão com dízima periódica (ex.: `R$ 1.000,00 / 3 = 333.33` em `BigDecimal` com `RoundingMode.HALF_UP`).
- Cartão com `diaFechamento = 31` avaliado em fevereiro (`28`/`29` dias) ou abril (`30` dias).
- Referência a `desejoId` ou `cartaoId` inexistente ou pertencente a outro usuário (`404 Not Found`).

---

## 🔌 3. Contratos REST (`/api/v1/recomendacoes`)

Constante em [`ApiPaths.java`](../api-financas/src/main/java/peres/lucas/apifinanceira/infrastructure/config/ApiPaths.java):
```java
public static final String RECOMMENDATIONS = V1 + "/recomendacoes";
```

### 3.1. `GET /api/v1/recomendacoes/panorama`
Retorna o retrato consolidado atual do usuário e a prontidão de cada item com status `DESEJADO`.

- **Autenticação:** Cookie `HttpOnly` (`atona_access`).
- **Response (`200 OK`):**
```json
{
  "dataReferencia": "2026-12-15",
  "panoramaAtual": {
    "saldoAcumulado": 4500.00,
    "totalReservadoMetas": 1500.00,
    "caixaLivre": 3000.00,
    "reservaMinimaRecomendada": 1800.00,
    "rendaMensalBase": 5000.00,
    "origemRenda": "RENDAS_ATIVAS",
    "gastosFixosMensais": 1800.00,
    "parcelasDividasMensais": 400.00,
    "aporteMensalMetas": 500.00,
    "margemMensalLivre": 2800.00,
    "margemMensalAposMetas": 2300.00,
    "comprometimentoAtualPct": 44.00,
    "possuiDividaAtrasada": false,
    "dividasAtrasadasCount": 0,
    "limiteTotalCartoes": 6000.00
  },
  "alertas": [],
  "desejosAvaliados": [
    {
      "desejoId": "uuid",
      "nome": "Monitor 27\"",
      "valorEstimado": 1100.00,
      "prioridade": "ALTA",
      "vereditoSugerido": "COMPRAR_A_VISTA",
      "scoreSaudeCompra": 92,
      "melhorFormaPagamento": "A_VISTA",
      "mesesParaEconomizar": 0,
      "resumo": "Cabe no caixa livre preservando sua reserva mínima."
    }
  ]
}
```

### 3.2. `POST /api/v1/recomendacoes/simular`
Simula uma compra específica (livre ou vinculada a um `desejoId` da lista do usuário).

- **Autenticação & CSRF:** Cookie `HttpOnly` (`atona_access`) + cabeçalho `X-XSRF-TOKEN`.
- **Request Body (`PurchaseSimulationRequestDto`):**
```json
{
  "desejoId": null,
  "descricao": "Notebook de estudo",
  "valor": 3200.00,
  "formaPagamento": "PARCELADO",
  "parcelas": 10,
  "cartaoId": null,
  "considerarSaldoMetas": false
}
```
  - **Validações Bean Validation + Domínio:**
    - `desejoId`: `UUID` opcional (se informado e não encontrado para o usuário -> `404`).
    - `descricao`: opcional se `desejoId` for informado (herda `desejo.getNome()`), obrigatório (`1..120`) em simulação livre.
    - `valor`: opcional se `desejoId` for informado (herda `desejo.getValorEstimado()`, podendo ser sobrescrito se enviado), obrigatório e `> 0` (`@DecimalMin("0.01")`, `@Digits(integer = 10, fraction = 2)`) em simulação livre.
    - `formaPagamento`: `@NotNull` (`A_VISTA`, `PARCELADO`, `CARTAO_CREDITO`).
    - `parcelas`: `@Min(1)`, `@Max(48)` (para `A_VISTA`, o motor normaliza ou exige `1`).
    - `cartaoId`: `UUID` opcional (se informado e não encontrado para o usuário -> `404`; se informado, valida com aquele cartão específico).
    - `considerarSaldoMetas`: `boolean` (default `false`).

- **Response (`200 OK`):**
```json
{
  "descricao": "Notebook de estudo",
  "valor": 3200.00,
  "formaPagamento": "PARCELADO",
  "parcelas": 10,
  "valorParcela": 320.00,
  "considerarSaldoMetas": false,
  "veredito": "COMPRAR_PARCELADO",
  "scoreSaudeCompra": 82,
  "titulo": "Compra viável no parcelamento",
  "resumo": "À vista reduziria sua reserva mínima, mas em 10x de R$ 320,00 cabe com folga no mês.",
  "mesesParaEconomizar": 3,
  "motivos": [
    {
      "severidade": "POSITIVO",
      "codigo": "MARGEM_SAUDAVEL",
      "mensagem": "Com a parcela de R$ 320,00, seu comprometimento vai de 44,00% para 50,40% (abaixo de 70%)."
    },
    {
      "severidade": "ATENCAO",
      "codigo": "RESERVA_MINIMA_AVISTA",
      "mensagem": "Pagar à vista deixaria seu caixa livre abaixo da reserva mínima recomendada de R$ 1.800,00."
    }
  ],
  "impactoFinanceiro": {
    "caixaLivreAntes": 3000.00,
    "caixaLivreDepoisAvista": -200.00,
    "margemMensalAntes": 2800.00,
    "margemMensalDepois": 2480.00,
    "comprometimentoAtualPct": 44.00,
    "comprometimentoProjetadoPct": 50.40
  },
  "cenariosAlternativos": [
    {
      "rotulo": "À vista hoje",
      "formaPagamento": "A_VISTA",
      "parcelas": 1,
      "valorParcela": 3200.00,
      "veredito": "AGUARDAR",
      "observacao": "Excede o caixa livre disponível (R$ 3.000,00)."
    },
    {
      "rotulo": "Parcelado em 10x",
      "formaPagamento": "PARCELADO",
      "parcelas": 10,
      "valorParcela": 320.00,
      "veredito": "COMPRAR_PARCELADO",
      "observacao": "Mantém comprometimento mensal em 50,40%."
    },
    {
      "rotulo": "Poupar para pagar à vista",
      "formaPagamento": "A_VISTA",
      "parcelas": 1,
      "valorParcela": 3200.00,
      "veredito": "COMPRAR_A_VISTA",
      "observacao": "Poupando sua margem livre após metas, você atinge o valor preservando a reserva em 3 meses."
    }
  ],
  "melhorCartao": {
    "cartaoId": "uuid",
    "nomeCartao": "Cartão Principal",
    "limiteNominal": 6000.00,
    "melhorDiaCompra": 11,
    "diasAteVencimentoEstimado": 38,
    "observacao": "Considera o limite nominal cadastrado no À Tona (sem rastreio de fatura em aberto)."
  },
  "panoramaAtual": { }
}
```

---

## 🚀 4. Cronograma em Sprints da Onda 4

### Sprint 4.0 — Governança, Escopo & Contrato
- [x] Criar branch de desenvolvimento `feat/onda-4-motor-recomendacao` a partir da `main` atualizada.
- [x] Criar [`ADR-006-motor-recomendacao-compra-deterministico.md`](./adr/ADR-006-motor-recomendacao-compra-deterministico.md) seguindo [`ADR-000-template-padrao.md`](./adr/ADR-000-template-padrao.md).
- [x] Atualizar tabela de ADRs no [`README.md`](../README.md) vinculando o `ADR-006`.
- [x] Elaborar especificação matemática, contratos REST e cronograma completo neste documento (`docs/plano-onda-4.md`).

---

### Sprint 4.1 — Backend Hexagonal (`api-financas`), Testes & Observabilidade
#### Checklist Backend
- [x] **Rotas (`ApiPaths.java`):**
  - [x] Adicionar `public static final String RECOMMENDATIONS = V1 + "/recomendacoes";`.
- [x] **Camada `domain` (100% Java puro):**
  - [x] Criar enums e modelos imutáveis em `domain.model`: `IncomeSourceType`, `PaymentMethod`, `RecommendationVerdict`, `ReasonSeverity`, `FinancialSnapshot`, `PurchaseSimulationInput`, `RecommendationReason`, `CardSuggestion`, `PurchaseScenario`, `PurchaseSimulationResult`, `WishlistReadiness`.
  - [x] Criar serviço puro `domain.service.PurchaseRecommendationEngine` implementando todas as fórmulas em `BigDecimal`, matriz de decisão, score (`0..100`), cenários alternativos e seleção segura do melhor cartão/melhor dia.
- [x] **Camada `application`:**
  - [x] Criar DTOs imutáveis (`PurchaseSimulationRequestDto`, `PurchaseSimulationResponseDto`, `RecommendationOverviewResponseDto`, `FinancialPanoramaDto`, `RecommendationReasonDto`, `FinancialImpactDto`, `PurchaseScenarioDto`, `CardSuggestionDto`, `WishlistReadinessDto`).
  - [x] Criar `PurchaseRecommendationUseCase` (`@Service`, `@Transactional(readOnly = true)`) com injeção de `Clock`, agregando as 7 portas de repositório, validando ownership Anti-IDOR (`404`) em `desejoId` e `cartaoId` e disparando telemetria (`overview` / `simulate`).
- [x] **Camada `adapter` & `infrastructure`:**
  - [x] Criar `PurchaseRecommendationController` (`GET /panorama`, `POST /simular`) extraindo identidade exclusivamente de `Principal`, com anotações OpenAPI `@Tag` e `@SecurityRequirement(name = "cookieAuth")`.
  - [x] Pré-registrar `("recommendation", "overview")` e `("recommendation", "simulate")` no construtor de `MicrometerTelemetryAdapter`.
- [x] **Testes & Quality Gates:**
  - [x] Atualizar [`CleanArchitectureTest.java`](../api-financas/src/test/java/peres/lucas/apifinanceira/CleanArchitectureTest.java) contemplando `domain.service` (`PurchaseRecommendationEngine`), os novos modelos de `domain.model` e `PurchaseRecommendationUseCase`.
  - [x] Criar `PurchaseRecommendationEngineTest` (matriz completa de vereditos, bordas e precisão `BigDecimal`), `PurchaseRecommendationUseCaseTest` e `PurchaseRecommendationFlowIntegrationTest` (`MockMvc`: `401`, `403` sem CSRF, `400`, `404` Anti-IDOR e fluxo completo).
  - [x] Atualizar `MicrometerTelemetryAdapterTest`.
  - [x] Validar `./mvnw.cmd verify` com **JaCoCo >= 80%** e `CleanArchitectureTest` 100%.

---

### Sprint 4.2 — Frontend `/simulador`, Integração `/desejos`, E2E & A11y (`web-financas`)
#### Checklist Frontend & Documentação Final
- [x] **Camada `core/recommendations/`:**
  - [x] Criar `recommendation.models.ts` e `recommendation.service.ts` (`getOverview()`, `simulate(request)` encadeando `this.authService.ensureCsrf()`).
  - [x] Criar `recommendation.service.spec.ts` cobrindo `GET /panorama`, `POST /simular` com `ensureCsrf()` e tratamento de erros.
- [x] **Feature `/simulador` (`features/simulator/`):**
  - [x] Criar `SimulatorComponent` (`Standalone`, `OnPush`, Signals, `NonNullableFormBuilder`, `parseAmount` em centavos inteiros, normalização de `NumberValueAccessor` em parcelas).
  - [x] Seção 1 — **Panorama de capacidade hoje:** KPIs (`Caixa livre`, `Margem mensal`, `Comprometimento`, `Reservado em metas`) + banners acionáveis quando houver dívida atrasada ou ausência de planejamento fixo.
  - [x] Seção 2 — **Simulador interativo:** alternância entre compra livre ou desejo da lista, pagamento (`À vista`, `Parcelado`, `Cartão de crédito`), parcelas (`1..48`), cartão opcional, checkbox *"Considerar saldo das metas"* e suporte a query param `?desejoId=<id>` vindo de `/desejos`.
  - [x] Seção 3 — **Resultado explicável:** banner de veredito com tokens semânticos OKLCH de [`DESIGN.md`](../web-financas/DESIGN.md), score, tabela **Antes × Depois** (`tabular-nums`), motivos detalhados, cards de cenários alternativos e sugestão do melhor cartão/dia.
  - [x] **Atalho "Salvar como desejo":** exibido quando uma simulação **livre** (sem `desejoId`) retornar `AGUARDAR` ou `COMPRAR_COM_CAUTELA`, criando o item via `WishlistService.create(...)` (`POST /api/v1/desejos` com `ensureCsrf()`) e dando feedback de confirmação ao usuário.
  - [x] Seção 4 — **Prontidão dos desejos:** cards dos itens `DESEJADO` com veredito sugerido e botão *"Simular este item"*.
  - [x] Criar `simulator.component.spec.ts` (Vitest) cobrindo estados `loading`/`error`/`empty`, simulação livre vs. desejo, validação `new Event('input')` em parcelas, atalho *"Salvar como desejo"* e erros HTTP (`400`/`401`/`404`).
- [x] **Integração `/desejos` & Navegação:**
  - [x] Adicionar botão rápido **"Simular compra"** nos itens `DESEJADO` em [`wishlist.component.html`](../web-financas/src/app/features/wishlist/wishlist.component.html) navegando para `/simulador?desejoId=<id>`, e atualizar `wishlist.component.spec.ts`.
  - [x] Registrar rota lazy-loaded `/simulador` com `authGuard` em [`app.routes.ts`](../web-financas/src/app/app.routes.ts).
  - [x] Adicionar link `Simulador` na sidebar desktop e em `#mobile-account-menu` (mantendo os 5 slots da `.bottom-nav`) em [`private-header.component.html`](../web-financas/src/app/shared/private-header/private-header.component.html) e atualizar `private-header.component.spec.ts`.
- [ ] **E2E, Acessibilidade & Encerramento:**
  - [x] Estender mocks e cenários Playwright (`e2e/fixtures/api-mock.ts`, `e2e/dashboard-and-navigation.spec.ts`, `e2e/financial-journeys.spec.ts`) com auditoria `axe-core` em desktop e mobile.
  - [x] Validar `npm test -- --watch=false`, `npm run build` (sem warnings) e atualizar o [`README.md`](../README.md) (novos endpoints e Onda 4).
  - [ ] Executar `npm run e2e` fora do sandbox e auditoria final via `fintech-sec-qa-reviewer` (`fintech-security-audit`).

---

## ✅ 5. Definição de Pronto (Definition of Done — DoD) da Onda 4
1. **Clean Architecture & Pureza de Domínio:** [`CleanArchitectureTest.java`](../api-financas/src/test/java/peres/lucas/apifinanceira/CleanArchitectureTest.java) aprovado cobrindo `domain.service` e `PurchaseRecommendationUseCase`.
2. **Isolamento Multi-Tenant & CSRF:** identidade exclusiva de `Principal`, `desejoId` e `cartaoId` alheios retornando `404 Not Found`, e `ensureCsrf()` + `X-XSRF-TOKEN` em `POST /api/v1/recomendacoes/simular` e no atalho `POST /api/v1/desejos`.
3. **Precisão & Explicabilidade:** 100% `BigDecimal` no backend e centavos inteiros no frontend, zero divisões por zero/exceções com usuário sem dados, e todas as recomendações acompanhadas de motivos e impacto **Antes × Depois**.
4. **Quality Gates:** `./mvnw.cmd verify` com JaCoCo $\ge 80\%$, `npm test -- --watch=false`, `npm run build` limpo, `npm run e2e` (`axe-core` WCAG 2.1 AA sem violações) e parecer **APROVADO** do `fintech-sec-qa-reviewer`.
