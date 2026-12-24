package com.limelight.nvstream.http;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Lets a request get everything ready and then wait to be sent, or not be sent at all. */
public final class GoAhead {
    /** Nobody keeps a finger on a tile this long and still means a tap. */
    private static final int LONGEST_WAIT_MS = 2000;

    private final CountDownLatch decided = new CountDownLatch(1);
    private volatile boolean calledOff;
    private final Future<Boolean> check;

    /** @param check worked out while connecting: whether the request is still the right one */
    public GoAhead(Future<Boolean> check) {
        this.check = check;
    }

    public void send() {
        decided.countDown();
    }

    /** Does nothing after send(). */
    public void callOff() {
        if (decided.getCount() > 0) {
            calledOff = true;
            decided.countDown();
        }
    }

    public boolean isDecided() {
        return decided.getCount() == 0;
    }

    void await() throws IOException {
        try {
            if (!decided.await(LONGEST_WAIT_MS, TimeUnit.MILLISECONDS) || calledOff) {
                throw new IOException("Called off");
            }
            if (!check.get()) {
                throw new IOException("Something changed since last time");
            }
        } catch (ExecutionException e) {
            throw new IOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Interrupted while waiting to send");
        }
    }
}
