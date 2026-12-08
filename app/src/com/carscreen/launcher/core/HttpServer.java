package com.carscreen.launcher.core;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/**
 * A tiny HTTP/1.1 server for the phone remote. One request per connection, small bodies only.
 * Pure Java (java.net) so the same class runs on the head unit and in the Mac tests.
 *
 * <p>Normal requests run on a pool of 4 threads with a 5 s read timeout. An event stream (a response
 * with {@link Router.Response#events}) is handed to its own thread so a phone listening for changes
 * never ties up the request pool; {@link EventHub#MAX_STREAMS} caps how many there are.
 */
public final class HttpServer {
    private static final int MAX_LINE = 8192;
    private static final int MAX_BODY = 65536;
    private static final int MAX_HEADERS = 64;
    /** Keep-alive comment interval on idle streams; also how fast a vanished phone is noticed. */
    static final long HEARTBEAT_MS = 15000;

    private final int port;
    private final Http.Handler handler;
    private final ExecutorService pool = Executors.newFixedThreadPool(4, daemon("car-remote-req"));
    private final ExecutorService streams = Executors.newCachedThreadPool(daemon("car-remote-stream"));
    private final Set<StreamSink> open = new HashSet<>();
    private volatile ServerSocket socket;
    private volatile boolean running;

    /** Serves {@code handler} on {@code port} (0 = any free port, for tests). */
    public HttpServer(int port, Http.Handler handler) {
        this.port = port;
        this.handler = handler;
    }

    public synchronized void start() throws IOException {
        if (running) {
            return;
        }
        ServerSocket ss = new ServerSocket();
        ss.setReuseAddress(true);
        ss.bind(new InetSocketAddress(port));
        socket = ss;
        running = true;
        Thread t = new Thread(new Runnable() {
            public void run() {
                acceptLoop();
            }
        }, "car-remote-http");
        t.setDaemon(true);
        t.start();
    }

    /** The bound port (useful when started on port 0 in tests). */
    public int port() {
        ServerSocket s = socket;
        return s == null ? -1 : s.getLocalPort();
    }

    public synchronized void stop() {
        running = false;
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
        pool.shutdownNow();
        synchronized (open) {
            for (StreamSink s : open.toArray(new StreamSink[0])) {
                s.close();
            }
        }
        streams.shutdownNow();
    }

    private void acceptLoop() {
        while (running) {
            final Socket client;
            try {
                client = socket.accept();
            } catch (IOException e) {
                if (!running) {
                    return;
                }
                continue;
            }
            try {
                pool.execute(new Runnable() {
                    public void run() {
                        serve(client);
                    }
                });
            } catch (RejectedExecutionException e) {
                closeQuietly(client);
            }
        }
    }

