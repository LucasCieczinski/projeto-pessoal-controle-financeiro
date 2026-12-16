# ADR-006: Motor Determinístico de Recomendação de Compra (Stateless e Explicável)

- **Status:** Aceito
- **Data:** 2026-12-15
- **Autor(es):** Lucas Cieczinski Peres
- **Escopo:** Backend, Frontend, Domínio & Observabilidade

---

## 1. Contexto e Problema

Com a conclusão das Ondas 1 a 3 e das Trilhas A e B, o **À Tona** já consolida sete domínios financeiros por usuário: movimentações realizadas (`Movement`), fontes de renda previstas (`Income`), gastos recorrentes (`RecurringExpense`), dívidas e parcelamentos (`Debt`), cartões de crédito (`CreditCard`), cofrinho de metas (`Goal`) e lista de desejos (`WishlistItem`).

Na **Onda 4**, o objetivo é cruzar essas fontes para responder de forma prática: *"Posso comprar isso agora? À vista, parcelado ou devo aguardar?"*

A solução precisa respeitar as restrições arquiteturais, contábeis e operacionais do projeto:
1. **Precisão contábil e auditabilidade:** nenhuma conta monetária pode usar ponto flutuante (`double`/`float`) ou gerar recomendações opacas ("caixa preta").
2. **Isolamento multi-tenant e privacidade financeira:** toda simulação deve usar exclusivamente dados do usuário autenticado via `Principal`, tratando `desejoId` e `cartaoId` de terceiros com `404 Not Found` (Anti-IDOR), sem vazar valores de compra em URLs/logs HTTP.
3. **Independência de infraestrutura externa:** o motor e sua suíte de testes (`./mvnw verify` com H2 e `npm test` com Vitest) devem rodar 100% offline/local, sem exigir chaves de LLM ou serviços terceiros.
4. **Pureza Hexagonal (ADR-001):** a lógica de recomendação no núcleo `domain` deve permanecer 100% Java puro, sem anotações de Spring ou JPA.

---

## 2. Opções Consideradas

### 2.1. Núcleo de Decisão Financeira
1. **Opção A — Serviço de Domínio Determinístico em Java Puro (`domain.service`) com `BigDecimal` (escolhida):**
   - *Prós:* 100% determinístico e reproduzível (testável com `Clock` injetado), precisão contábil em `BigDecimal`, zero latência/custo de API externa, zero risco de alucinação aritmética ou *Prompt Injection*, além de aderência direta ao [`CleanArchitectureTest.java`](../../api-financas/src/test/java/peres/lucas/apifinanceira/CleanArchitectureTest.java).
   - *Contras:* Limiares de decisão (ex.: faixas de comprometimento de 70% e 85%) residem em constantes de domínio e exigem nova versão de código para recalibragem.
2. **Opção B — Delegação da avaliação para LLM / motor externo de IA:**
   - *Prós:* Geração de textos narrativos mais flexíveis sem deploy.
   - *Contras:* Risco de erro matemático, não determinismo entre chamadas, latência e custo por requisição, dependência externa em testes e superfície de exposição de PII financeira / *Prompt Injection*.
3. **Opção C — Motor de regras dinâmicas configuráveis em banco de dados:**
   - *Prós:* Permite ajustar pesos e limiares sem deploy.
   - *Contras:* *Overengineering* para o estágio atual do produto, introduz complexidade de parser/validação de regras e amplia desnecessariamente a matriz de testes.

### 2.2. Persistência das Simulações
1. **Opção A — Cálculo 100% Stateless sob demanda (escolhida):**
   - *Prós:* O retrato financeiro é sempre calculado em tempo real (`@Transactional(readOnly = true)`), eliminando snapshots obsoletos quando o usuário registra novas movimentações ou quita dívidas; dispensa migration `V6` e mantém o escopo da Onda 4 enxuto e 100% reversível de forma aditiva.
   - *Contras:* Não armazena histórico de simulações passadas para consulta posterior.
2. **Opção B — Persistir histórico de simulações em nova tabela (`V6__create_purchase_simulations.sql`):**
   - *Prós:* Permite auditar ou revisitar simulações antigas.
   - *Contras:* Snapshots financeiros envelhecem rapidamente com a virada do mês e adicionam escopo de CRUD/UI antes de validar o uso real do simulador.

