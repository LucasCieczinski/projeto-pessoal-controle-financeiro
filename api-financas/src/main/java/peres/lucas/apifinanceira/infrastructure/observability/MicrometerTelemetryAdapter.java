package peres.lucas.apifinanceira.infrastructure.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;
import peres.lucas.apifinanceira.domain.port.TelemetryPort;

import java.util.List;
import java.util.Map;

@Component
public class MicrometerTelemetryAdapter implements TelemetryPort {

    private static final Map<String, List<String>> KNOWN_FINANCIAL_OPERATIONS = Map.of(
            "movement", List.of("create", "update", "delete"),
            "goal", List.of("create", "update", "delete", "deposit", "withdraw"),
            "debt", List.of("create", "update", "delete", "pay_installment"),
            "wishlist", List.of("create", "update", "delete", "purchase"),
            "recommendation", List.of("overview", "simulate")
    );

    private final MeterRegistry meterRegistry;

    public MicrometerTelemetryAdapter(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
        preRegisterCounters();
    }

    private void preRegisterCounters() {
        for (String outcome : List.of("success", "failure")) {
            loginCounter(outcome);
        }
        for (String outcome : List.of("success", "expired", "invalid", "reuse_detected")) {
            refreshCounter(outcome);
        }
        for (String bucket : List.of("login", "auth")) {
            rateLimitCounter(bucket);
        }
        KNOWN_FINANCIAL_OPERATIONS.forEach((domain, actions) -> {
            for (String action : actions) {
                financialOperationCounter(domain, action);
            }
        });
    }

    @Override
    public void recordLogin(boolean success) {
        loginCounter(success ? "success" : "failure").increment();
    }

    @Override
    public void recordRefresh(String outcome) {
        refreshCounter(sanitize(outcome)).increment();
    }

    @Override
    public void recordRateLimitBlocked(String bucket) {
        rateLimitCounter(sanitize(bucket)).increment();
    }

    @Override
    public void recordFinancialOperation(String domain, String action) {
        financialOperationCounter(sanitize(domain), sanitize(action)).increment();
    }

    private Counter loginCounter(String outcome) {
        return Counter.builder("atona.auth.login")
                .description("Total de tentativas de login")
                .tag("outcome", outcome)
                .register(meterRegistry);
    }

    private Counter refreshCounter(String outcome) {
        return Counter.builder("atona.auth.refresh")
                .description("Total de tentativas de renovação de sessão")
                .tag("outcome", outcome)
                .register(meterRegistry);
    }

    private Counter rateLimitCounter(String bucket) {
        return Counter.builder("atona.rate.limit.blocked")
                .description("Total de requisições bloqueadas por rate limiting")
                .tag("bucket", bucket)
                .register(meterRegistry);
    }

    private Counter financialOperationCounter(String domain, String action) {
        return Counter.builder("atona.financial.operations")
                .description("Total de operações financeiras executadas")
                .tag("domain", domain)
                .tag("action", action)
                .register(meterRegistry);
    }

    private String sanitize(String value) {
        if (value == null || value.isBlank()) {
            return "unknown";
        }
        return value.trim().toLowerCase();
    }
}
