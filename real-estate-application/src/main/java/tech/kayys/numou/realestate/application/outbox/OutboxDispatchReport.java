package tech.kayys.numou.realestate.application.outbox;

public record OutboxDispatchReport(int claimed, int published, int rescheduled, int deadLettered) {
    public OutboxDispatchReport {
        if (claimed < 0 || published < 0 || rescheduled < 0 || deadLettered < 0
                || published + rescheduled + deadLettered > claimed) {
            throw new IllegalArgumentException("invalid dispatch counts");
        }
    }
}
