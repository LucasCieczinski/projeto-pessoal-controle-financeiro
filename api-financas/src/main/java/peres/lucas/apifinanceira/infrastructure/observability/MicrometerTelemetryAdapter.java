package peres.lucas.apifinanceira.infrastructure.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;
import peres.lucas.apifinanceira.domain.port.TelemetryPort;

@Component
public class MicrometerTelemetryAdapter implements TelemetryPort {

    private final MeterRegistry meterRegistry;

    public MicrometerTelemetryAdapter(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @Override
    public void recordLogin(boolean success) {
        Counter.builder("atona.auth.login")
                .description("Total de tentativas de login")
                .tag("outcome", success ? "success" : "failure")
                .register(meterRegistry)
                .increment();
    }

    @Override
    public void recordRefresh(String outcome) {
        Counter.builder("atona.auth.refresh")
                .description("Total de tentativas de renovação de sessão")
                .tag("outcome", sanitize(outcome))
                .register(meterRegistry)
                .increment();
    }

    @Override
    public void recordRateLimitBlocked(String bucket) {
        Counter.builder("atona.rate.limit.blocked")
                .description("Total de requisições bloqueadas por rate limiting")
                .tag("bucket", sanitize(bucket))
                .register(meterRegistry)
                .increment();
    }

    @Override
    public void recordFinancialOperation(String domain, String action) {
        Counter.builder("atona.financial.operations")
                .description("Total de operações financeiras executadas")
                .tag("domain", sanitize(domain))
                .tag("action", sanitize(action))
                .register(meterRegistry)
                .increment();
    }

    private String sanitize(String value) {
        if (value == null || value.isBlank()) {
            return "unknown";
        }
        return value.trim().toLowerCase();
    }
}
