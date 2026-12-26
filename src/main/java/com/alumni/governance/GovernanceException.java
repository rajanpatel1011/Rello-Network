package com.alumni.governance;

/** Domain exception for governance rule denials and invalid transitions. */
public class GovernanceException extends RuntimeException {
    public enum Kind {
        BAD_REQUEST,
        FORBIDDEN,
        NOT_FOUND,
        CONFLICT
    }

    private final Kind kind;

    public GovernanceException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public GovernanceException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
