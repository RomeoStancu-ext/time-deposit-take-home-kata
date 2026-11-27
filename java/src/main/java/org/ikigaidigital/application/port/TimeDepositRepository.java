package org.ikigaidigital.application.port;

import org.ikigaidigital.TimeDeposit;
import org.ikigaidigital.application.TimeDepositDetails;
import org.ikigaidigital.application.UpdateAlreadyInProgressException;

import java.util.List;
import java.util.function.Consumer;

public interface TimeDepositRepository {

    /** All deposits ordered by id, each with its withdrawals ordered by date then id. */
    List<TimeDepositDetails> findAll();

    /**
     * Hands every deposit to {@code balanceUpdater} in batches and persists the changed balances.
     * Batching keeps memory bounded as the table grows; implementations must make each batch atomic.
     *
     * @throws UpdateAlreadyInProgressException if another update is already running. Concurrent
     *         updates are rejected rather than queued, so interest is never applied twice by overlapping calls.
     */
    void updateAllBalances(Consumer<List<TimeDeposit>> balanceUpdater);
}
