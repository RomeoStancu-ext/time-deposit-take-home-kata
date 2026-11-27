package org.ikigaidigital.interest;

import org.ikigaidigital.TimeDeposit;

import java.util.Map;

/** Looks up the {@link InterestPolicy} for a plan type. */
public class InterestPolicyRegistry {

    // Assumption: an unknown plan type earns no interest (matches the original behaviour).
    private static final InterestPolicy NO_INTEREST = deposit -> 0;

    private final Map<String, InterestPolicy> policiesByPlanType;

    public InterestPolicyRegistry(Map<String, InterestPolicy> policiesByPlanType) {
        this.policiesByPlanType = Map.copyOf(policiesByPlanType);
    }

    public static InterestPolicyRegistry defaultRegistry() {
        return new InterestPolicyRegistry(Map.of(
            "basic", new BasicInterestPolicy(),
            "student", new StudentInterestPolicy(),
            "premium", new PremiumInterestPolicy()
        ));
    }

    public InterestPolicy policyFor(TimeDeposit deposit) {
        return policiesByPlanType.getOrDefault(deposit.getPlanType(), NO_INTEREST);
    }
}
