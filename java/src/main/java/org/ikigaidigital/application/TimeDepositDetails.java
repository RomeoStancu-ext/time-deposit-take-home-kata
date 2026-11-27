package org.ikigaidigital.application;

import org.ikigaidigital.TimeDeposit;

import java.util.List;

/**
 * A time deposit together with its withdrawals. The shared {@link TimeDeposit} class
 * must not change, so withdrawals are attached by composition instead.
 */
public record TimeDepositDetails(TimeDeposit deposit, List<Withdrawal> withdrawals) {
}
