package org.ikigaidigital.adapter.out.persistence;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.application.TimeDepositDetails;
import org.ikigaidigital.application.UpdateAlreadyInProgressException;
import org.ikigaidigital.application.Withdrawal;
import org.ikigaidigital.application.port.TimeDepositRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@Repository
public class JdbcTimeDepositRepository implements TimeDepositRepository {

    static final int DEFAULT_BATCH_SIZE = 500;
    private static final long UPDATE_LOCK_KEY = 7_243_001L; // arbitrary application-wide advisory lock id

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final int batchSize;

    @Autowired
    public JdbcTimeDepositRepository(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this(jdbc, transactionManager, DEFAULT_BATCH_SIZE);
    }

    public JdbcTimeDepositRepository(JdbcTemplate jdbc, PlatformTransactionManager transactionManager, int batchSize) {
        this.jdbc = jdbc;
        this.transaction = new TransactionTemplate(transactionManager);
        this.batchSize = batchSize;
    }

    @Override
    public List<TimeDepositDetails> findAll() {
        // Two queries for the whole result (not one per deposit), so there is no N+1.
        List<TimeDeposit> deposits = jdbc.query(
            "SELECT id, planType, balance, days FROM timeDeposits ORDER BY id",
            (rs, row) -> new TimeDeposit(rs.getInt("id"), rs.getString("planType"), rs.getDouble("balance"), rs.getInt("days")));

        Map<Integer, List<Withdrawal>> withdrawalsByDeposit = new HashMap<>();
        jdbc.query("SELECT id, timeDepositId, amount, date FROM withdrawals ORDER BY date, id", rs -> {
            withdrawalsByDeposit
                .computeIfAbsent(rs.getInt("timeDepositId"), key -> new ArrayList<>())
                .add(new Withdrawal(rs.getInt("id"), rs.getBigDecimal("amount"), rs.getObject("date", LocalDate.class)));
        });

        return deposits.stream()
            .map(deposit -> new TimeDepositDetails(deposit, withdrawalsByDeposit.getOrDefault(deposit.getId(), List.of())))
            .toList();
    }

    /**
     * Concurrency strategy: only one update may run at a time, and a second concurrent call is
     * REJECTED with {@link UpdateAlreadyInProgressException} (HTTP 409). The exclusion is a
     * PostgreSQL session-level advisory lock held for the whole run, so it also works across
     * several application instances.
     *
     * Row locks alone (FOR UPDATE, even with SKIP LOCKED) are not enough: they only stop two
     * calls from touching the same row at the same moment, and a fast call could still re-update
     * rows that a slower one had already committed, applying the interest twice.
     *
     * Rows are then processed in id order, one transaction per batch, so a failure only rolls
     * back the current batch and memory stays bounded. Because a single updater runs at a time
     * and always locks rows in id order, there is no deadlock. Note that the advisory lock holds
     * one pooled connection while batches use another, so the pool needs at least two connections.
     * The lock is released in a finally block on that same connection; if the process dies,
     * PostgreSQL releases it when the session closes.
     *
     * Known limits: the run is atomic per batch, not as a whole (a failure at batch 200 of 400 leaves
     * the first 200 committed, and a retry would apply interest to them again), and a concurrent read
     * can see partially updated balances. Marking each row with the last processed period would fix both.
     */
    @Override
    public void updateAllBalances(Consumer<List<TimeDeposit>> balanceUpdater) {
        jdbc.execute((ConnectionCallback<Void>) lockConnection -> {
            if (!tryAcquireUpdateLock(lockConnection)) {
                throw new UpdateAlreadyInProgressException();
            }
            try {
                updateInBatches(balanceUpdater);
            } finally {
                releaseUpdateLock(lockConnection);
            }
            return null;
        });
    }

    private void updateInBatches(Consumer<List<TimeDeposit>> balanceUpdater) {
        Integer lastId = 0;
        while (lastId != null) {
            int afterId = lastId;
            lastId = transaction.execute(status -> updateNextBatch(afterId, balanceUpdater));
        }
    }

    private static boolean tryAcquireUpdateLock(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT pg_try_advisory_lock(?)")) {
            statement.setLong(1, UPDATE_LOCK_KEY);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getBoolean(1);
            }
        }
    }

    private static void releaseUpdateLock(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT pg_advisory_unlock(?)")) {
            statement.setLong(1, UPDATE_LOCK_KEY);
            statement.execute();
        }
    }

    private Integer updateNextBatch(int afterId, Consumer<List<TimeDeposit>> balanceUpdater) {
        List<TimeDeposit> batch = jdbc.query(
            "SELECT id, planType, balance, days FROM timeDeposits WHERE id > ? ORDER BY id LIMIT ? FOR UPDATE",
            (rs, row) -> new TimeDeposit(rs.getInt("id"), rs.getString("planType"), rs.getDouble("balance"), rs.getInt("days")),
            afterId, batchSize);
        if (batch.isEmpty()) {
            return null;
        }

        balanceUpdater.accept(batch);

        // The domain works with Double; the conversion to NUMERIC(12,2) happens only here.
        jdbc.batchUpdate("UPDATE timeDeposits SET balance = ? WHERE id = ?", batch, batch.size(),
            (ps, deposit) -> {
                ps.setBigDecimal(1, BigDecimal.valueOf(deposit.getBalance()).setScale(2, RoundingMode.HALF_UP));
                ps.setInt(2, deposit.getId());
            });
        return batch.get(batch.size() - 1).getId();
    }
}
