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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * A tiny HTTP/1.1 server for the iPhone remote. One request per connection, small bodies only.
 * Pure Java (java.net) so the same class runs on the head unit and in the Mac tests.
 */
public final class HttpServer {
    private static final int MAX_LINE = 8192;
    private static final int MAX_BODY = 65536;

    private final int port;
    private final Router.Actions actions;
    private final String html;
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private volatile ServerSocket socket;
    private volatile boolean running;

    public HttpServer(int port, Router.Actions actions, String html) {
        this.port = port;
        this.actions = actions;
        this.html = html;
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
        try {
            client.setSoTimeout(5000);
            InputStream in = new BufferedInputStream(client.getInputStream());
            OutputStream out = new BufferedOutputStream(client.getOutputStream());
            String requestLine = readLine(in);
            if (requestLine == null) {
                return;
            }
            int contentLength = 0;
            String line;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                int c = line.indexOf(':');
                if (c > 0 && line.substring(0, c).trim().equalsIgnoreCase("Content-Length")) {
                    try {
                        contentLength = Integer.parseInt(line.substring(c + 1).trim());
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            skip(in, Math.min(Math.max(contentLength, 0), MAX_BODY));

            String[] parts = requestLine.split(" ");
            Router.Response r;
            boolean withBody = true;
            if (parts.length < 3 || !parts[2].startsWith("HTTP/") || !parts[1].startsWith("/")) {
                r = Router.badRequest();
            } else {
                withBody = !"HEAD".equals(parts[0]);
                r = Router.handle(parts[0], parts[1], actions, html);
            }
            write(out, r, withBody);
        } catch (IOException ignored) {
            // Client went away or sent something unreadable; nothing to do.
        } finally {
            closeQuietly(client);
        }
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

    private static void skip(InputStream in, int n) throws IOException {
        while (n > 0) {
            int b = in.read();
            if (b == -1) {
                return;
            }
            n--;
        }
    }

    private static void write(OutputStream out, Router.Response r, boolean withBody) throws IOException {
        String head = "HTTP/1.1 " + r.code + " " + reason(r.code) + "\r\n"
                + "Content-Type: " + r.type + "\r\n"
                + "Content-Length: " + r.body.length + "\r\n"
                + "Cache-Control: no-store\r\n"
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
            case 404: return "Not Found";
            case 405: return "Method Not Allowed";
            default: return "Error";
        }
    }

    private static void closeQuietly(Socket s) {
        try {
            s.close();
        } catch (IOException ignored) {
        }
    }
}
