package org.ikigaidigital;

import org.ikigaidigital.interest.InterestPolicyRegistry;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

public class TimeDepositCalculator {

    // Rule shared by every plan: no interest during the first 30 days.
    private static final int INTEREST_FREE_DAYS = 30;

    private final InterestPolicyRegistry policies;

    public TimeDepositCalculator() {
        this(InterestPolicyRegistry.defaultRegistry());
    }

    public TimeDepositCalculator(InterestPolicyRegistry policies) {
        this.policies = policies;
    }

    public void updateBalance(List<TimeDeposit> xs) {
        for (TimeDeposit deposit : xs) {
            double interest = 0;
            if (deposit.getDays() > INTEREST_FREE_DAYS) {
                interest = policies.policyFor(deposit).monthlyInterest(deposit);
            }

            double roundedInterest = new BigDecimal(interest).setScale(2, RoundingMode.HALF_UP).doubleValue();
            deposit.setBalance(deposit.getBalance() + roundedInterest);
        }
    }
}
