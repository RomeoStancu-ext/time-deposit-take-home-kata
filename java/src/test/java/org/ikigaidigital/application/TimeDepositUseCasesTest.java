package org.ikigaidigital.application;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.TimeDepositCalculator;
import org.ikigaidigital.application.port.TimeDepositRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

class TimeDepositUseCasesTest {

    private final TimeDeposit basic = new TimeDeposit(1, "basic", 12000.0, 31);
    private final TimeDeposit premium = new TimeDeposit(2, "premium", 12000.0, 46);
    private final Withdrawal withdrawal = new Withdrawal(10, new BigDecimal("50.00"), LocalDate.of(2024, 1, 15));
    private final FakeRepository repository = new FakeRepository(List.of(
        new TimeDepositDetails(basic, List.of(withdrawal)),
        new TimeDepositDetails(premium, List.of())
    ));

    @Test
    void getAllTimeDeposits_returnsEverythingFromTheRepository() {
        assertThat(new GetAllTimeDeposits(repository).execute()).isEqualTo(repository.details);
    }

    @Test
    void updateAllBalances_appliesInterestToEveryDeposit() {
        new UpdateAllBalances(repository, new TimeDepositCalculator()).execute();

        assertThat(basic.getBalance()).isEqualTo(12010.0);
        assertThat(premium.getBalance()).isEqualTo(12050.0);
    }

    private static class FakeRepository implements TimeDepositRepository {
        private final List<TimeDepositDetails> details;

        FakeRepository(List<TimeDepositDetails> details) {
            this.details = details;
        }

        @Override
        public List<TimeDepositDetails> findAll() {
            return details;
        }

        @Override
        public void updateAllBalances(Consumer<List<TimeDeposit>> balanceUpdater) {
            balanceUpdater.accept(details.stream().map(TimeDepositDetails::deposit).toList());
        }
    }
}
