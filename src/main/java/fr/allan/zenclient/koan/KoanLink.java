package fr.allan.zenclient.koan;

import com.mojang.authlib.exceptions.AuthenticationException;
import fr.allan.zenclient.koan.wire.HubProtocol;
import fr.allan.zenclient.koan.wire.UdpConnection;
import fr.allan.zenclient.koan.wire.UdpEndpoint;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.security.SecureRandom;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Koan's link to the Prismatica hub, over the hub's own protocol (prismatica-hub/2): the same handshake as the Prismatica
 * mod (Mojang vouches for the account with joinServer, as when joining a Minecraft server), then questions (ASK) and
 * voice requests (SPEAK_PARTS). Everything else the hub sends (shared placements, codes...) is Prismatica's and ignored.
 */
public final class KoanLink {
    private static final Logger LOG = LoggerFactory.getLogger("ZenClient");
    private static final long MAX_QUEUED = 16L * 1024 * 1024;
    private static final SecureRandom RANDOM = new SecureRandom();

    public enum Status { OFF, CONNECTING, ONLINE, UNREACHABLE, REFUSED }

    private volatile Status status = Status.OFF;
    private volatile String refusal = "";
    private volatile UdpConnection link;
    private volatile boolean running;
    private Thread thread;
    private String address = "";
    private final AtomicInteger requests = new AtomicInteger();
    private final Map<Integer, Consumer<HubProtocol.Answered>> answers = new ConcurrentHashMap<>();
    private final Map<Integer, Consumer<HubProtocol.SpokenPart>> voices = new ConcurrentHashMap<>();

    public Status status() {
        return this.status;
    }

    public String refusal() {
        return this.refusal;
    }

    public boolean online() {
        return this.status == Status.ONLINE;
    }

    public String address() {
        return this.address;
    }

    /** Starts (or restarts, when the address changed) the background link. */
    public synchronized void start(String address) {
        if (this.running && address.equals(this.address)) {
            return;
        }
        this.stop();
        this.running = true;
        this.address = address;
        this.status = Status.CONNECTING;
        this.thread = new Thread(this::run, "Koan hub");
        this.thread.setDaemon(true);
        this.thread.start();
    }

    public synchronized void stop() {
        this.running = false;
        UdpConnection l = this.link;
        if (l != null) {
            l.close();
        }
        if (this.thread != null) {
            this.thread.interrupt();
            this.thread = null;
        }
        this.status = Status.OFF;
        this.failAll("hub_down");
    }

    private void failAll(String why) {
        Minecraft mc = Minecraft.getInstance();
        for (Map.Entry<Integer, Consumer<HubProtocol.Answered>> e : this.answers.entrySet()) {
            HubProtocol.Answered a = new HubProtocol.Answered(e.getKey(), why, "");
            Consumer<HubProtocol.Answered> cb = e.getValue();
            mc.execute(() -> cb.accept(a));
        }
        this.answers.clear();
        for (Map.Entry<Integer, Consumer<HubProtocol.SpokenPart>> e : this.voices.entrySet()) {
            HubProtocol.SpokenPart p = HubProtocol.SpokenPart.failed(e.getKey(), 0, 1, why);
            Consumer<HubProtocol.SpokenPart> cb = e.getValue();
            mc.execute(() -> cb.accept(p));
        }
        this.voices.clear();
    }