### 2.3. Contrato HTTP da Simulação
1. **Opção A — `GET /api/v1/recomendacoes/panorama` + `POST /api/v1/recomendacoes/simular` (escolhida):**
   - *Prós:* Evita trafegar valores monetários, número de parcelas e descrições de compra em query strings (que ficam gravadas em logs de acesso do Nginx/proxies) e garante proteção CSRF (`X-XSRF-TOKEN`) na operação de simulação.
   - *Contras:* A simulação não é diretamente bookmarkável apenas pela query string (mitigado na UI pela navegação `/simulador?desejoId=<uuid>` com apenas o identificador opaco).
2. **Opção B — Simulação via `GET /api/v1/recomendacoes/simular?...`:**
   - *Prós:* Semântica puramente de leitura via query params.
   - *Contras:* Expõe valores e intenções financeiras do usuário na URL, histórico do navegador e logs de proxy.

---

## 3. Decisão Tomada

Adotamos um **Motor Determinístico Stateless e Explicável** distribuído nas 4 camadas canônicas do backend (`api-financas`) e integrado ao frontend (`web-financas`):

1. **Camada `domain` (100% Java puro):**
   - Novo pacote `peres.lucas.apifinanceira.domain.service` contendo `PurchaseRecommendationEngine`, classe Java pura que recebe uma data de referência (fornecida pelo `Clock` da camada `application`), um `FinancialSnapshot` consolidado e um `PurchaseSimulationInput`.
   - Novos modelos e value objects imutáveis em `domain.model`: `FinancialSnapshot`, `IncomeSourceType`, `PurchaseSimulationInput`, `PaymentMethod`, `RecommendationVerdict` (`COMPRAR_A_VISTA`, `COMPRAR_PARCELADO`, `COMPRAR_COM_CAUTELA`, `AGUARDAR`), `ReasonSeverity` (`POSITIVO`, `ATENCAO`, `BLOQUEIO`), `RecommendationReason`, `CardSuggestion`, `PurchaseScenario`, `PurchaseSimulationResult` e `WishlistReadiness`.
   - **Limiares determinísticos aprovados:**
     - **Dívida atrasada:** qualquer `Debt` com status `ATRASADA` aciona bloqueio imediato (`AGUARDAR`).
     - **Reserva mínima pós-compra à vista:** $\max(1 \times \text{gastosFixosMensais},\; 20\% \times \text{rendaMensalBase})$ quando não houver gastos fixos cadastrados.
     - **Faixas de comprometimento mensal total** (`(gastosFixos + parcelasDividasAtivas + novaParcela) / rendaMensalBase`): saudável $\le 70\%$, cautela entre $70\%$ e $85\%$ (inclusive), crítico $> 85\%$ (`AGUARDAR`).
     - **Fallback de renda:** quando não houver `Income` ativo em `tb_rendas`, o motor utiliza a média das entradas realizadas em `tb_movimentacoes` nos últimos 3 meses (sinalizando `IncomeSourceType.HISTORICO_MOVIMENTACOES` para transparência).
2. **Camada `application` (`PurchaseRecommendationUseCase`):**
   - Serviço `@Transactional(readOnly = true)` que resolve o usuário via `Principal` (`UserRepositoryPort.findByEmail`), agrega as 7 portas de repositório existentes (`MovementRepositoryPort`, `IncomeRepositoryPort`, `RecurringExpenseRepositoryPort`, `DebtRepositoryPort`, `CreditCardRepositoryPort`, `GoalRepositoryPort`, `WishlistRepositoryPort`), aplica validação Anti-IDOR (`findByIdAndUserId` retornando `404 Not Found` para `desejoId` ou `cartaoId` alheios) e registra métricas via `TelemetryPort`.
3. **Camada `adapter` (`PurchaseRecommendationController`):**
   - Expõe `GET /api/v1/recomendacoes/panorama` e `POST /api/v1/recomendacoes/simular` sob `ApiPaths.RECOMMENDATIONS` (`/api/v1/recomendacoes`), protegidos por cookie `HttpOnly` (`atona_access`) e `X-XSRF-TOKEN` no `POST`.
4. **Camada `infrastructure` (`MicrometerTelemetryAdapter`):**
   - Pré-registra no construtor as séries de baixa cardinalidade `("recommendation", "overview")` e `("recommendation", "simulate")` em `atona.financial.operations` para evitar o *Counter Creation Problem* no Prometheus (padrão estabelecido na Trilha B).
