package org.ikigaidigital;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/** Generated cases proving the refactored calculator is bit-for-bit equivalent to the original. */
class TimeDepositCalculatorEquivalenceTest {

    private static final String[] PLANS = {"basic", "student", "premium", "unknown"};

    @Test
    void everyPlanAndDayCombinationMatchesTheOriginal() {
        List<TimeDeposit> original = new ArrayList<>();
        List<TimeDeposit> refactored = new ArrayList<>();
        Random random = new Random(42); // fixed seed: the generated cases are reproducible

        int id = 0;
        for (String plan : PLANS) {
            for (int days = 0; days <= 800; days++) {
                for (double balance : new double[] {0.0, 0.01, 150.0, 12000.0}) {
                    add(original, refactored, ++id, plan, balance, days);
                }
                // random balances with cents, including values near rounding boundaries
                for (int i = 0; i < 25; i++) {
                    double balance = Math.round(random.nextDouble() * 5_000_000 * 100) / 100.0;
                    add(original, refactored, ++id, plan, balance, days);
                }
            }
        }

        new LegacyTimeDepositCalculator().updateBalance(original);
        new TimeDepositCalculator().updateBalance(refactored);

        assertThat(refactored).hasSize(original.size());
        for (int i = 0; i < original.size(); i++) {
            assertThat(refactored.get(i).getBalance())
                .as("%s, %d days", original.get(i).getPlanType(), original.get(i).getDays())
                .isEqualTo(original.get(i).getBalance());
        }
    }

    private static void add(List<TimeDeposit> original, List<TimeDeposit> refactored, int id, String plan, double balance, int days) {
        original.add(new TimeDeposit(id, plan, balance, days));
        refactored.add(new TimeDeposit(id, plan, balance, days));
    }
}