    private void run() {
        int failures = 0;
        while (this.running) {
            long retry;
            try {
                this.linkUp();
                retry = 2000L;
            } catch (Refused e) {
                this.status = Status.REFUSED;
                this.refusal = e.getMessage();
                LOG.warn("[ZenClient] Koan: the hub turned this player away ({})", e.getMessage());
                retry = 300000L;
            } catch (IOException | RuntimeException e) {
                if (this.status == Status.ONLINE) {
                    failures = 0;
                }
                this.status = Status.UNREACHABLE;
                if (failures == 0 && this.running) {
                    LOG.info("[ZenClient] Koan: no link to the hub at {}: {}", this.address, e.toString());
                }
                retry = Math.min(60000L, 3000L << Math.min(failures++, 5));
            } finally {
                UdpConnection l = this.link;
                this.link = null;
                if (l != null) {
                    l.close();
                }
                if (this.running) {
                    this.failAll("hub_down");
                }
            }
            if (!this.running) {
                return;
            }
            try {
                Thread.sleep(retry);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private void linkUp() throws IOException {
        UdpConnection l = UdpEndpoint.connect(resolve(this.address), 5000, MAX_QUEUED);
        this.link = l;
        DataInputStream in = new DataInputStream(new BufferedInputStream(l.input()));
        Minecraft mc = Minecraft.getInstance();
        User user = mc.getUser();
        l.send(HubProtocol.frame(HubProtocol.HELLO, out -> {
            out.writeUTF(HubProtocol.VERSION);
            HubProtocol.writeUuid(out, user.getProfileId());
            out.writeUTF(user.getName());
        }));
        HubProtocol.Frame challenge = expect(in, HubProtocol.CHALLENGE);
        String hubNonce = HubProtocol.readString(challenge.body(), 64);
        String clientNonce = HubProtocol.nonce(RANDOM);
        try {
            // what a Minecraft server login does: Mojang notes that this account is joining "this server"
            mc.services().sessionService().joinServer(user.getProfileId(), user.getAccessToken(), HubProtocol.serverId(hubNonce, clientNonce));
        } catch (AuthenticationException e) {
            LOG.info("[ZenClient] Koan: Mojang did not note this player for the hub: {}", e.getMessage());
        }
        l.send(HubProtocol.frame(HubProtocol.PROOF, out -> out.writeUTF(clientNonce)));
        HubProtocol.Frame welcome = expect(in, HubProtocol.WELCOME);
        HubProtocol.readUuid(welcome.body());
        HubProtocol.readString(welcome.body(), 16);
        welcome.body().readFully(new byte[16]);
        this.status = Status.ONLINE;
        this.refusal = "";
        while (this.running) {
            HubProtocol.Frame frame = HubProtocol.read(in);
            switch (frame.type()) {
                case HubProtocol.ANSWERED -> {
                    HubProtocol.Answered a = HubProtocol.Answered.read(frame.body());
                    Consumer<HubProtocol.Answered> cb = this.answers.remove(a.request());
                    if (cb != null) {
                        mc.execute(() -> cb.accept(a));
                    }
                }
                case HubProtocol.SPOKEN_PART -> {
                    HubProtocol.SpokenPart p = HubProtocol.SpokenPart.read(frame.body());
                    Consumer<HubProtocol.SpokenPart> cb = p.last() ? this.voices.remove(p.request()) : this.voices.get(p.request());
                    if (cb != null) {
                        mc.execute(() -> cb.accept(p));
                    }
                }
                default -> {
                    // Prismatica's sharing traffic: not ours
                }
            }
        }
    }

    static InetSocketAddress resolve(String address) {
        String host = address.trim();
        int port = HubProtocol.DEFAULT_PORT;
        int colon = host.lastIndexOf(':');
        if (colon > 0 && host.indexOf(':') == colon) {
            port = Integer.parseInt(host.substring(colon + 1).trim());
            host = host.substring(0, colon);
        }
        return new InetSocketAddress(host.trim(), port);
    }

    private static HubProtocol.Frame expect(DataInputStream in, byte type) throws IOException {
        HubProtocol.Frame frame = HubProtocol.read(in);
        if (frame.type() == HubProtocol.DENIED) {
            throw new Refused(HubProtocol.readString(frame.body(), 64));
        }
        if (frame.type() != type) {
            throw new IOException("The hub said " + frame.type() + " in place of " + type);
        }
        return frame;
    }

    /** Sends a question; returns its request id, or -1 when the hub is not linked. */
    public int ask(String name, String language, String report, List<String> earlier, String question, Consumer<HubProtocol.Answered> onAnswer) {
        UdpConnection l = this.link;
        if (l == null || !this.online()) {
            return -1;
        }
        int id = this.requests.incrementAndGet();
        this.answers.put(id, onAnswer);
        HubProtocol.Ask ask = new HubProtocol.Ask(id, cap(name, 16), cap(language, 16), cap(report, HubProtocol.MAX_REPORT), earlier,
            cap(question, HubProtocol.MAX_QUESTION));
        l.send(HubProtocol.frame(HubProtocol.ASK, ask::write));
        return id;
    }

    /** Asks the hub to speak a text (Windows' voices), sentence by sentence. */
    public int speak(String language, String text, Consumer<HubProtocol.SpokenPart> onPart) {
        UdpConnection l = this.link;
        if (l == null || !this.online()) {
            return -1;
        }
        int id = this.requests.incrementAndGet();
        this.voices.put(id, onPart);
        HubProtocol.Speak speak = new HubProtocol.Speak(id, cap(language, 16), cap(text, HubProtocol.MAX_SPOKEN_TEXT));
        l.send(HubProtocol.frame(HubProtocol.SPEAK_PARTS, speak::write));
        return id;
    }

    /** Gives up on a question that never got an answer. */
    public boolean forget(int request) {
        return this.answers.remove(request) != null;
    }

    private static String cap(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    private static final class Refused extends IOException {
        Refused(String reason) {
            super(reason);
        }
    }
}
