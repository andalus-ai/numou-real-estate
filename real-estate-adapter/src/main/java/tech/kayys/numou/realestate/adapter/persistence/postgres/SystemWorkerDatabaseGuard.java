package tech.kayys.numou.realestate.adapter.persistence.postgres;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;

/** Verifies privileged worker operations use the dedicated least-privilege PostgreSQL login role. */
final class SystemWorkerDatabaseGuard {
    private SystemWorkerDatabaseGuard() { }

    static void requireWorkerRole(Connection connection, SystemWorkerContext context) throws SQLException {
        String expected = Objects.requireNonNull(context.databaseRole(), "worker database role cannot be null");
        if (expected.isBlank()) throw new SecurityException("worker database role cannot be blank");
        try (PreparedStatement statement = connection.prepareStatement("SELECT current_user");
             ResultSet row = statement.executeQuery()) {
            if (!row.next() || !expected.equals(row.getString(1))) {
                throw new SecurityException("outbox system operation must use the dedicated worker database role");
            }
        }
    }
}
