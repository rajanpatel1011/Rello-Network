package com.alumni.governance;

/**
 * Compatibility mapping from legacy columns to the canonical model. The member
 * rules must stay in step with {@code database/migrations/004-account-governance.sql}.
 */
public final class LegacyAccountMapping {

    private LegacyAccountMapping() {
    }

    /** Status of an existing {@code members} row, from {@code acc_type}. */
    public static AccountStatus memberStatus(Integer accType) {
        return accType == null || accType == 0 || accType == 1
                ? AccountStatus.ACTIVE
                : AccountStatus.INACTIVE;
    }

    /** Whether an existing {@code members} row holds the moderator role. */
    public static boolean isModerator(Integer accType) {
        return accType != null && accType == 1;
    }

    /** Status of a pending {@code tempuserdata} row, from {@code email_verify}. */
    public static AccountStatus applicantStatus(int emailVerify) {
        return switch (emailVerify) {
            case 0 -> AccountStatus.PENDING_EMAIL;
            case 1 -> AccountStatus.PENDING_MODERATOR_REVIEW;
            default -> throw new IllegalArgumentException("Unknown email_verify value: " + emailVerify);
        };
    }
}
