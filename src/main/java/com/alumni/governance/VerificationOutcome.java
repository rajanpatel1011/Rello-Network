package com.alumni.governance;

/** Result returned after a moderator vote or administrator override completes. */
public record VerificationOutcome(
        int applicationId,
        AccountStatus resultingStatus,
        int approvals,
        int rejections,
        Integer memberId,
        String emailId,
        String generatedPassword
) {
    public boolean activated() {
        return resultingStatus == AccountStatus.ACTIVE && memberId != null;
    }
}
