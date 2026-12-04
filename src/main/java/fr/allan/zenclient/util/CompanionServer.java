package fr.allan.zenclient.util;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.BindException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A tiny HTTP server on 127.0.0.1 for the companion window. Plain Java with no game classes, so it can be tested on its own.
 * Requests under /api/ need the session token in an X-Token header, and every request must name the loopback address in
 * its Host header (and Origin, when there is one), so web pages and other programs can't reach it.
 */
public final class CompanionServer implements Closeable {
    private static final int MAX_HEAD = 16_384;
    private static final int MAX_BODY = 1 << 20;
    private final ServerSocket socket;
    private final byte[] token;
    private final Handler handler;
    private final ExecutorService pool;
    private final String csp;
    private volatile boolean open = true;

    public record Request(String method, String path, Map<String, String> query, String body) {
    }

    public record Response(int status, String type, byte[] body) {
        public static Response json(String json) {
            return new Response(200, "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
        }

        public static Response html(byte[] page) {
            return new Response(200, "text/html; charset=utf-8", page);
        }

        public static Response error(int status, String message) {
            return new Response(status, "text/plain; charset=utf-8", message.getBytes(StandardCharsets.UTF_8));
        }
    }

    public interface Handler {
        Response handle(Request request) throws Exception;
    }

    private CompanionServer(ServerSocket socket, String token, Handler handler, String imageSources, boolean selfFrames) {
        this.socket = socket;
        this.token = token.getBytes(StandardCharsets.UTF_8);
        this.handler = handler;
        this.csp = "default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; img-src 'self' data:"
            + (imageSources.isEmpty() ? "" : " " + imageSources) + "; connect-src 'self'; frame-ancestors " + (selfFrames ? "'self'" : "'none'");
        this.pool = Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "ZenClient companion request");
            t.setDaemon(true);
            return t;
        });
        Thread accept = new Thread(this::acceptLoop, "ZenClient companion");
        accept.setDaemon(true);
        accept.start();
    }

    /** Starts on the first free port from {@code port} to {@code port + 9}. */
    public static CompanionServer start(int port, String token, Handler handler) throws IOException {
        return start(port, token, handler, "", false);
    }

    /**
     * Same, letting the pages show images from these extra sources (CSP syntax, like "https://cdn.example.com") and,
     * with {@code selfFrames}, be shown inside each other (the launcher's page holds the Companion page in a frame).
     */
    public static CompanionServer start(int port, String token, Handler handler, String imageSources, boolean selfFrames) throws IOException {
        IOException last = null;
        for (int p = port; p < port + 10; p++) {
            try {
                return new CompanionServer(new ServerSocket(p, 16, InetAddress.getLoopbackAddress()), token, handler, imageSources, selfFrames);
            } catch (BindException e) {
                last = e;
            }
        }
        throw last;
    }

    public int port() {
        return this.socket.getLocalPort();
    }

    @Override
    public void close() {
        this.open = false;
        try {
            this.socket.close();
        } catch (IOException ignored) {
        }
        this.pool.shutdownNow();
    }

    private void acceptLoop() {
        while (this.open) {
            try {
                Socket client = this.socket.accept();
                client.setSoTimeout(5000);
                this.pool.execute(() -> this.serve(client));
            } catch (IOException e) {
                if (!this.open) {
                    return;
                }
            }
        }
    }

    private void serve(Socket client) {
        try (client) {
            Response response;
            try {
                response = this.answer(new BufferedInputStream(client.getInputStream()));
            } catch (Exception e) {
                response = Response.error(500, String.valueOf(e.getMessage()));
            }
            write(client.getOutputStream(), response);
        } catch (IOException ignored) {
        }
    }

    Response answer(InputStream in) throws Exception {
        String head = readHead(in);
        if (head == null) {
            return Response.error(400, "bad request");
        }
        String[] lines = head.split("\r\n");
        String[] first = lines[0].split(" ");
        if (first.length != 3) {
            return Response.error(400, "bad request");
        }
        Map<String, String> headers = new HashMap<>();
        for (int i = 1; i < lines.length; i++) {
            int colon = lines[i].indexOf(':');
            if (colon > 0) {
                headers.put(lines[i].substring(0, colon).trim().toLowerCase(Locale.ROOT), lines[i].substring(colon + 1).trim());
            }
        }
        String self = "127.0.0.1:" + this.port();
        String local = "localhost:" + this.port();
        String host = headers.getOrDefault("host", "");
        if (!host.equals(self) && !host.equals(local)) {
            return Response.error(403, "wrong host");
        }
        String origin = headers.get("origin");
        if (origin != null && !origin.equals("http://" + self) && !origin.equals("http://" + local)) {
            return Response.error(403, "wrong origin");
        }
        int length;
        try {
            length = Integer.parseInt(headers.getOrDefault("content-length", "0"));
        } catch (NumberFormatException e) {
            return Response.error(400, "bad length");
        }
        if (length < 0 || length > MAX_BODY) {
            return Response.error(413, "too large");
        }
        String body = new String(in.readNBytes(length), StandardCharsets.UTF_8);
        String target = first[1];
        String path = target;
        Map<String, String> query = new HashMap<>();
        int q = target.indexOf('?');
        if (q >= 0) {
            path = target.substring(0, q);
            for (String pair : target.substring(q + 1).split("&")) {
                int eq = pair.indexOf('=');
                if (eq > 0) {
                    query.put(URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8), URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
                }
            }
        }
        if (path.startsWith("/api/")) {
            byte[] given = headers.getOrDefault("x-token", "").getBytes(StandardCharsets.UTF_8);
            if (!MessageDigest.isEqual(this.token, given)) {
                return Response.error(401, "wrong token");
            }
        }
        return this.handler.handle(new Request(first[0], path, query, body));
    }

    /** The request line and headers, up to the blank line. Null if the connection ends first or they are too long. */
    private static String readHead(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int last4 = 0;
        while (b.size() < MAX_HEAD) {
            int c = in.read();
            if (c < 0) {
                return null;
            }
            b.write(c);
            last4 = last4 << 8 | c;
            if (last4 == 0x0d0a0d0a) {
                String s = b.toString(StandardCharsets.ISO_8859_1);
                return s.substring(0, s.length() - 4);
            }
        }
        return null;
    }

    private void write(OutputStream out, Response r) throws IOException {
        String reason = switch (r.status()) {
            case 200 -> "OK";
            case 400 -> "Bad Request";
            case 401 -> "Unauthorized";
            case 403 -> "Forbidden";
            case 404 -> "Not Found";
            case 413 -> "Payload Too Large";
            case 503 -> "Service Unavailable";
            default -> "Error";
        };
        String head = "HTTP/1.1 " + r.status() + " " + reason + "\r\n"
            + "Content-Type: " + r.type() + "\r\n"
            + "Content-Length: " + r.body().length + "\r\n"
            + "Cache-Control: no-store\r\n"
            + "X-Content-Type-Options: nosniff\r\n"
            + "Referrer-Policy: no-referrer\r\n"
            + "Content-Security-Policy: " + this.csp + "\r\n"
            + "Connection: close\r\n\r\n";
        out.write(head.getBytes(StandardCharsets.ISO_8859_1));
        out.write(r.body());
        out.flush();
    }
}
