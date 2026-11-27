package org.ikigaidigital.application;

import org.ikigaidigital.TimeDepositCalculator;
import org.ikigaidigital.application.port.TimeDepositRepository;

/**
 * Applies one month of interest to every time deposit.
 * Assumption: not idempotent; calling it twice applies the interest twice.
 */
public class UpdateAllBalances {

    private final TimeDepositRepository repository;
    private final TimeDepositCalculator calculator;

    public UpdateAllBalances(TimeDepositRepository repository, TimeDepositCalculator calculator) {
        this.repository = repository;
        this.calculator = calculator;
    }

    public void execute() {
        repository.updateAllBalances(calculator::updateBalance);
    }
}
