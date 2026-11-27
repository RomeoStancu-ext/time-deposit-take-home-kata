package org.ikigaidigital.interest;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.TimeDepositCalculator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class InterestPoliciesTest {

    private static TimeDeposit deposit(String planType, double balance, int days) {
        return new TimeDeposit(1, planType, balance, days);
    }

    @ParameterizedTest(name = "basic, {0} days -> {1}")
    @CsvSource({"31, 10.0", "1000, 10.0"})
    void basic_paysOnePercentYearly(int days, double expected) {
        assertThat(new BasicInterestPolicy().monthlyInterest(deposit("basic", 12000, days)))
            .isCloseTo(expected, within(1e-9));
    }

    @ParameterizedTest(name = "student, {0} days -> {1}")
    @CsvSource({"31, 30.0", "365, 30.0", "366, 0.0", "1000, 0.0"})
    void student_paysThreePercentYearlyUntilOneYear(int days, double expected) {
        assertThat(new StudentInterestPolicy().monthlyInterest(deposit("student", 12000, days)))
            .isCloseTo(expected, within(1e-9));
    }

    @ParameterizedTest(name = "premium, {0} days -> {1}")
    @CsvSource({"31, 0.0", "45, 0.0", "46, 50.0", "1000, 50.0"})
    void premium_paysFivePercentYearlyAfterDay45(int days, double expected) {
        assertThat(new PremiumInterestPolicy().monthlyInterest(deposit("premium", 12000, days)))
            .isCloseTo(expected, within(1e-9));
    }

    @Test
    void registry_returnsPolicyByPlanType() {
        InterestPolicyRegistry registry = InterestPolicyRegistry.defaultRegistry();

        assertThat(registry.policyFor(deposit("basic", 1, 1))).isInstanceOf(BasicInterestPolicy.class);
        assertThat(registry.policyFor(deposit("student", 1, 1))).isInstanceOf(StudentInterestPolicy.class);
        assertThat(registry.policyFor(deposit("premium", 1, 1))).isInstanceOf(PremiumInterestPolicy.class);
    }

    @Test
    void registry_unknownPlanEarnsNothing() {
        TimeDeposit gold = deposit("gold", 12000, 100);

        assertThat(InterestPolicyRegistry.defaultRegistry().policyFor(gold).monthlyInterest(gold)).isZero();
    }

    @Test
    void newPlanCanBeAddedWithoutChangingExistingCode() {
        InterestPolicyRegistry registry = new InterestPolicyRegistry(Map.of("flat", d -> 5.0));
        TimeDeposit flat = deposit("flat", 100, 31);

        new TimeDepositCalculator(registry).updateBalance(List.of(flat));

        assertThat(flat.getBalance()).isEqualTo(105.0);
    }
}
