package org.dustyroom.be.utils;

import lombok.Getter;

import java.sql.SQLException;

/** Carries the SQLite result across the store boundary without losing the driver's error code. */
@Getter
public final class TransactionFailure extends SQLException {
    private final TransactionOutcome outcome;

    TransactionFailure(TransactionOutcome outcome, Exception cause) {
        super(cause.getMessage(), cause instanceof SQLException sql ? sql.getSQLState() : null,
                cause instanceof SQLException sql ? sql.getErrorCode() : 0, cause);
        this.outcome = outcome;
    }
}
