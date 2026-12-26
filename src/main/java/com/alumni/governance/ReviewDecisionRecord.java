package com.alumni.governance;

import java.sql.Timestamp;

/** Immutable decision row from {@code member_review_decisions}. */
public record ReviewDecisionRecord(
        long id,
        int applicationId,
        String actorType,
        long actorId,
        ReviewDecision decision,
        String reason,
        Timestamp createdAt
) {
}
