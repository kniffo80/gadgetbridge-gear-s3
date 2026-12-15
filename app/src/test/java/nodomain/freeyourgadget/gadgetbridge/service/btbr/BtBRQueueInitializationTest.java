package nodomain.freeyourgadget.gadgetbridge.service.btbr;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.Test;

public class BtBRQueueInitializationTest {
    @Test
    public void protocolStateExistsBeforeTheReadThreadCanRun() {
        final AtomicBoolean initialized = new AtomicBoolean();
        final List<String> order = new ArrayList<>();
        BtBRQueue.initializeBeforeRead(() -> {
            order.add("initialize");
            initialized.set(true);
        }, () -> {
            assertTrue(initialized.get());
            order.add("read");
        });
        assertEquals(Arrays.asList("initialize", "read"), order);
    }

    @Test
    public void finalStateRunsAfterTransactionsAlreadyQueued() {
        // The remote closed the socket while initializeDevice() still had "set INITIALIZING"
        // queued; the read thread's final state must come after it.
        final List<Runnable> writeThread = new ArrayList<>();
        final List<String> states = new ArrayList<>();
        writeThread.add(() -> states.add("INITIALIZING"));

        BtBRQueue.runAfterQueuedTransactions(writeThread::add, () -> states.add("WAITING_FOR_RECONNECT"));
        for (final Runnable task : writeThread) task.run();

        assertEquals(Arrays.asList("INITIALIZING", "WAITING_FOR_RECONNECT"), states);
    }

    @Test
    public void finalStateRunsDirectlyWhenTheWriteThreadHasStopped() {
        final List<String> states = new ArrayList<>();

        BtBRQueue.runAfterQueuedTransactions(task -> false, () -> states.add("NOT_CONNECTED"));

        assertEquals(Arrays.asList("NOT_CONNECTED"), states);
    }
}
