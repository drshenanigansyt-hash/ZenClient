package fr.allan.zenclient.util;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class DiscordIpc implements Closeable {
    private static final int HANDSHAKE = 0;
    private static final int FRAME = 1;
    private final Closeable handle;
    private final InputStream in;
    private final OutputStream out;

    private DiscordIpc(Closeable handle, InputStream in, OutputStream out) {
        this.handle = handle;
        this.in = in;
        this.out = out;
    }

    public static DiscordIpc connect(String applicationId) throws IOException {
        DiscordIpc ipc = open();
        JsonObject hello = new JsonObject();
        hello.addProperty("v", 1);
        hello.addProperty("client_id", applicationId);

        try {
            ipc.write(0, hello);
            JsonObject ready = ipc.read();
            if (!"READY".equals(ready.has("evt") && !ready.get("evt").isJsonNull() ? ready.get("evt").getAsString() : "")) {
                throw new IOException("Discord refused the application id: " + ready);
            } else {
                return ipc;
            }
        } catch (IOException e) {
            ipc.close();
            throw e;
        }
    }

    private static DiscordIpc open() throws IOException {
        boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");

        for (int i = 0; i < 10; i++) {
            try {
                if (windows) {
                    final RandomAccessFile pipe = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw");
                    InputStream in = new InputStream() {
                        @Override
                        public int read() throws IOException {
                            return pipe.read();
                        }

                        @Override
                        public int read(byte[] b, int off, int len) throws IOException {
                            return pipe.read(b, off, len);
                        }
                    };
                    OutputStream out = new OutputStream() {
                        @Override
                        public void write(int b) throws IOException {
                            pipe.write(b);
                        }

                        @Override
                        public void write(byte[] b, int off, int len) throws IOException {
                            pipe.write(b, off, len);
                        }
                    };
                    return new DiscordIpc(pipe, in, out);
                }

                for (Path dir : unixDirectories()) {
                    Path socket = dir.resolve("discord-ipc-" + i);
                    if (Files.exists(socket)) {
                        SocketChannel channel = SocketChannel.open(StandardProtocolFamily.UNIX);
                        channel.connect(UnixDomainSocketAddress.of(socket));
                        return new DiscordIpc(channel, Channels.newInputStream(channel), Channels.newOutputStream(channel));
                    }
                }
            } catch (IOException var6) {
            }
        }

        throw new IOException("Discord is not running");
    }

    private static List<Path> unixDirectories() {
        List<Path> dirs = new ArrayList<>();

        for (String env : new String[]{"XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP"}) {
            String value = System.getenv(env);
            if (value != null && !value.isBlank()) {
                Path base = Path.of(value);
                dirs.add(base);
                dirs.add(base.resolve("app/com.discordapp.Discord"));
                dirs.add(base.resolve("snap.discord"));
            }
        }

        dirs.add(Path.of("/tmp"));
        return dirs;
    }

    public void setActivity(JsonObject activity) throws IOException {
        JsonObject args = new JsonObject();
        args.addProperty("pid", ProcessHandle.current().pid());
        if (activity != null) {
            args.add("activity", activity);
        }

        JsonObject command = new JsonObject();
        command.addProperty("cmd", "SET_ACTIVITY");
        command.add("args", args);
        command.addProperty("nonce", UUID.randomUUID().toString());
        this.write(1, command);
        this.read();
    }

    private void write(int op, JsonObject json) throws IOException {
        byte[] payload = json.toString().getBytes(StandardCharsets.UTF_8);
        ByteBuffer frame = ByteBuffer.allocate(8 + payload.length).order(ByteOrder.LITTLE_ENDIAN);
        frame.putInt(op).putInt(payload.length).put(payload);
        this.out.write(frame.array());
        this.out.flush();
    }

    private JsonObject read() throws IOException {
        DataInputStream data = new DataInputStream(this.in);
        byte[] header = new byte[8];
        data.readFully(header);
        ByteBuffer h = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        h.getInt();
        int length = h.getInt();
        if (length >= 0 && length <= 1048576) {
            byte[] body = new byte[length];
            data.readFully(body);
            return JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
        } else {
            throw new IOException("Unexpected answer from Discord");
        }
    }

    @Override
    public void close() {
        try {
            this.handle.close();
        } catch (IOException var2) {
        }
    }
}
