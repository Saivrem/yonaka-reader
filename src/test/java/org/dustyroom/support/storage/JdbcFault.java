package org.dustyroom.support.storage;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.dustyroom.be.utils.TransactionOutcome;

@Getter
@RequiredArgsConstructor
public enum JdbcFault {
    BEGIN(TransactionOutcome.ROLLED_BACK),
    AFTER_ROLLBACK(TransactionOutcome.UNKNOWN),
    AFTER_COMMIT(TransactionOutcome.UNKNOWN),
    CLEANUP(TransactionOutcome.COMMITTED),
    CLOSE(TransactionOutcome.COMMITTED);

    private final TransactionOutcome expected;
}
