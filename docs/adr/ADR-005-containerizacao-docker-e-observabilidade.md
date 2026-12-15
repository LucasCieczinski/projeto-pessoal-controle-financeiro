# ADR-005: Containerização Docker, Proxy Same-Origin e Observabilidade com Prometheus & Grafana

- **Status:** Aceito
- **Data:** 2026-12-11
- **Autor(es):** Lucas Cieczinski Peres
- **Escopo:** Infraestrutura, Segurança de Rede & Observabilidade

---

## 1. Contexto e Problema

Com a conclusão das Ondas 1 a 3, a aplicação **À Tona** passou a contar com backend Spring Boot 4.2 (com Redis opcional para rate limiting), frontend Angular 22 e PostgreSQL 16. Para padronizar a execução local completa, viabilizar implantação portátil e elevar a maturidade operacional antes da Onda 4, precisávamos resolver três desafios:

1. **Execução completa em 1 comando sem abrir mão da execução leve sem Docker:** os testes automatizados (`./mvnw test` com H2 e `npm test` com Vitest) devem continuar rodando sem exigir Docker instalado, mas quem quiser subir a stack real (PostgreSQL, Redis, API, Frontend e Monitoramento) precisa de um ambiente reprodutível.
2. **Proteção do endpoint de scraping `/actuator/prometheus`:** métricas operacionais revelam endpoints, contadores de autenticação, latência e uso de memória JVM; não podem ficar expostas publicamente na porta da API.
3. **Telemetria de negócio mantendo a Clean Architecture:** queremos métricas customizadas de login, refresh, bloqueios de rate limit e operações financeiras sem acoplar a camada `domain` ou `application` ao Micrometer.

---

## 2. Opções Consideradas

### 2.1. Exposição do `/actuator/prometheus`
1. **Opção A — Porta de gestão dedicada (`8081`) isolada em rede interna Docker (escolhida):**
   - *Prós:* Elimina exposição na porta pública (`8080`) e na rede de borda (`edge-net`); não depende de segredos estáticos em arquivos de configuração; segue o padrão de mercado (Kubernetes/ECS).
   - *Contras:* Exige um profile específico (`docker`) para separar a porta de gestão e manter a porta única nos testes `MockMvc`.
2. **Opção B — Mesma porta `8080` protegida por Bearer Token estático:**
   - *Prós:* Mantém apenas uma porta HTTP aberta.
   - *Contras:* Requer gerenciamento e rotação de token estático em `.env` e `prometheus.yml`, mantendo o endpoint alcançável pela borda caso haja erro de roteamento.

### 2.2. Topologia entre Frontend e Backend no Docker
1. **Opção A — Nginx como Reverse Proxy Same-Origin (`/api/*` -> `api-financas:8080`) (escolhida):**
   - *Prós:* O Angular já usa `apiUrl: '/api/v1'` em produção; cookies `HttpOnly` (`SameSite=Lax`) e `XSRF-TOKEN` trafegam na mesma origem (`http://localhost:4200`), simplificando CORS e repassando `X-Real-IP` / `X-Forwarded-For` ao `RateLimitFilter`.
   - *Contras:* Exige `server.forward-headers-strategy: framework` e configuração explícita de headers e timeouts no `nginx.conf`.
2. **Opção B — Frontend chamando `http://localhost:8080` diretamente do navegador:**
   - *Prós:* Nginx apenas serve estáticos.
   - *Contras:* Depende de configuração cross-origin e acopla o bundle Angular ao endereço do host.

---

## 3. Decisão Tomada

1. **Docker Multi-Stage & Redes Isoladas (`docker-compose.yml`):**
   - `api-financas/Dockerfile` (`eclipse-temurin:21-jdk-alpine` -> `21-jre-alpine` com usuário não-root `appuser` e `HEALTHCHECK` em `/actuator/health/readiness`).
   - `web-financas/Dockerfile` (`node:22-alpine` -> `nginxinc/nginx-unprivileged:1.27-alpine` não-root) com `nginx.conf` atuando como proxy reverso `/api/` para `api-financas:8080`.
   - Duas redes Docker: `edge-net` (`web-financas` <-> `api-financas:8080`) e `internal-net` (`api-financas:8081`, `postgres`, `redis`, `postgres-exporter`, `redis-exporter`, `prometheus`, `grafana`).
