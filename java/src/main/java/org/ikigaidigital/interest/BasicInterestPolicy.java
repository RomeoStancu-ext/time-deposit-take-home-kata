package org.ikigaidigital.interest;

import org.ikigaidigital.TimeDeposit;

/** 1% yearly interest, paid monthly. */
public class BasicInterestPolicy implements InterestPolicy {

    @Override
    public double monthlyInterest(TimeDeposit deposit) {
        return deposit.getBalance() * 0.01 / 12;
    }
}
