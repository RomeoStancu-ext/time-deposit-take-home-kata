package org.ikigaidigital.application;

import org.ikigaidigital.TimeDepositCalculator;
import org.ikigaidigital.application.port.TimeDepositRepository;

/**
 * Applies one month of interest to every time deposit.
 * Assumptions: not idempotent (calling it twice applies the interest twice), and not atomic across
 * the whole run: the repository commits batch by batch, so a mid-run failure leaves earlier batches updated.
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
