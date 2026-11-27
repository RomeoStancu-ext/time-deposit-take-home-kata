package org.ikigaidigital.application;

import org.ikigaidigital.application.port.TimeDepositRepository;

import java.util.List;

public class GetAllTimeDeposits {

    private final TimeDepositRepository repository;

    public GetAllTimeDeposits(TimeDepositRepository repository) {
        this.repository = repository;
    }

    public List<TimeDepositDetails> execute() {
        return repository.findAll();
    }
}
