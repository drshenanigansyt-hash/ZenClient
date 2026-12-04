import fr.allan.zenclient.koan.wire.HubProtocol;
import fr.allan.zenclient.koan.wire.UdpConnection;
import fr.allan.zenclient.koan.wire.UdpEndpoint;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.net.InetSocketAddress;
import java.security.SecureRandom;
import java.util.List;
import java.util.UUID;

/**
 * Koan against a real Prismatica hub, with ZenClient's own copy of the wire code: handshake, a question (ASK) and a
 * voice request (SPEAK_PARTS). Start the hub with --no-account-check (no Mojang login here). Args: port. Prints ALL OK.
 */
public class KoanWireTest {
    public static void main(String[] args) throws Exception {
        int fails = 0;
        UdpConnection l = UdpEndpoint.connect(new InetSocketAddress("127.0.0.1", Integer.parseInt(args[0])), 5000, 16L << 20);
        DataInputStream in = new DataInputStream(new BufferedInputStream(l.input()));
        UUID me = UUID.randomUUID();
        l.send(HubProtocol.frame(HubProtocol.HELLO, out -> {
            out.writeUTF(HubProtocol.VERSION);
            HubProtocol.writeUuid(out, me);
            out.writeUTF("KoanTester");
        }));
        HubProtocol.Frame f = HubProtocol.read(in);
        System.out.println((f.type() == HubProtocol.CHALLENGE ? "ok   " : "FAIL ") + "challenge (" + f.type() + ")");
        fails += f.type() == HubProtocol.CHALLENGE ? 0 : 1;
        HubProtocol.readString(f.body(), 64);
        String nonce = HubProtocol.nonce(new SecureRandom());
        l.send(HubProtocol.frame(HubProtocol.PROOF, out -> out.writeUTF(nonce)));
        f = HubProtocol.read(in);
        System.out.println((f.type() == HubProtocol.WELCOME ? "ok   " : "FAIL ") + "welcome (" + f.type() + ")");
        fails += f.type() == HubProtocol.WELCOME ? 0 : 1;

        HubProtocol.Ask ask = new HubProtocol.Ask(7, "Koan", "en_us", "Context: this question comes from ZenClient. Player: KoanTester at 0 64 0.", List.of(), "What should I do next?");
        l.send(HubProtocol.frame(HubProtocol.ASK, ask::write));
        HubProtocol.Answered answered = null;
        long until = System.currentTimeMillis() + 30000L;
        while (answered == null && System.currentTimeMillis() < until) {
            f = HubProtocol.read(in);
            if (f.type() == HubProtocol.ANSWERED) {
                answered = HubProtocol.Answered.read(f.body());
            }
        }
        boolean ok = answered != null && answered.request() == 7 && answered.ok() && !answered.text().isBlank();
        System.out.println((ok ? "ok   " : "FAIL ") + "answer: " + (answered == null ? "none" : answered.status() + " \"" + answered.text() + "\""));
        fails += ok ? 0 : 1;
        boolean tagsGone = answered != null && !answered.text().contains("[E1]");
        System.out.println((tagsGone ? "ok   " : "FAIL ") + "block tags the report lacks are removed by the hub");
        fails += tagsGone ? 0 : 1;

        HubProtocol.Speak speak = new HubProtocol.Speak(8, "en_us", "Hello from Koan. This is a test of the voice.");
        l.send(HubProtocol.frame(HubProtocol.SPEAK_PARTS, speak::write));
        int parts = 0;
        long bytes = 0;
        String status = "none";
        until = System.currentTimeMillis() + 40000L;
        while (System.currentTimeMillis() < until) {
            f = HubProtocol.read(in);
            if (f.type() == HubProtocol.SPOKEN_PART) {
                HubProtocol.SpokenPart p = HubProtocol.SpokenPart.read(f.body());
                status = p.status();
                if (p.ok()) {
                    parts++;
                    bytes += p.pcm().length;
                }
                if (p.last()) {
                    break;
                }
            }
        }
        boolean voiced = parts > 0 && bytes > 1000;
        System.out.println((voiced ? "ok   " : "WARN ") + "voice: " + parts + " part(s), " + bytes + " bytes of PCM (last status " + status + ")");
        l.close();
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
