package tech.kayys.numou.realestate.application.outbox;

import org.junit.jupiter.api.Test;
import tech.kayys.numou.foundation.domain.tenant.TenantId;
import tech.kayys.numou.realestate.spi.outbox.*;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class OutboxOperatorInspectionUseCaseTest {
    @Test
    void authorizationPrecedesReadStoreAccess() {
        TenantId tenant = TenantId.generate();
        var useCase = new OutboxOperatorInspectionUseCase(
                (t, actor) -> { throw new SecurityException("denied"); },
                new OutboxOperatorReadStore() {
                    public OutboxOperatorPage<OutboxDeadLetterSummary, OutboxDeadLetterCursor>
                    findDeadLetters(OutboxDeadLetterQuery q) { fail("store must not be called"); return null; }
                    public OutboxOperatorPage<OutboxRedriveHistoryEntry, OutboxRedriveHistoryCursor>
                    findRedriveHistory(OutboxRedriveHistoryQuery q) { fail("store must not be called"); return null; }
                });
        var query = new OutboxDeadLetterQuery(tenant, null, null, null, null, 10);
        assertThrows(SecurityException.class, () -> useCase.findDeadLetters(tenant, "operator", query));
    }

    @Test
    void rejectsQueryTenantThatDiffersFromTrustedContext() {
        TenantId trusted = TenantId.generate();
        TenantId foreign = TenantId.generate();
        var useCase = new OutboxOperatorInspectionUseCase((t, actor) -> { },
                new OutboxOperatorReadStore() {
                    public OutboxOperatorPage<OutboxDeadLetterSummary, OutboxDeadLetterCursor>
                    findDeadLetters(OutboxDeadLetterQuery q) { fail("store must not be called"); return null; }
                    public OutboxOperatorPage<OutboxRedriveHistoryEntry, OutboxRedriveHistoryCursor>
                    findRedriveHistory(OutboxRedriveHistoryQuery q) { fail("store must not be called"); return null; }
                });
        var query = new OutboxRedriveHistoryQuery(foreign, null, null, null, 10);
        assertThrows(SecurityException.class, () -> useCase.findRedriveHistory(trusted, "operator", query));
    }

    @Test
    void queryLimitsAreStrictlyBounded() {
        TenantId tenant = TenantId.generate();
        assertThrows(IllegalArgumentException.class,
                () -> new OutboxDeadLetterQuery(tenant, null, null, null, null, 101));
        assertThrows(IllegalArgumentException.class,
                () -> new OutboxRedriveHistoryQuery(tenant, null, null, null, 0));
    }
}
