package tech.kayys.numou.realestate.adapter.persistence.postgres;

/**
 * Host-provided authorization for privileged, non-user outbox operations.
 * Implementations must resolve the executing workload identity from trusted
 * deployment/runtime credentials and fail closed when capability is absent.
 */
@FunctionalInterface
public interface SystemWorkerContext {
    String OUTBOX_DISPATCH = "real-estate.outbox.dispatch";
    String OUTBOX_OPERATOR_REDRIVE = "real-estate.outbox.operator-redrive";
    String OUTBOX_OPERATIONS_READ = "real-estate.outbox.operations-read";

    void requireCapability(String capability);

    /** Expected PostgreSQL login role for the dedicated worker DataSource. */
    default String databaseRole() {
        return "numou_real_estate_outbox_worker";
    }
}
