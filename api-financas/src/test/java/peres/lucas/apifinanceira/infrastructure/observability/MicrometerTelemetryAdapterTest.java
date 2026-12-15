package peres.lucas.apifinanceira.infrastructure.observability;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import peres.lucas.apifinanceira.domain.port.TelemetryPort;

import static org.assertj.core.api.Assertions.assertThat;

class MicrometerTelemetryAdapterTest {

    @Test
    void registraContadoresDeAutenticacaoRateLimitEOperacoesFinanceiras() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MicrometerTelemetryAdapter adapter = new MicrometerTelemetryAdapter(registry);

        adapter.recordLogin(true);
        adapter.recordLogin(false);
        adapter.recordRefresh("success");
        adapter.recordRefresh("  ");
        adapter.recordRateLimitBlocked("login");
        adapter.recordFinancialOperation("goal", "deposit");
        adapter.recordFinancialOperation("wishlist", null);

        assertThat(registry.get("atona.auth.login").tag("outcome", "success").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("atona.auth.login").tag("outcome", "failure").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("atona.auth.refresh").tag("outcome", "success").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("atona.auth.refresh").tag("outcome", "unknown").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("atona.rate.limit.blocked").tag("bucket", "login").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("atona.financial.operations")
                .tag("domain", "goal")
                .tag("action", "deposit")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.get("atona.financial.operations")
                .tag("domain", "wishlist")
                .tag("action", "unknown")
                .counter().count()).isEqualTo(1.0);
    }

    @Test
    void noopTelemetryNaoLancaExcecao() {
        TelemetryPort noop = TelemetryPort.noop();
        noop.recordLogin(true);
        noop.recordRefresh("expired");
        noop.recordRateLimitBlocked("auth");
        noop.recordFinancialOperation("movement", "create");
    }
}
