package org.ikigaidigital.adapter.out.persistence;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.application.TimeDepositDetails;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@JdbcTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JdbcTimeDepositRepositoryIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactionManager;

    @BeforeEach
    void insertFixtures() {
        jdbc.update("DELETE FROM withdrawals");
        jdbc.update("DELETE FROM timeDeposits");
        jdbc.update("INSERT INTO timeDeposits (id, planType, days, balance) VALUES (1, 'basic', 45, 12000.00), (2, 'premium', 60, 12000.00), (3, 'student', 400, 500.00)");
        jdbc.update("INSERT INTO withdrawals (id, timeDepositId, amount, date) VALUES "
            + "(1, 1, 10.00, DATE '2024-02-01'), (2, 1, 20.00, DATE '2024-01-01'), (3, 2, 30.00, DATE '2024-03-01')");
    }

    @Test
    void findAll_returnsDepositsOrderedByIdWithOrderedWithdrawals() {
        List<TimeDepositDetails> all = new JdbcTimeDepositRepository(jdbc, transactionManager).findAll();

        assertThat(all).extracting(details -> details.deposit().getId()).containsExactly(1, 2, 3);
        assertThat(all.get(0).deposit().getBalance()).isEqualTo(12000.0);
        assertThat(all.get(0).withdrawals()).extracting(w -> w.amount())
            .containsExactly(new BigDecimal("20.00"), new BigDecimal("10.00"));
        assertThat(all.get(2).withdrawals()).isEmpty();
    }

    @Test
    void updateAllBalances_persistsChangesAcrossSeveralBatches() {
        JdbcTimeDepositRepository repository = new JdbcTimeDepositRepository(jdbc, transactionManager, 2);

        repository.updateAllBalances(batch -> batch.forEach(deposit -> deposit.setBalance(deposit.getBalance() + 1.5)));

        assertThat(repository.findAll()).extracting(details -> details.deposit().getBalance())
            .containsExactly(12001.5, 12001.5, 501.5);
    }

    @Test
    void updateAllBalances_handsEveryDepositToTheUpdaterExactlyOnce() {
        JdbcTimeDepositRepository repository = new JdbcTimeDepositRepository(jdbc, transactionManager, 2);
        List<Integer> seenIds = new java.util.ArrayList<>();

        repository.updateAllBalances(batch -> batch.forEach((TimeDeposit deposit) -> seenIds.add(deposit.getId())));

        assertThat(seenIds).containsExactly(1, 2, 3);
    }
}
