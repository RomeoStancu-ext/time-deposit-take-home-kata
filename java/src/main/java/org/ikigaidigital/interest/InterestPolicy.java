package org.ikigaidigital.interest;

import org.ikigaidigital.TimeDeposit;

/**
 * Monthly interest rule of one plan type. To support a new plan, add an implementation
 * and register it in {@link InterestPolicyRegistry#defaultRegistry()}; nothing else changes.
 */
public interface InterestPolicy {

    /** Unrounded interest earned in one month. Rounding is the calculator's responsibility. */
    double monthlyInterest(TimeDeposit deposit);
}
