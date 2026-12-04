package fr.allan.zenclient.koan.wire;

// Prismatica hub protocol (prismatica-hub/2), the same wire format as the Prismatica mod and its hub, so Koan talks to the same hub.

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.ConnectException;
import java.net.SocketAddress;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class UdpConnection implements AutoCloseable {
   private static final int MAX_WINDOW = 256;
   private static final int MIN_WINDOW = 8;
   private static final int RECEIVE_WINDOW = 1024;
   private static final int BURST = 64;
   private static final long MAX_READABLE = 50331648L;
   private static final long TIMEOUT_MS = 30000L;
   private static final long KEEPALIVE_MS = 4000L;
   private static final long SYN_EVERY_MS = 300L;
   private static final long LINGER_MS = 5000L;
   final long id;
   volatile SocketAddress remote;
   private final UdpEndpoint endpoint;
   private final long maxQueued;
   private UdpConnection.State state;
   private boolean synAckDue;
   private boolean ackDue;
   private boolean finDue;
   private long lastHeard;
   private long lastSent;
   private long closingSince;
   private final ArrayDeque<byte[]> queue = new ArrayDeque<>();
   private int queueOffset;
   private long queued;
   private final ArrayDeque<UdpConnection.Segment> flight = new ArrayDeque<>();
   private int nextSeq;
   private int highestAcked = -1;
   private double window = 16.0;
   private double threshold = 256.0;
   private double srtt = -1.0;
   private double rttvar;
   private long rto = 1000L;
   private long lastCut;
   private int expected;
   private final Map<Integer, byte[]> early = new HashMap<>();
   private final ArrayDeque<byte[]> readable = new ArrayDeque<>();
   private int readOffset;
   private long readableBytes;
   private final InputStream input = new UdpConnection.Input();

   UdpConnection(UdpEndpoint endpoint, long id, SocketAddress remote, long maxQueued, boolean accepted, long now) {
      this.endpoint = endpoint;
      this.id = id;
      this.remote = remote;
      this.maxQueued = maxQueued;
      this.state = accepted ? UdpConnection.State.OPEN : UdpConnection.State.CONNECTING;
      this.synAckDue = accepted;
      this.lastHeard = now;
      this.lastSent = -4611686018427387904L;
   }

   public InputStream input() {
      return this.input;
   }

   public synchronized boolean send(byte[] data) {
      if (this.state != UdpConnection.State.OPEN) {
         return false;
      } else if (this.queued + data.length > this.maxQueued) {
         this.abort();
         return false;
      } else {
         this.queue.add(data);
         this.queued += data.length;
         return true;
      }
   }

   public synchronized boolean isOpen() {
      return this.state == UdpConnection.State.OPEN;
   }

   public synchronized long pending() {
      long bytes = this.queued;

      for (UdpConnection.Segment segment : this.flight) {
         if (!segment.acked) {
            bytes += segment.data.length;
         }
      }

      return bytes;
   }

   @Override
   public synchronized void close() {
      if (this.state == UdpConnection.State.OPEN) {
         this.state = UdpConnection.State.CLOSING;
         this.closingSince = UdpEndpoint.now();
      } else if (this.state == UdpConnection.State.CONNECTING) {
         this.state = UdpConnection.State.CLOSED;
      }

      this.notifyAll();
   }

   synchronized void abort() {
      if (this.state != UdpConnection.State.CLOSED) {
         this.queue.clear();
         this.queued = 0L;
         this.flight.clear();
         this.state = UdpConnection.State.CLOSING;
         this.finDue = true;
         this.notifyAll();
      }
   }

   synchronized void awaitOpen(long timeoutMs) throws IOException {
      long end = UdpEndpoint.now() + timeoutMs;

      try {
         while (this.state == UdpConnection.State.CONNECTING) {
            long left = end - UdpEndpoint.now();
            if (left <= 0L) {
               this.state = UdpConnection.State.CLOSED;
               throw new SocketTimeoutException("No answer from " + this.remote);
            }

            this.wait(left);
         }
      } catch (InterruptedException var7) {
         this.state = UdpConnection.State.CLOSED;
         Thread.currentThread().interrupt();
         throw new InterruptedIOException();
      }

      if (this.state != UdpConnection.State.OPEN) {
         throw new ConnectException("Refused by " + this.remote);
      }
   }

   synchronized void received(byte type, int seq, int ack, long[] earlyBits, byte[] data, int offset, int length, long now) {
      if (this.state != UdpConnection.State.CLOSED) {
         this.lastHeard = now;
         switch (type) {
            case 1:
               this.synAckDue = this.state == UdpConnection.State.OPEN;
               break;
            case 2:
               this.opened();
               break;
            case 3:
               this.opened();
               this.acknowledge(ack, earlyBits, now);
               this.take(seq, data, offset, length);
               this.ackDue = true;
               break;
            case 4:
               this.acknowledge(ack, earlyBits, now);
               break;
            case 5:
               this.state = UdpConnection.State.CLOSED;
               this.notifyAll();
         }
      }
   }

   private void opened() {
      if (this.state == UdpConnection.State.CONNECTING) {
         this.state = UdpConnection.State.OPEN;
         this.notifyAll();
      }
   }

   private void acknowledge(int ack, long[] earlyBits, long now) {
      int newly = 0;

      while (!this.flight.isEmpty() && this.flight.peekFirst().seq < ack) {
         UdpConnection.Segment segment = this.flight.pollFirst();
         if (!segment.acked) {
            newly++;
            this.sample(segment, now);
         }
      }

      for (UdpConnection.Segment segment : this.flight) {
         int d = segment.seq - ack - 1;
         if (!segment.acked && d >= 0 && d < 256 && (earlyBits[d >> 6] >>> (d & 63) & 1L) != 0L) {
            segment.acked = true;
            newly++;
            this.sample(segment, now);
            this.highestAcked = Math.max(this.highestAcked, segment.seq);
         }
      }

      while (!this.flight.isEmpty() && this.flight.peekFirst().acked) {
         this.flight.pollFirst();
      }

      this.highestAcked = Math.max(this.highestAcked, ack - 1);

      for (int i = 0; i < newly; i++) {
         this.window = this.window + (this.window < this.threshold ? 1.0 : 1.0 / this.window);
      }

      this.window = Math.min(this.window, 256.0);
      if (newly > 0 && this.flight.isEmpty() && this.queued == 0L) {
         this.notifyAll();
      }
   }

   private void sample(UdpConnection.Segment segment, long now) {
      if (segment.sends == 1) {
         double rtt = Math.max(1L, now - segment.sentAt);
         if (this.srtt < 0.0) {
            this.srtt = rtt;
            this.rttvar = rtt / 2.0;
         } else {
            this.rttvar = 0.75 * this.rttvar + 0.25 * Math.abs(this.srtt - rtt);
            this.srtt = 0.875 * this.srtt + 0.125 * rtt;
         }

         this.rto = Math.clamp((long)(this.srtt + 4.0 * this.rttvar), 200, 3000);
      }
   }

   private void take(int seq, byte[] data, int offset, int length) {
      if (seq >= this.expected
         && seq - this.expected < 1024
         && this.readableBytes <= 50331648L
         && (this.state == UdpConnection.State.OPEN || this.state == UdpConnection.State.CLOSING)) {
         byte[] bytes = new byte[length];
         System.arraycopy(data, offset, bytes, 0, length);
         if (seq != this.expected) {
            this.early.putIfAbsent(seq, bytes);
         } else {
            this.deliver(bytes);
            this.expected++;

            byte[] next;
            while ((next = this.early.remove(this.expected)) != null) {
               this.deliver(next);
               this.expected++;
            }

            this.notifyAll();
         }
      }
   }

   private void deliver(byte[] bytes) {
      if (bytes.length > 0) {
         this.readable.add(bytes);
         this.readableBytes += bytes.length;
      }
   }

   synchronized boolean tick(long now, List<byte[]> out) {
      if (this.state == UdpConnection.State.CLOSED) {
         return true;
      } else if (this.state == UdpConnection.State.CONNECTING) {
         if (now - this.lastSent >= 300L) {
            out.add(this.header((byte)1, 1));
            this.lastSent = now;
         }

         return false;
      } else if (!this.finDue && now - this.lastHeard <= 30000L) {
         long[] earlyBits = this.earlyBits();
         boolean carried = false;
         if (this.synAckDue) {
            out.add(this.header((byte)2, 0));
            this.synAckDue = false;
         }

         boolean lost = false;
         int resent = 0;
         int unacked = 0;

         for (UdpConnection.Segment segment : this.flight) {
            if (!segment.acked) {
               unacked++;
               if (resent < 64) {
                  long wait = Math.min(this.rto << Math.min(segment.sends - 1, 4), 10000L);
                  boolean late = now - segment.sentAt >= wait;
                  boolean skipped = !segment.hurried
                     && segment.seq < this.highestAcked
                     && now - segment.sentAt >= (this.srtt < 0.0 ? this.rto : (long)this.srtt) + 20L;
                  if (late || skipped) {
                     segment.hurried |= skipped;
                     segment.sentAt = now;
                     segment.sends++;
                     out.add(this.data(segment, earlyBits));
                     carried = true;
                     lost = true;
                     resent++;
                  }
               }
            }
         }

         if (lost && now - this.lastCut > Math.max(this.srtt, 50.0)) {
            this.threshold = Math.max(this.window * 0.7, 8.0);
            this.window = this.threshold;
            this.lastCut = now;
         }

         int sent = 0;

         for (int oldest = this.flight.isEmpty() ? this.nextSeq : this.flight.peekFirst().seq;
            this.queued > 0L && unacked < (int)this.window && this.nextSeq - oldest < 960 && sent < 64;
            sent++
         ) {
            UdpConnection.Segment segmentx = new UdpConnection.Segment(this.nextSeq++, this.nextChunk());
            segmentx.sentAt = now;
            segmentx.sends = 1;
            this.flight.add(segmentx);
            out.add(this.data(segmentx, earlyBits));
            carried = true;
            unacked++;
         }

         if (this.ackDue && !carried || now - this.lastSent >= 4000L) {
            out.add(this.header((byte)4, 0, earlyBits));
         }

         this.ackDue = false;
         if (!out.isEmpty()) {
            this.lastSent = now;
         }

         if (this.state != UdpConnection.State.CLOSING || (this.queued != 0L || !this.flight.isEmpty()) && now - this.closingSince <= 5000L) {
            return false;
         } else {
            out.add(this.header((byte)5, 0));
            this.state = UdpConnection.State.CLOSED;
            this.notifyAll();
            return true;
         }
      } else {
         out.add(this.header((byte)5, 0));
         this.state = UdpConnection.State.CLOSED;
         this.notifyAll();
         return true;
      }
   }

   private byte[] nextChunk() {
      byte[] chunk = new byte[(int)Math.min(1100L, this.queued)];
      int filled = 0;

      while (filled < chunk.length) {
         byte[] head = this.queue.peekFirst();
         int n = Math.min(head.length - this.queueOffset, chunk.length - filled);
         System.arraycopy(head, this.queueOffset, chunk, filled, n);
         filled += n;
         this.queueOffset += n;
         if (this.queueOffset == head.length) {
            this.queue.pollFirst();
            this.queueOffset = 0;
         }
      }

      this.queued -= chunk.length;
      return chunk;
   }

   private long[] earlyBits() {
      long[] bits = new long[4];

      for (int seq : this.early.keySet()) {
         int d = seq - this.expected - 1;
         if (d >= 0 && d < 256) {
            bits[d >> 6] = bits[d >> 6] | 1L << (d & 63);
         }
      }

      return bits;
   }

   synchronized byte[] header(byte type, int seq) {
      return this.header(type, seq, new long[4]);
   }

   private byte[] header(byte type, int seq, long[] earlyBits) {
      return this.packet(type, seq, earlyBits, null).array();
   }

   private byte[] data(UdpConnection.Segment segment, long[] earlyBits) {
      return this.packet((byte)3, segment.seq, earlyBits, segment.data).array();
   }

   private ByteBuffer packet(byte type, int seq, long[] earlyBits, byte[] data) {
      ByteBuffer out = ByteBuffer.allocate(53 + (data == null ? 0 : data.length));
      out.putInt(1347569969).put(type).putLong(this.id).putInt(seq).putInt(this.expected);

      for (long bits : earlyBits) {
         out.putLong(bits);
      }

      if (data != null) {
         out.put(data);
      }

      return out;
   }

   private final class Input extends InputStream {
      @Override
      public int read() throws IOException {
         byte[] one = new byte[1];
         return this.read(one, 0, 1) < 0 ? -1 : one[0] & 0xFF;
      }

      @Override
      public int read(byte[] b, int off, int len) throws IOException {
         if (len == 0) {
            return 0;
         } else {
            synchronized (UdpConnection.this) {
               try {
                  while (UdpConnection.this.readableBytes == 0L) {
                     if (UdpConnection.this.state != UdpConnection.State.OPEN) {
                        return -1;
                     }

                     UdpConnection.this.wait();
                  }
               } catch (InterruptedException var9) {
                  Thread.currentThread().interrupt();
                  throw new InterruptedIOException();
               }

               int done = 0;

               while (done < len && !UdpConnection.this.readable.isEmpty()) {
                  byte[] head = UdpConnection.this.readable.peekFirst();
                  int n = Math.min(head.length - UdpConnection.this.readOffset, len - done);
                  System.arraycopy(head, UdpConnection.this.readOffset, b, off + done, n);
                  done += n;
                  UdpConnection.this.readOffset += n;
                  if (UdpConnection.this.readOffset == head.length) {
                     UdpConnection.this.readable.pollFirst();
                     UdpConnection.this.readOffset = 0;
                  }
               }

               UdpConnection.this.readableBytes -= done;
               return done;
            }
         }
      }

      @Override
      public int available() {
         synchronized (UdpConnection.this) {
            return (int)Math.min(2147483647L, UdpConnection.this.readableBytes);
         }
      }
   }

   private static final class Segment {
      final int seq;
      final byte[] data;
      long sentAt;
      int sends;
      boolean acked;
      boolean hurried;

      Segment(int seq, byte[] data) {
         this.seq = seq;
         this.data = data;
      }
   }

   private static enum State {
      CONNECTING,
      OPEN,
      CLOSING,
      CLOSED;
   }
}
