package fr.allan.zenclient.koan;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import org.slf4j.LoggerFactory;

/** Plays the voice the hub sends (16-bit mono PCM), one sentence after another, at the game's Voice/Speech volume. */
public final class KoanVoice {
    private static final byte[] END = new byte[0];
    private static volatile Utterance current;
    private static boolean warned;

    private KoanVoice() {
    }

    private static final class Utterance {
        final LinkedBlockingQueue<byte[]> parts = new LinkedBlockingQueue<>();
        final int rate;
        final float volume;

        Utterance(int rate, float volume) {
            this.rate = rate;
            this.volume = volume;
        }
    }

    public static void start(byte[] pcm, int rate, boolean last) {
        stop();
        Minecraft mc = Minecraft.getInstance();
        float volume = mc.options.getSoundSourceVolume(SoundSource.VOICE) * mc.options.getSoundSourceVolume(SoundSource.MASTER);
        if (volume <= 0.0F) {
            return;
        }
        Utterance u = new Utterance(rate, volume);
        u.parts.add(pcm);
        if (last) {
            u.parts.add(END);
        }
        current = u;
        Thread t = new Thread(() -> play(u), "Koan voice");
        t.setDaemon(true);
        t.start();
    }

    public static void next(byte[] pcm, boolean last) {
        Utterance u = current;
        if (u != null) {
            u.parts.add(pcm);
            if (last) {
                u.parts.add(END);
            }
        }
    }

    public static void stop() {
        current = null;
    }

    private static void play(Utterance u) {
        AudioFormat format = new AudioFormat(u.rate, 16, 1, true, false);
        try (SourceDataLine line = AudioSystem.getSourceDataLine(format)) {
            line.open(format, u.rate / 5 * 2);
            line.start();
            byte[] chunk = new byte[4096];
            while (current == u) {
                byte[] pcm = u.parts.poll(15000L, TimeUnit.MILLISECONDS);
                if (pcm == null || pcm == END) {
                    break;
                }
                for (int at = 0; at + 1 < pcm.length && current == u; at += chunk.length) {
                    int n = Math.min(chunk.length, pcm.length - at) & -2;
                    for (int i = 0; i < n; i += 2) {
                        int sample = Math.round((short)(pcm[at + i] & 255 | pcm[at + i + 1] << 8) * u.volume);
                        chunk[i] = (byte)sample;
                        chunk[i + 1] = (byte)(sample >> 8);
                    }
                    line.write(chunk, 0, n);
                }
            }
            if (current == u) {
                line.drain();
            } else {
                line.flush();
            }
        } catch (IllegalArgumentException | LineUnavailableException e) {
            if (!warned) {
                warned = true;
                LoggerFactory.getLogger("ZenClient").info("[ZenClient] Koan's voice cannot play here: {}", e.toString());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
