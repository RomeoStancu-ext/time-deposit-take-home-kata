package org.ikigaidigital.adapter.in.web;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.application.GetAllTimeDeposits;
import org.ikigaidigital.application.TimeDepositDetails;
import org.ikigaidigital.application.UpdateAllBalances;
import org.ikigaidigital.application.UpdateAlreadyInProgressException;
import org.ikigaidigital.application.Withdrawal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** Implements the two endpoints defined in static/openapi.yaml. */
@RestController
public class TimeDepositController {

    private final GetAllTimeDeposits getAllTimeDeposits;
    private final UpdateAllBalances updateAllBalances;

    public TimeDepositController(GetAllTimeDeposits getAllTimeDeposits, UpdateAllBalances updateAllBalances) {
        this.getAllTimeDeposits = getAllTimeDeposits;
        this.updateAllBalances = updateAllBalances;
    }

    @GetMapping("/time-deposits")
    public List<TimeDepositResponse> getAll() {
        return getAllTimeDeposits.execute().stream().map(TimeDepositController::toResponse).toList();
    }

    @PostMapping("/time-deposits/update-balances")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateBalances() {
        updateAllBalances.execute();
    }

    // Only one update may run at a time (see JdbcTimeDepositRepository#updateAllBalances).
    @ExceptionHandler(UpdateAlreadyInProgressException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public void updateAlreadyInProgress() {
    }

    // Explicit mapping: domain classes are never serialized directly.
    private static TimeDepositResponse toResponse(TimeDepositDetails details) {
        TimeDeposit deposit = details.deposit();
        return new TimeDepositResponse(
            deposit.getId(),
            deposit.getPlanType(),
            deposit.getBalance(),
            deposit.getDays(),
            details.withdrawals().stream().map(TimeDepositController::toResponse).toList());
    }

    private static WithdrawalResponse toResponse(Withdrawal withdrawal) {
        return new WithdrawalResponse(withdrawal.id(), withdrawal.amount().doubleValue(), withdrawal.date());
    }

    record TimeDepositResponse(int id, String planType, double balance, int days, List<WithdrawalResponse> withdrawals) {
    }

    record WithdrawalResponse(int id, double amount, LocalDate date) {
    }
}