    private void serve(Socket client) {
        boolean handedOff = false;
        try {
            client.setSoTimeout(5000);
            InputStream in = new BufferedInputStream(client.getInputStream());
            OutputStream out = new BufferedOutputStream(client.getOutputStream());
            String requestLine = readLine(in);
            if (requestLine == null) {
                return;
            }
            int contentLength = 0;
            Map<String, String> headers = new HashMap<>();
            String line;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                int c = line.indexOf(':');
                if (c <= 0 || headers.size() >= MAX_HEADERS) {
                    continue;
                }
                String name = line.substring(0, c).trim().toLowerCase(Locale.ROOT);
                String value = line.substring(c + 1).trim();
                headers.put(name, value);
                if (name.equals("content-length")) {
                    try {
                        contentLength = Integer.parseInt(value);
                    } catch (NumberFormatException ignored) {
                    }
                }
            }

            String[] parts = requestLine.split(" ");
            Router.Response r;
            boolean withBody = true;
            if (parts.length < 3 || !parts[2].startsWith("HTTP/") || !parts[1].startsWith("/")) {
                r = Router.badRequest();
            } else if (contentLength > MAX_BODY || contentLength < 0) {
                r = Router.json(413, "{\"ok\":false,\"error\":\"too_large\"}");
            } else {
                String body = new String(readBody(in, contentLength), StandardCharsets.UTF_8);
                withBody = !"HEAD".equals(parts[0]);
                try {
                    r = handler.handle(new Http.Request(parts[0], parts[1], headers, body));
                } catch (RuntimeException e) {
                    r = Router.json(500, "{\"ok\":false,\"error\":\"internal\"}");
                }
            }
            if (r.events != null && r.code == 200 && withBody) { // HEAD only gets the headers
                handedOff = startStream(client, out, r.events, r.streamKey);
                if (!handedOff) {
                    write(out, Router.json(503, "{\"ok\":false,\"error\":\"busy\"}"), true);
                }
                return;
            }
            write(out, r, withBody);
        } catch (IOException ignored) {
            // Client went away or sent something unreadable; nothing to do.
        } finally {
            if (!handedOff) {
                closeQuietly(client);
            }
        }
    }

    /** Subscribes a new stream and moves it to a stream thread. False when the hub is full. */
    private boolean startStream(Socket client, OutputStream out, final EventHub hub, String key) {
        final StreamSink sink = new StreamSink(client, out);
        if (!hub.subscribe(sink, key)) {
            return false;
        }
        synchronized (open) {
            open.add(sink);
        }
        try {
            streams.execute(new Runnable() {
                public void run() {
                    try {
                        sink.run();
                    } finally {
                        hub.unsubscribe(sink);
                        synchronized (open) {
                            open.remove(sink);
                        }
                        sink.close();
                    }
                }
            });
        } catch (RejectedExecutionException e) {
            hub.unsubscribe(sink);
            synchronized (open) {
                open.remove(sink);
            }
            sink.close();
        }
        return true;
    }

    /**
     * One Server-Sent Events connection. The hub only queues messages here ({@link #offer} never
     * blocks); this sink's own thread writes them, plus a keep-alive every {@link #HEARTBEAT_MS}.
     */
    static final class StreamSink implements EventHub.Sink {
        private static final int QUEUE = 64;
        private static final String CLOSE = "\u0000close";
        private final Socket client;
        private final OutputStream out;
        private final LinkedBlockingQueue<String> queue = new LinkedBlockingQueue<>(QUEUE);
        private volatile boolean closed;

        StreamSink(Socket client, OutputStream out) {
            this.client = client;
            this.out = out;
        }

        public boolean offer(String event, String data) {
            if (closed) {
                return false;
            }
            String msg = event == null ? ": ping\n\n" : "event: " + event + "\ndata: " + data + "\n\n";
            return queue.offer(msg); // full = the phone isn't reading; the hub drops it
        }

        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            queue.offer(CLOSE);
            closeQuietly(client); // unblocks a write stuck on a vanished phone
        }

        void run() {
            try {
                String head = "HTTP/1.1 200 OK\r\n"
                        + "Content-Type: text/event-stream; charset=utf-8\r\n"
                        + "Cache-Control: no-store\r\n"
                        + "Connection: close\r\n\r\n"
                        + "retry: 3000\n\n";
                out.write(head.getBytes(StandardCharsets.UTF_8));
                out.flush();
                while (!closed) {
                    String msg = queue.poll(HEARTBEAT_MS, TimeUnit.MILLISECONDS);
                    if (msg == CLOSE) {
                        return;
                    }
                    out.write((msg == null ? ": ping\n\n" : msg).getBytes(StandardCharsets.UTF_8));
                    out.flush();
                }
            } catch (IOException | InterruptedException ignored) {
                // Phone gone or server stopping.
            }
        }
    }

    private static byte[] readBody(InputStream in, int n) throws IOException {
        byte[] buf = new byte[n];
        int off = 0;
        while (off < n) {
            int r = in.read(buf, off, n - off);
            if (r == -1) {
                break;
            }
            off += r;
        }
        if (off == n) {
            return buf;
        }
        byte[] part = new byte[off];
        System.arraycopy(buf, 0, part, 0, off);
        return part;
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int b;
        boolean any = false;
        while ((b = in.read()) != -1) {
            any = true;
            if (b == '\n') {
                break;
            }
            if (buf.size() >= MAX_LINE) {
                throw new IOException("line too long");
            }
            buf.write(b);
        }
        if (!any) {
            return null;
        }
        String s = new String(buf.toByteArray(), StandardCharsets.ISO_8859_1);
        return s.endsWith("\r") ? s.substring(0, s.length() - 1) : s;
    }

    private static void write(OutputStream out, Router.Response r, boolean withBody) throws IOException {
        String head = "HTTP/1.1 " + r.code + " " + reason(r.code) + "\r\n"
                + "Content-Type: " + r.type + "\r\n"
                + "Content-Length: " + r.body.length + "\r\n"
                + "Cache-Control: " + (r.maxAge > 0 ? "max-age=" + r.maxAge : "no-store") + "\r\n"
                + "Connection: close\r\n\r\n";
        out.write(head.getBytes(StandardCharsets.ISO_8859_1));
        if (withBody) {
            out.write(r.body);
        }
        out.flush();
    }

    private static String reason(int code) {
        switch (code) {
            case 200: return "OK";
            case 400: return "Bad Request";
            case 401: return "Unauthorized";
            case 404: return "Not Found";
            case 405: return "Method Not Allowed";
            case 409: return "Conflict";
            case 410: return "Gone";
            case 429: return "Too Many Requests";
            case 500: return "Internal Server Error";
            case 413: return "Payload Too Large";
            case 503: return "Service Unavailable";
            default: return "Error";
        }
    }

    private static void closeQuietly(Socket s) {
        try {
            s.close();
        } catch (IOException ignored) {
        }
    }

    private static ThreadFactory daemon(final String name) {
        return new ThreadFactory() {
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, name);
                t.setDaemon(true);
                return t;
            }
        };
    }
}
