package peres.lucas.apifinanceira.domain.port;

/**
 * Porta de telemetria agnóstica de framework para registro de eventos de negócio e segurança.
 */
public interface TelemetryPort {

    void recordLogin(boolean success);

    void recordRefresh(String outcome);

    void recordRateLimitBlocked(String bucket);

    void recordFinancialOperation(String domain, String action);

    static TelemetryPort noop() {
        return new TelemetryPort() {
            @Override
            public void recordLogin(boolean success) {
            }

            @Override
            public void recordRefresh(String outcome) {
            }

            @Override
            public void recordRateLimitBlocked(String bucket) {
            }

            @Override
            public void recordFinancialOperation(String domain, String action) {
            }
        };
    }
}
