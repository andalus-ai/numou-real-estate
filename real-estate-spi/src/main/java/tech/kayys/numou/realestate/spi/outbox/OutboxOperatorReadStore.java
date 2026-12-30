package tech.kayys.numou.realestate.spi.outbox;

/** Tenant-scoped metadata-only operator inspection boundary. */
public interface OutboxOperatorReadStore {
    OutboxOperatorPage<OutboxDeadLetterSummary, OutboxDeadLetterCursor> findDeadLetters(OutboxDeadLetterQuery query);
    OutboxOperatorPage<OutboxRedriveHistoryEntry, OutboxRedriveHistoryCursor> findRedriveHistory(OutboxRedriveHistoryQuery query);
}
