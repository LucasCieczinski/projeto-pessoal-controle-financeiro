package peres.lucas.apifinanceira.infrastructure.observability;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import peres.lucas.apifinanceira.domain.port.TelemetryPort;

import static org.assertj.core.api.Assertions.assertThat;

class MicrometerTelemetryAdapterTest {

    @Test
    void preRegistraContadoresComValorInicialZeroEIncrementaCorretamente() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MicrometerTelemetryAdapter adapter = new MicrometerTelemetryAdapter(registry);

        // Pré-registrados em 0.0 na subida para evitar o Counter Creation Problem no Prometheus
        assertThat(registry.get("atona.auth.login").tag("outcome", "success").counter().count()).isZero();
        assertThat(registry.get("atona.auth.login").tag("outcome", "failure").counter().count()).isZero();
        assertThat(registry.get("atona.auth.refresh").tag("outcome", "reuse_detected").counter().count()).isZero();
        assertThat(registry.get("atona.rate.limit.blocked").tag("bucket", "login").counter().count()).isZero();
        assertThat(registry.get("atona.rate.limit.blocked").tag("bucket", "auth").counter().count()).isZero();
        assertThat(registry.get("atona.financial.operations")
                .tag("domain", "goal")
                .tag("action", "create")
                .counter().count()).isZero();
        assertThat(registry.get("atona.financial.operations")
                .tag("domain", "recommendation")
                .tag("action", "overview")
                .counter().count()).isZero();
        assertThat(registry.get("atona.financial.operations")
                .tag("domain", "recommendation")
                .tag("action", "simulate")
                .counter().count()).isZero();

        adapter.recordLogin(true);
        adapter.recordLogin(false);
        adapter.recordRefresh("success");
        adapter.recordRefresh("reuse_detected");
        adapter.recordRefresh("  ");
        adapter.recordRateLimitBlocked("login");
        adapter.recordFinancialOperation("goal", "deposit");
        adapter.recordFinancialOperation("recommendation", "overview");
        adapter.recordFinancialOperation("recommendation", "simulate");
        adapter.recordFinancialOperation("wishlist", null);

        assertThat(registry.get("atona.auth.login").tag("outcome", "success").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("atona.auth.login").tag("outcome", "failure").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("atona.auth.refresh").tag("outcome", "success").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("atona.auth.refresh").tag("outcome", "reuse_detected").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("atona.auth.refresh").tag("outcome", "unknown").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("atona.rate.limit.blocked").tag("bucket", "login").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("atona.financial.operations")
                .tag("domain", "goal")
                .tag("action", "deposit")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.get("atona.financial.operations")
                .tag("domain", "recommendation")
                .tag("action", "overview")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.get("atona.financial.operations")
                .tag("domain", "recommendation")
                .tag("action", "simulate")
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
