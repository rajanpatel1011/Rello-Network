package com.alumni.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LegacyAccountMappingTests {

    @Test
    void accountsThatCanLogInTodayStayActive() {
        assertEquals(AccountStatus.ACTIVE, LegacyAccountMapping.memberStatus(null));
        assertEquals(AccountStatus.ACTIVE, LegacyAccountMapping.memberStatus(0));
        assertEquals(AccountStatus.ACTIVE, LegacyAccountMapping.memberStatus(1));
    }

    @Test
    void unknownAccountTypesStayLockedOutWithoutModeratorRole() {
        assertEquals(AccountStatus.INACTIVE, LegacyAccountMapping.memberStatus(2));
        assertEquals(AccountStatus.INACTIVE, LegacyAccountMapping.memberStatus(-1));
        assertFalse(LegacyAccountMapping.isModerator(2));
    }

    @Test
    void onlyAccountTypeOneIsModerator() {
        assertTrue(LegacyAccountMapping.isModerator(1));
        assertFalse(LegacyAccountMapping.isModerator(0));
        assertFalse(LegacyAccountMapping.isModerator(null));
    }

    @Test
    void applicantsArePendingByEmailVerification() {
        assertEquals(AccountStatus.PENDING_EMAIL, LegacyAccountMapping.applicantStatus(0));
        assertEquals(AccountStatus.PENDING_MODERATOR_REVIEW, LegacyAccountMapping.applicantStatus(1));
        assertThrows(IllegalArgumentException.class, () -> LegacyAccountMapping.applicantStatus(2));
    }
}
