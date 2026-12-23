package com.limelight.nvstream.http;

import com.limelight.LimeLog;
import com.limelight.utils.LaunchTimer;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Sends one request over whichever of two connections is ready first.
 *
 * When Wi-Fi loses the first packet of a connection, Android waits a full second before sending it
 * again. So if the connection isn't up quickly, a second one is opened beside it. The request
 * itself is only ever sent on one of them, so the PC never starts two sessions.
 */
final class QuickestConnection {
    /** Longer than connecting normally takes at home. Further away a second connection is harmless. */
    static final int PATIENCE_MS = 70;

    private QuickestConnection() {}

    static Response execute(OkHttpClient client, Request request) throws IOException {
        return execute(client, request, null);
    }

    /** @param go when to send the request, once the connection is up. Null for at once */
    static Response execute(OkHttpClient client, Request request, GoAhead go) throws IOException {
        AtomicReference<Call> sender = new AtomicReference<>();
        // Runs once the connection is up and secure, just before the request goes out
        OkHttpClient racing = client.newBuilder().addNetworkInterceptor(chain -> {
            if (!sender.compareAndSet(null, chain.call()) && sender.get() != chain.call()) {
                throw new IOException("The other connection was quicker");
            }
            LaunchTimer.mark("connected to the PC");
            if (go != null) {
                go.await();
            }
            Response response = chain.proceed(chain.request());
            LaunchTimer.mark("reply began");
            return response;
        }).build();

        BlockingQueue<Result> results = new LinkedBlockingQueue<>();
        Call first = racing.newCall(request);
        Call second = racing.newCall(request);
        try {
            first.enqueue(new Result.Into(results));
            Result result = results.poll(PATIENCE_MS, TimeUnit.MILLISECONDS);
            int running = 1;
            if (result == null && sender.get() == null) {
                LaunchTimer.mark("second connection opened");
                second.enqueue(new Result.Into(results));
                running = 2;
            }
            while (true) {
                if (result == null) {
                    result = results.take();
                }
                running--;
                if (result.response != null) {
                    if (result.call == second) {
                        LimeLog.info("The second connection was quicker");
                    }
                    return result.response;
                }
                if (running == 0 || result.call == sender.get()) {
                    throw result.failure;
                }
                result = null;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            first.cancel();
            second.cancel();
            throw new InterruptedIOException("Interrupted while connecting");
        } finally {
            // The one that sent the request is still being read by the caller
            if (first != sender.get()) {
                first.cancel();
            }
            if (second != sender.get()) {
                second.cancel();
            }
        }
    }

    private static final class Result {
        final Call call;
        final Response response;
        final IOException failure;

        private Result(Call call, Response response, IOException failure) {
            this.call = call;
            this.response = response;
            this.failure = failure;
        }

        private static final class Into implements Callback {
            private final BlockingQueue<Result> results;

            Into(BlockingQueue<Result> results) {
                this.results = results;
            }

            @Override
            public void onResponse(Call call, Response response) {
                results.add(new Result(call, response, null));
            }

            @Override
            public void onFailure(Call call, IOException e) {
                results.add(new Result(call, null, e));
            }
        }
    }
}
