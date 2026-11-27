package org.ikigaidigital.adapter.out.persistence;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.application.TimeDepositDetails;
import org.ikigaidigital.application.Withdrawal;
import org.ikigaidigital.application.port.TimeDepositRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@Repository
public class JdbcTimeDepositRepository implements TimeDepositRepository {

    static final int DEFAULT_BATCH_SIZE = 500;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final int batchSize;

    @Autowired
    public JdbcTimeDepositRepository(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this(jdbc, transactionManager, DEFAULT_BATCH_SIZE);
    }

    JdbcTimeDepositRepository(JdbcTemplate jdbc, PlatformTransactionManager transactionManager, int batchSize) {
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
     * Processes deposits in id order, one transaction per batch. Rows are locked with
     * FOR UPDATE SKIP LOCKED: two concurrent calls never update the same row, and a batch
     * that fails only rolls back itself.
     */
    @Override
    public void updateAllBalances(Consumer<List<TimeDeposit>> balanceUpdater) {
        Integer lastId = 0;
        while (lastId != null) {
            int afterId = lastId;
            lastId = transaction.execute(status -> updateNextBatch(afterId, balanceUpdater));
        }
    }

    private Integer updateNextBatch(int afterId, Consumer<List<TimeDeposit>> balanceUpdater) {
        List<TimeDeposit> batch = jdbc.query(
            "SELECT id, planType, balance, days FROM timeDeposits WHERE id > ? ORDER BY id LIMIT ? FOR UPDATE SKIP LOCKED",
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
