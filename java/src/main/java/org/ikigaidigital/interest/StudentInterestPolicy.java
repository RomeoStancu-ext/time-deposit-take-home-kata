package org.ikigaidigital.interest;

import org.ikigaidigital.TimeDeposit;

/** 3% yearly interest, paid monthly, but none once the deposit is a year old (366 days or more). */
public class StudentInterestPolicy implements InterestPolicy {

    @Override
    public double monthlyInterest(TimeDeposit deposit) {
        if (deposit.getDays() >= 366) {
            return 0;
        }
        return deposit.getBalance() * 0.03 / 12;
    }
}
