package com.limelight.nvstream.http;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import javax.net.SocketFactory;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class)
public class QuickestConnectionTest {
    private final AtomicInteger requests = new AtomicInteger();
    private final AtomicInteger opened = new AtomicInteger();
    private ServerSocket pc;
    private volatile int answerAfterMs;

    @Before
    public void startPc() throws IOException {
        pc = new ServerSocket(0, 10, InetAddress.getLoopbackAddress());
        new Thread(() -> {
            while (true) {
                try {
                    Socket s = pc.accept();
                    new Thread(() -> answer(s)).start();
                } catch (IOException closed) {
                    return;
                }
            }
        }).start();
    }

    @After
    public void stopPc() throws IOException {
        pc.close();
    }

    private void answer(Socket s) {
        try (s) {
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII));
            String line = in.readLine();
            if (line == null) {
                return; // connected, but nothing was asked
            }
            requests.incrementAndGet();
            while (!in.readLine().isEmpty()) { }
            Thread.sleep(answerAfterMs);
            s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nhi".getBytes(StandardCharsets.US_ASCII));
        } catch (IOException | InterruptedException | NullPointerException ignored) {
        }
    }

    /** Connections that take this long to come up, in the order they are opened */
    private OkHttpClient connectingAfter(int... delaysMs) {
        return new OkHttpClient.Builder().socketFactory(new SocketFactory() {
            @Override
            public Socket createSocket() {
                int delay = delaysMs[opened.getAndIncrement()];
                return new Socket() {
                    @Override
                    public void connect(SocketAddress address, int timeout) throws IOException {
                        try {
                            Thread.sleep(delay);
                        } catch (InterruptedException e) {
                            throw new IOException(e);
                        }
                        super.connect(address, timeout);
                    }
                };
            }

            @Override public Socket createSocket(String h, int p) { throw new UnsupportedOperationException(); }
            @Override public Socket createSocket(String h, int p, InetAddress l, int q) { throw new UnsupportedOperationException(); }
            @Override public Socket createSocket(InetAddress h, int p) { throw new UnsupportedOperationException(); }
            @Override public Socket createSocket(InetAddress h, int p, InetAddress l, int q) { throw new UnsupportedOperationException(); }
        }).build();
    }

    private String ask(OkHttpClient client) throws IOException {
        Request request = new Request.Builder().url("http://127.0.0.1:" + pc.getLocalPort() + "/launch").build();
        try (Response response = QuickestConnection.execute(client, request)) {
            return response.body().string();
        }
    }

    @Test
    public void quickConnectionIsTheOnlyOne() throws Exception {
        assertEquals("hi", ask(connectingAfter(0)));
        assertEquals(1, opened.get());
        assertEquals(1, requests.get());
    }

    @Test
    public void lostFirstPacketDoesNotCostASecond() throws Exception {
        long start = System.nanoTime();
        assertEquals("hi", ask(connectingAfter(1000, 0)));
        long ms = (System.nanoTime() - start) / 1_000_000;
        assertTrue("took " + ms + " ms", ms < 600);
        Thread.sleep(1200); // the slow one comes up now, and must not ask again
        assertEquals(1, requests.get());
    }

    @Test
    public void bothSlowStillAsksOnce() throws Exception {
        assertEquals("hi", ask(connectingAfter(300, 300)));
        Thread.sleep(500);
        assertEquals(1, requests.get());
    }

    @Test
    public void slowAnswerIsWaitedForNotAskedAgain() throws Exception {
        answerAfterMs = 500;
        assertEquals("hi", ask(connectingAfter(0)));
        assertEquals(1, opened.get());
        assertEquals(1, requests.get());
    }

    private String ask(OkHttpClient client, GoAhead go) throws IOException {
        Request request = new Request.Builder().url("http://127.0.0.1:" + pc.getLocalPort() + "/launch").build();
        try (Response response = QuickestConnection.execute(client, request, go)) {
            return response.body().string();
        }
    }

    @Test
    public void connectsButAsksOnlyWhenTold() throws Exception {
        GoAhead go = new GoAhead(java.util.concurrent.CompletableFuture.completedFuture(true));
        java.util.concurrent.FutureTask<String> answer = new java.util.concurrent.FutureTask<>(() -> ask(connectingAfter(0, 0), go));
        new Thread(answer).start();
        for (int i = 0; i < 100 && opened.get() == 0; i++) {
            Thread.sleep(50);
        }
        Thread.sleep(200);
        assertTrue("connected while the finger is down", opened.get() > 0); // a second one if this PC is busy
        assertEquals("but nothing asked yet", 0, requests.get());
        go.send();
        assertEquals("hi", answer.get());
        assertEquals(1, requests.get());
    }

    @Test
    public void calledOffNeverAsks() throws Exception {
        GoAhead go = new GoAhead(java.util.concurrent.CompletableFuture.completedFuture(true));
        java.util.concurrent.FutureTask<String> answer = new java.util.concurrent.FutureTask<>(() -> ask(connectingAfter(0), go));
        new Thread(answer).start();
        Thread.sleep(200);
        go.callOff();
        assertThrows(java.util.concurrent.ExecutionException.class, answer::get);
        go.send(); // too late to change its mind
        Thread.sleep(200);
        assertEquals(0, requests.get());
    }

    @Test
    public void asksOnlyWhenTheCheckAgrees() throws Exception {
        for (boolean agrees : new boolean[] {true, false}) {
            java.util.concurrent.FutureTask<Boolean> check = new java.util.concurrent.FutureTask<>(() -> agrees);
            GoAhead go = new GoAhead(check);
            go.send();
            java.util.concurrent.FutureTask<String> answer = new java.util.concurrent.FutureTask<>(() -> ask(connectingAfter(0, 0, 0, 0), go));
            new Thread(answer).start();
            Thread.sleep(200);
            assertEquals("nothing asked before the check is done", agrees ? 0 : 1, requests.get());
            check.run();
            if (agrees) {
                assertEquals("hi", answer.get());
            } else {
                assertThrows(java.util.concurrent.ExecutionException.class, answer::get);
            }
            assertEquals(1, requests.get());
        }
    }

    @Test
    public void pcAwayFailsLikeBefore() throws Exception {
        OkHttpClient client = connectingAfter(0, 0);
        pc.close();
        assertThrows(IOException.class, () -> ask(client));
    }
}
