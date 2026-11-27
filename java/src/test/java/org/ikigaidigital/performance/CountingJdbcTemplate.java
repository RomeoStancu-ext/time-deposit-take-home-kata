package org.ikigaidigital.performance;

import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCallback;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.core.StatementCallback;
import org.springframework.lang.Nullable;

import javax.sql.DataSource;
import java.util.concurrent.atomic.AtomicInteger;

/** JdbcTemplate that counts the SQL statements it executes (all query/update paths go through these two hooks). */
class CountingJdbcTemplate extends JdbcTemplate {

    private final AtomicInteger statements = new AtomicInteger();

    CountingJdbcTemplate(DataSource dataSource) {
        super(dataSource);
    }

    int statementCount() {
        return statements.get();
    }

    void reset() {
        statements.set(0);
    }

    @Override
    @Nullable
    public <T> T execute(PreparedStatementCreator psc, PreparedStatementCallback<T> action) {
        statements.incrementAndGet();
        return super.execute(psc, action);
    }

    @Override
    @Nullable
    public <T> T execute(StatementCallback<T> action) {
        statements.incrementAndGet();
        return super.execute(action);
    }

    @Override
    @Nullable
    public <T> T execute(ConnectionCallback<T> action) {
        // Not counted: it only borrows a connection. Statements issued inside are counted by the hooks above.
        return super.execute(action);
    }
}
