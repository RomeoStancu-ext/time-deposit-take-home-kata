package org.ikigaidigital.interest;

import org.ikigaidigital.TimeDeposit;

/** 5% yearly interest, paid monthly, starting after day 45. */
public class PremiumInterestPolicy implements InterestPolicy {

    @Override
    public double monthlyInterest(TimeDeposit deposit) {
        if (deposit.getDays() <= 45) {
            return 0;
        }
        return deposit.getBalance() * 0.05 / 12;
    }
}
