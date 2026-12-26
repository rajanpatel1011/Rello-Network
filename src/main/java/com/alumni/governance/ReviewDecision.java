package com.alumni.governance;

/** Decision recorded on a pending member application. */
public enum ReviewDecision {
    APPROVE,
    REJECT;

    public static ReviewDecision parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Review decision is required.");
        }
        return switch (raw.trim().toLowerCase()) {
            case "approve", "accept" -> APPROVE;
            case "reject" -> REJECT;
            default -> throw new IllegalArgumentException("Unknown review decision: " + raw);
        };
    }
}
