package org.ikigaidigital.performance;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.TimeDepositCalculator;
import org.ikigaidigital.adapter.out.persistence.JdbcTimeDepositRepository;
import org.ikigaidigital.application.TimeDepositDetails;
import org.ikigaidigital.application.UpdateAlreadyInProgressException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * Scalability phase. Run with: mvn verify -Pperformance
 *
 * Assertions are limited to deterministic facts (correctness, batch sizes, number of SQL statements).
 * Timings and memory are only reported (console and target/performance-report.txt), never asserted.
 */
@Tag("performance")
@JdbcTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ScalabilityPerformanceIT {

    private static final int LARGE_DATASET = 200_000;
    private static final int WITHDRAWALS_PER_DEPOSIT = 2;
    private static final Path REPORT = Path.of("target", "performance-report.txt");

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactionManager;

    @BeforeAll
    static void startReport() throws IOException {
        Files.createDirectories(REPORT.getParent());
        Files.writeString(REPORT, "Scalability report\n==================\n");
    }

    @AfterAll
    static void printWhereTheReportIs() {
        System.out.println("Performance report written to " + REPORT.toAbsolutePath());
    }

    // 1. Volume: 200k deposits with withdrawals ---------------------------------------------------------------

    @Test
    void updateBalancesOn200kDeposits_usesBoundedBatches() {
        seed(LARGE_DATASET, WITHDRAWALS_PER_DEPOSIT);
        int batchSize = 500;
        JdbcTimeDepositRepository repository = new JdbcTimeDepositRepository(jdbc, transactionManager, batchSize);
        TimeDepositCalculator calculator = new TimeDepositCalculator();
        List<Integer> sampleIds = List.of(1, 2, 3, 77_777, LARGE_DATASET);
        List<TimeDeposit> expected = sampleIds.stream().map(this::loadDeposit).toList();
        calculator.updateBalance(expected);

        AtomicInteger deposits = new AtomicInteger();
        AtomicInteger batches = new AtomicInteger();
        AtomicInteger largestBatch = new AtomicInteger();
        MemoryProbe probe = MemoryProbe.start();
        long started = System.nanoTime();
        repository.updateAllBalances(batch -> {
            deposits.addAndGet(batch.size());
            batches.incrementAndGet();
            largestBatch.accumulateAndGet(batch.size(), Math::max);
            calculator.updateBalance(batch);
        });
        long millis = (System.nanoTime() - started) / 1_000_000;
        probe.stop();

        report("update-balances, %,d deposits, %,d withdrawals, batch size %d".formatted(
            LARGE_DATASET, LARGE_DATASET * WITHDRAWALS_PER_DEPOSIT, batchSize));
        report("  time: %,d ms | batches: %,d | largest batch held in memory: %d rows".formatted(millis, batches.get(), largestBatch.get()));
        report("  peak heap growth: %d MB | total allocated: %d MB".formatted(probe.peakHeapGrowthMb(), probe.allocatedMb()));

        // Deterministic: every row is processed exactly once and never more than one batch is held in memory.
        assertThat(deposits.get()).isEqualTo(LARGE_DATASET);
        assertThat(largestBatch.get()).isLessThanOrEqualTo(batchSize);
        assertThat(batches.get()).isEqualTo((LARGE_DATASET + batchSize - 1) / batchSize);
        for (int i = 0; i < sampleIds.size(); i++) {
            assertThat(loadDeposit(sampleIds.get(i)).getBalance()).isEqualTo(expected.get(i).getBalance());
        }
    }

    @Test
    void getAllOn200kDeposits_loadsEverythingInMemory_documentedLimit() {
        seed(LARGE_DATASET, WITHDRAWALS_PER_DEPOSIT);
        JdbcTimeDepositRepository repository = new JdbcTimeDepositRepository(jdbc, transactionManager);

        MemoryProbe probe = MemoryProbe.start();
        long started = System.nanoTime();
        List<TimeDepositDetails> all = repository.findAll();
        long millis = (System.nanoTime() - started) / 1_000_000;
        probe.stop();

        report("GET /time-deposits (findAll), %,d deposits with withdrawals".formatted(LARGE_DATASET));
        report("  time: %,d ms | peak heap growth: %d MB | total allocated: %d MB".formatted(millis, probe.peakHeapGrowthMb(), probe.allocatedMb()));
        report("  NOTE: findAll is not paginated, the whole result is materialised (see README, next steps).");

        assertThat(all).hasSize(LARGE_DATASET);
        assertThat(all.get(0).withdrawals()).hasSize(WITHDRAWALS_PER_DEPOSIT);
    }

    // 2. No N+1 -----------------------------------------------------------------------------------------------

    @Test
    void getAll_issuesTheSameNumberOfStatementsRegardlessOfSize() {
        CountingDataSource counting = new CountingDataSource(jdbc.getDataSource());
        JdbcTimeDepositRepository repository = new JdbcTimeDepositRepository(new JdbcTemplate(counting.dataSource()), transactionManager);

        seed(10, 3);
        counting.reset();
        repository.findAll();
        int statementsForTen = counting.statementCount();

        seed(5_000, 3);
        counting.reset();
        repository.findAll();
        int statementsForFiveThousand = counting.statementCount();

        report("findAll SQL statements: N=10 -> %d, N=5000 -> %d".formatted(statementsForTen, statementsForFiveThousand));
        assertThat(statementsForFiveThousand).isEqualTo(statementsForTen).isEqualTo(2);
    }

    // 3. Concurrency ------------------------------------------------------------------------------------------

    @Test
    void secondUpdateWhileOneIsRunning_isRejectedAndNothingIsAppliedTwice() throws Exception {
        seedFlat(1_000);
        JdbcTimeDepositRepository repository = new JdbcTimeDepositRepository(jdbc, transactionManager, 100);
        CountDownLatch firstIsRunning = new CountDownLatch(1);
        CountDownLatch letFirstContinue = new CountDownLatch(1);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<?> first = executor.submit(() -> repository.updateAllBalances(batch -> {
                firstIsRunning.countDown();
                await(letFirstContinue);
                batch.forEach(deposit -> deposit.setBalance(deposit.getBalance() + 1.5));
            }));
            assertThat(firstIsRunning.await(30, TimeUnit.SECONDS)).isTrue();

            Throwable second = catchThrowable(() -> repository.updateAllBalances(
                batch -> batch.forEach(deposit -> deposit.setBalance(deposit.getBalance() + 1.5))));
            letFirstContinue.countDown();
            first.get(60, TimeUnit.SECONDS);

            // Every deposit received the interest exactly once, by the first call only.
            assertThat(countWithBalance(1001.50)).isEqualTo(1_000);
            assertThat(second).isInstanceOf(UpdateAlreadyInProgressException.class);
            report("concurrency: second update while one was running -> rejected, 1000/1000 deposits updated once");
        } finally {
            letFirstContinue.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void simultaneousUpdates_neverDeadlockAndNeverLeaveDepositsPartiallyUpdated() throws Exception {
        seedFlat(5_000);
        JdbcTimeDepositRepository repository = new JdbcTimeDepositRepository(jdbc, transactionManager, 100);
        ExecutorService executor = Executors.newFixedThreadPool(4);
        try {
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Boolean>> calls = java.util.stream.IntStream.range(0, 4).mapToObj(i -> executor.submit(() -> {
                await(go);
                try {
                    repository.updateAllBalances(batch -> batch.forEach(deposit -> deposit.setBalance(deposit.getBalance() + 1.0)));
                    return true;
                } catch (UpdateAlreadyInProgressException rejected) {
                    return false;
                }
            })).toList();
            go.countDown();

            int accepted = 0;
            for (Future<Boolean> call : calls) {
                if (call.get(120, TimeUnit.SECONDS)) { // a timeout here would mean a deadlock
                    accepted++;
                }
            }

            // Whatever interleaving happened, every deposit got exactly one increment per accepted call.
            assertThat(accepted).isGreaterThanOrEqualTo(1);
            assertThat(countWithBalance(1000.0 + accepted)).isEqualTo(5_000);
            report("concurrency: 4 simultaneous updates -> %d accepted, %d rejected, all 5000 deposits consistent".formatted(accepted, 4 - accepted));
        } finally {
            executor.shutdownNow();
        }
    }

    // 5. Index on withdrawals.timeDepositId -----------------------------------------------------------------

    @Test
    void withdrawalsLookupByDepositUsesTheIndex() {
        seed(LARGE_DATASET, WITHDRAWALS_PER_DEPOSIT);
        String lookup = "SELECT id, amount, date FROM withdrawals WHERE timeDepositId = 123456";

        List<String> withIndex = explain(lookup);
        List<String> withoutIndex = new TransactionTemplate(transactionManager).execute(status -> {
            jdbc.execute("DROP INDEX idx_withdrawals_time_deposit_id");
            List<String> plan = explain(lookup);
            status.setRollbackOnly(); // restores the index
            return plan;
        });

        report("EXPLAIN ANALYZE of: " + lookup);
        report("  with idx_withdrawals_time_deposit_id:");
        withIndex.forEach(line -> report("    " + line));
        report("  without the index (rolled back afterwards):");
        withoutIndex.forEach(line -> report("    " + line));

        assertThat(String.join("\n", withIndex)).contains("idx_withdrawals_time_deposit_id");
        assertThat(String.join("\n", withoutIndex)).contains("Seq Scan");
    }

    // helpers ------------------------------------------------------------------------------------------------

    private void seed(int deposits, int withdrawalsPerDeposit) {
        resetTables();
        jdbc.update("""
            INSERT INTO timeDeposits (planType, days, balance)
            SELECT (ARRAY['basic', 'student', 'premium'])[1 + (g % 3)], (g % 800) + 1, 1000 + (g % 5000) * 10.25
            FROM generate_series(1, ?) AS g
            ORDER BY g
            """, deposits);
        jdbc.update("""
            INSERT INTO withdrawals (timeDepositId, amount, date)
            SELECT d.id, 10 + (g % 7), DATE '2024-01-01' + ((d.id + g) % 365)
            FROM timeDeposits d, generate_series(1, ?) AS g
            """, withdrawalsPerDeposit);
        jdbc.execute("ANALYZE");
    }

    private void seedFlat(int deposits) {
        resetTables();
        jdbc.update("""
            INSERT INTO timeDeposits (planType, days, balance)
            SELECT 'basic', 45, 1000.00 FROM generate_series(1, ?)
            """, deposits);
    }

    private void resetTables() {
        jdbc.execute("TRUNCATE withdrawals, timeDeposits RESTART IDENTITY");
    }

    private TimeDeposit loadDeposit(int id) {
        return jdbc.queryForObject("SELECT id, planType, balance, days FROM timeDeposits WHERE id = ?",
            (rs, row) -> new TimeDeposit(rs.getInt("id"), rs.getString("planType"), rs.getDouble("balance"), rs.getInt("days")), id);
    }

    private int countWithBalance(double balance) {
        return jdbc.queryForObject("SELECT count(*) FROM timeDeposits WHERE balance = ?::numeric", Integer.class, balance);
    }

    private List<String> explain(String sql) {
        return jdbc.queryForList("EXPLAIN (ANALYZE, COSTS OFF) " + sql, String.class);
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(60, TimeUnit.SECONDS)) {
                throw new IllegalStateException("timed out waiting for latch");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static void report(String line) {
        System.out.println(line);
        try {
            Files.writeString(REPORT, line + System.lineSeparator(), StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Samples the used heap while the measured code runs (garbage included, so the peak is an upper bound). */
    private static final class MemoryProbe {
        private final long baselineHeap;
        private final long baselineAllocated;
        private final Thread sampler;
        private volatile boolean running = true;
        private volatile long peakHeap;

        private MemoryProbe() {
            System.gc();
            baselineHeap = usedHeap();
            peakHeap = baselineHeap;
            baselineAllocated = allocatedByCurrentThread();
            sampler = new Thread(() -> {
                while (running) {
                    peakHeap = Math.max(peakHeap, usedHeap());
                    try {
                        Thread.sleep(5);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            });
            sampler.setDaemon(true);
            sampler.start();
        }

        static MemoryProbe start() {
            return new MemoryProbe();
        }

        private long allocated;

        void stop() {
            allocated = allocatedByCurrentThread() - baselineAllocated;
            running = false;
            sampler.interrupt();
        }

        long peakHeapGrowthMb() {
            return Math.max(0, peakHeap - baselineHeap) / (1024 * 1024);
        }

        long allocatedMb() {
            return allocated / (1024 * 1024);
        }

        private static long usedHeap() {
            Runtime runtime = Runtime.getRuntime();
            return runtime.totalMemory() - runtime.freeMemory();
        }

        private static long allocatedByCurrentThread() {
            return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean())
                .getThreadAllocatedBytes(Thread.currentThread().getId());
        }
    }
}