5. **Frontend (`web-financas`):**
   - Nova rota lazy-loaded `/simulador` protegida por `authGuard` (`core/recommendations/` e `features/simulator/`), mantendo a `.bottom-nav` mobile com 5 slots (entrada no menu lateral desktop e em `#mobile-account-menu`).
   - Integração bidirecional com `/desejos`: botão rápido **"Simular compra"** em itens `DESEJADO` levando para `/simulador?desejoId=<id>` e atalho **"Salvar como desejo"** no resultado de simulações livres com veredito `AGUARDAR` ou `COMPRAR_COM_CAUTELA` (reutilizando `POST /api/v1/desejos` com `ensureCsrf()`).

---

## 4. Consequências e Trade-offs

### ✅ Pontos Positivos (Ganhos)
- **Decisão transparente e didática:** cada veredito acompanha score (`0..100`), lista estruturada de motivos, impacto **Antes × Depois**, cenários alternativos (à vista, parcelado e poupança por $N$ meses) e sugestão de cartão/melhor dia.
- **Zero alterações de schema (`V1`–`V5` preservadas):** não introduz migration nem locks adicionais no PostgreSQL, mantendo compatibilidade imediata com o ambiente Docker e H2.
- **Extensibilidade futura sem retrabalho:** caso o projeto incorpore Open Finance ou um narrador por IA no futuro, o motor em `domain.service` permanece como núcleo contábil confiável.

### ⚠️ Pontos de Atenção / Custos Aceitos (Trade-offs)
- **Limite de cartão avaliado pelo valor nominal cadastrado (`CreditCard.limite`):** o schema atual não rastreia faturas em aberto por cartão. *Mitigação:* a UI e o payload deixam explícito na justificativa do cartão que a análise considera o limite nominal cadastrado.
- **Ausência de histórico persistido de simulações:** por ser stateless, simulações antigas não ficam salvas automaticamente. *Mitigação:* o usuário conta com o atalho *"Salvar como desejo"* para registrar itens que decidiu adiar, e uma futura tabela `V6__create_purchase_simulations.sql` pode ser adicionada de forma puramente aditiva.
- **Fan-out de leitura em 7 repositórios por requisição:** *Mitigação:* execução em `@Transactional(readOnly = true)` com índices já existentes por `usuario_id` e baixo volume por usuário pessoa física.

---

## 5. Validação e Governança (Fitness Functions / Testes)

- [`CleanArchitectureTest.java`](../../api-financas/src/test/java/peres/lucas/apifinanceira/CleanArchitectureTest.java): atualizada para validar a pureza de `domain.service` (`PurchaseRecommendationEngine`), dos novos modelos em `domain.model` e do `PurchaseRecommendationUseCase` em `application.usecase` (proibindo dependências de `infrastructure`, `adapter`, Spring ou JPA).
- **Testes Unitários Backend:** `PurchaseRecommendationEngineTest` (matriz completa de vereditos, limiares de `70%`/`85%`, dívida atrasada, fallback de 3 meses, metas com prazo vencido, cálculo em `BigDecimal` com dízima e `diaFechamento = 31` em fevereiro) e `PurchaseRecommendationUseCaseTest`.
- **Testes de Integração (`MockMvc` + H2):** `PurchaseRecommendationFlowIntegrationTest` validando `401` sem sessão, `403` sem `X-XSRF-TOKEN` no `POST`, `400` para entradas inválidas, `404` Anti-IDOR ao referenciar `desejoId` ou `cartaoId` de outro usuário e cálculo ponta a ponta com dados persistidos.
- **Observabilidade & Quality Gate:** `MicrometerTelemetryAdapterTest` garantindo o pré-registro de `recommendation.overview` e `recommendation.simulate`; cobertura JaCoCo $\ge 80\%$ em `./mvnw verify`.
- **Frontend & E2E:** testes Vitest (`recommendation.service.spec.ts`, `simulator.component.spec.ts`, `wishlist.component.spec.ts`, `private-header.component.spec.ts`), build estrito sem warnings e suíte Playwright + `axe-core` (desktop e mobile) cobrindo a jornada de simulação e acessibilidade WCAG 2.1 AA.
