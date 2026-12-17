package org.dustyroom.be.utils;

/** The database outcome is independent of the connection's ability to handle another operation. */
public enum TransactionOutcome {
    COMMITTED,
    ROLLED_BACK,
    UNKNOWN;

    /** ReaderStore retains the original SQL error as the cause of its localized failure. */
    public boolean matches(Throwable error) {
        return error.getCause() instanceof TransactionFailure failure && failure.getOutcome() == this;
    }
}
