package org.ikigaidigital.application;

import java.math.BigDecimal;
import java.time.LocalDate;

/** A withdrawal made from a time deposit. Informational only: it does not affect interest. */
public record Withdrawal(int id, BigDecimal amount, LocalDate date) {
}
