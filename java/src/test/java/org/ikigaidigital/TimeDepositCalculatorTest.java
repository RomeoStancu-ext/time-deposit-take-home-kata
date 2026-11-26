package org.ikigaidigital;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Characterization tests: they pin the current, known-correct behaviour of
 * {@link TimeDepositCalculator#updateBalance(List)} so that the refactoring
 * cannot change it.
 */
public class TimeDepositCalculatorTest {

    private final TimeDepositCalculator calc = new TimeDepositCalculator();

    private double balanceAfterUpdate(String planType, double balance, int days) {
        TimeDeposit deposit = new TimeDeposit(1, planType, balance, days);
        calc.updateBalance(List.of(deposit));
        return deposit.getBalance();
    }

    @ParameterizedTest(name = "{0}, balance {1}, {2} days -> {3}")
    @CsvSource({
        // no interest during the first 30 days, for every plan
        "basic,   12000, 30, 12000.00",
        "student, 12000, 30, 12000.00",
        "premium, 12000, 30, 12000.00",
        "basic,   12000, 0,  12000.00",
        // basic: 1% / 12 as soon as day 31
        "basic,   12000, 31,   12010.00",
        "basic,   12000, 45,   12010.00",
        "basic,   12000, 1000, 12010.00",
        // student: 3% / 12, none from day 366
        "student, 12000, 31,  12030.00",
        "student, 12000, 365, 12030.00",
        "student, 12000, 366, 12000.00",
        "student, 12000, 500, 12000.00",
        // premium: 5% / 12, only after day 45
        "premium, 12000, 31,   12000.00",
        "premium, 12000, 45,   12000.00",
        "premium, 12000, 46,   12050.00",
        "premium, 12000, 1000, 12050.00",
        // interest is rounded to 2 decimals
        "basic,   1000, 31, 1000.83",
        "premium, 1000, 46, 1004.17",
        "student, 1000, 31, 1002.50",
        // exact half cent rounds up (0.125 -> 0.13)
        "basic,   150,  31, 150.13",
        // unknown plan types earn nothing
        "gold,    12000, 100, 12000.00",
    })
    void updateBalance_appliesPlanRules(String planType, double balance, int days, double expected) {
        assertThat(balanceAfterUpdate(planType, balance, days)).isCloseTo(expected, within(0.0001));
    }

    @Test
    void updateBalance_largeBalance() {
        // 1234567 * 1% / 12 = 1028.8058 -> 1028.81
        assertThat(balanceAfterUpdate("basic", 1234567.00, 45)).isCloseTo(1235595.81, within(0.0001));
    }

    @Test
    void updateBalance_updatesEveryDepositInTheList() {
        List<TimeDeposit> deposits = Arrays.asList(
            new TimeDeposit(1, "basic", 12000.0, 31),
            new TimeDeposit(2, "student", 12000.0, 366),
            new TimeDeposit(3, "premium", 12000.0, 46)
        );

        calc.updateBalance(deposits);

        assertThat(deposits).extracting(TimeDeposit::getBalance)
            .containsExactly(12010.0, 12000.0, 12050.0);
    }

    @Test
    void updateBalance_emptyListDoesNothing() {
        calc.updateBalance(List.of());
    }
}