2. **Observabilidade no Backend (`api-financas`):**
   - Adicionado `micrometer-registry-prometheus` e histogramas HTTP (`50ms` a `2s`) para cálculo de percentis (`p50`, `p95`, `p99`) em `application.yaml`.
   - Criado `application-docker.yaml` isolando `management.server.port=8081` e ativando logs estruturados nativos do Spring Boot em formato ECS JSON (`logging.structured.format.console: ecs`) preservando `correlationId` do MDC.
   - Atualizado `SecurityConfig` para liberar `GET /actuator/prometheus` somente quando `managementPort != serverPort && request.getLocalPort() == managementPort`, mantendo `401 Unauthorized` na porta principal.
3. **Telemetria Hexagonal (`TelemetryPort`):**
   - Criada a porta Java pura `domain.port.TelemetryPort` e o adaptador `infrastructure.observability.MicrometerTelemetryAdapter` registrando contadores de baixa cardinalidade (`atona.auth.login`, `atona.auth.refresh`, `atona.rate.limit.blocked`, `atona.financial.operations`).
4. **Provisionamento como Código (`observability/`):**
   - `prometheus.yml` + `alerts.yml` (6 regras de alerta: disponibilidade, 5xx, latência p95, pico de rate limit, pool HikariCP e exporters de infra).
   - Datasource e dashboard Grafana (`atona-overview.json`) provisionados automaticamente ao subir os containers.

---

## 4. Consequências e Trade-offs

### ✅ Pontos Positivos (Ganhos)
- **Ambiente completo em 1 comando:** `docker compose up -d --build` sobe aplicação, PostgreSQL, Redis, exporters, Prometheus e Grafana prontos para uso sem clique manual.
- **Segurança em profundidade preservada:** porta `8081` inacessível do host e do Nginx; containers da aplicação rodando sem privilégios de `root`.
- **Clean Architecture intacta:** casos de uso continuam independentes de Micrometer via `TelemetryPort` (com `TelemetryPort.noop()` para testes unitários isolados).

### ⚠️ Pontos de Atenção / Custos Aceitos (Trade-offs)
- **Consumo local de RAM ao subir os 8 containers:** a stack completa roda Postgres, Redis, API, Nginx, 2 exporters, Prometheus e Grafana. Mitigação: o desenvolvimento/testes do dia a dia continuam 100% funcionais sem Docker via H2 e Vitest.
- **Ausência de tracing distribuído / agregação central de logs (Loki/Tempo):** nesta etapa adotamos métricas (Prometheus), logs JSON estruturados em stdout (ECS) e correlação por `X-Correlation-Id`, evitando peso operacional prematuro até que haja múltiplos serviços.

---

## 5. Validação e Governança (Fitness Functions / Testes)

- [`CleanArchitectureTest.java`](../../api-financas/src/test/java/peres/lucas/apifinanceira/CleanArchitectureTest.java): garante que `TelemetryPort` em `domain.port` não possui anotações ou imports de frameworks e que UseCases não acoplam com infraestrutura.
- [`MicrometerTelemetryAdapterTest.java`](../../api-financas/src/test/java/peres/lucas/apifinanceira/infrastructure/observability/MicrometerTelemetryAdapterTest.java): valida contadores e tags em `SimpleMeterRegistry`.
- [`ObservabilityIntegrationTest.java`](../../api-financas/src/test/java/peres/lucas/apifinanceira/ObservabilityIntegrationTest.java): valida probes (`/actuator/health/liveness`, `/actuator/health/readiness`), `/actuator/info`, bloqueio `401` em `/actuator/prometheus` na porta principal e exportação das métricas após autenticação.
- [`.github/workflows/ci.yml`](../../.github/workflows/ci.yml) (`docker-ci`): valida `docker compose config`, `promtool check config/rules` e build das imagens Docker em todo push/PR.
