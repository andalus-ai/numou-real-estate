package tech.kayys.numou.realestate.spi.outbox;

import java.util.List;

/** Bounded page with an optional keyset cursor for the next request. */
public record OutboxOperatorPage<T, C>(List<T> items, C nextCursor) {
    public OutboxOperatorPage { items = List.copyOf(items); }
    public boolean hasMore() { return nextCursor != null; }
}
