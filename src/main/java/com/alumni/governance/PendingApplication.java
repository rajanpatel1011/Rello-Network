package com.alumni.governance;

import java.sql.Timestamp;
import java.util.List;

/** View model for a member registration application in moderator and admin queues. */
public record PendingApplication(
        int applicationId,
        String enrollmentNo,
        String firstName,
        String lastName,
        String gender,
        Timestamp dob,
        String emailId,
        int branchId,
        String branchName,
        int passoutYearId,
        String passoutYear,
        AccountStatus status,
        int approvals,
        int rejections,
        List<ReviewDecisionRecord> decisions
) {
}
