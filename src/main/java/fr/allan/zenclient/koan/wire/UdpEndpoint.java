package fr.allan.zenclient.koan.wire;

// Prismatica hub protocol (prismatica-hub/2), the same wire format as the Prismatica mod and its hub, so Koan talks to the same hub.

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public final class UdpEndpoint implements AutoCloseable {
   static final int MAGIC = 1347569969;
   static final int VERSION = 1;
   static final byte SYN = 1;
   static final byte SYNACK = 2;
   static final byte DATA = 3;
   static final byte ACK = 4;
   static final byte FIN = 5;
   static final int HEADER = 53;
   static final int SEGMENT = 1100;
   static final long TICK_MS = 10L;
   private static final SecureRandom RANDOM = new SecureRandom();
   private final DatagramSocket socket;
   private final Consumer<UdpConnection> accept;
   private final int maxConnections;
   private final long maxQueued;
   private final Map<Long, UdpConnection> connections = new ConcurrentHashMap<>();
   private final Thread thread;
   private volatile boolean closed;

   private UdpEndpoint(DatagramSocket socket, Consumer<UdpConnection> accept, int maxConnections, long maxQueued) throws IOException {
      this.socket = socket;
      this.accept = accept;
      this.maxConnections = maxConnections;
      this.maxQueued = maxQueued;
      socket.setSoTimeout(10);
      socket.setReceiveBufferSize(4194304);
      socket.setSendBufferSize(4194304);
      this.thread = new Thread(this::run, accept == null ? "Koan UDP link" : "Koan UDP endpoint");
      this.thread.setDaemon(true);
   }

   public static UdpEndpoint listen(InetSocketAddress bind, int maxConnections, long maxQueued, Consumer<UdpConnection> accept) throws IOException {
      UdpEndpoint endpoint = new UdpEndpoint(new DatagramSocket(bind), accept, maxConnections, maxQueued);
      endpoint.thread.start();
      return endpoint;
   }

   public static UdpConnection connect(InetSocketAddress to, int timeoutMs, long maxQueued) throws IOException {
      if (to.isUnresolved()) {
         throw new UnknownHostException(to.getHostString());
      } else {
         DatagramSocket socket = new DatagramSocket();
         socket.connect(to);
         UdpEndpoint endpoint = new UdpEndpoint(socket, null, 1, maxQueued);
         UdpConnection connection = new UdpConnection(endpoint, RANDOM.nextLong(), to, maxQueued, false, now());
         endpoint.connections.put(connection.id, connection);
         endpoint.thread.start();
         connection.awaitOpen(timeoutMs);
         return connection;
      }
   }

   public int port() {
      return this.socket.getLocalPort();
   }

   @Override
   public void close() {
      if (!this.closed) {
         this.closed = true;

         for (UdpConnection connection : this.connections.values()) {
            connection.abort();
            this.send(connection.header((byte)5, 0), connection.remote);
         }

         this.connections.clear();
         this.socket.close();
      }
   }

   static long now() {
      return System.nanoTime() / 1000000L;
   }

   private void run() {
      byte[] buffer = new byte[2048];
      DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
      List<byte[]> out = new ArrayList<>();
      long lastTick = 0L;

      while (!this.closed) {
         try {
            packet.setLength(buffer.length);
            this.socket.receive(packet);
            this.received(packet, now());
         } catch (SocketTimeoutException var13) {
         } catch (IOException var14) {
            if (this.closed || this.socket.isClosed()) {
               break;
            }
         }

         long now = now();
         if (now - lastTick >= 10L) {
            lastTick = now;

            for (UdpConnection connection : this.connections.values()) {
               out.clear();
               boolean ended = connection.tick(now, out);

               for (byte[] datagram : out) {
                  this.send(datagram, connection.remote);
               }

               if (ended) {
                  this.connections.remove(connection.id);
               }
            }

            if (this.accept == null && this.connections.isEmpty()) {
               this.closed = true;
               this.socket.close();
            }
         }
      }
   }

   private void received(DatagramPacket packet, long now) {
      if (packet.getLength() >= 53) {
         ByteBuffer in = ByteBuffer.wrap(packet.getData(), 0, packet.getLength());
         if (in.getInt() == 1347569969) {
            byte type = in.get();
            long id = in.getLong();
            int seq = in.getInt();
            int ack = in.getInt();
            long[] early = new long[]{in.getLong(), in.getLong(), in.getLong(), in.getLong()};
            UdpConnection connection = this.connections.get(id);
            SocketAddress from = packet.getSocketAddress();
            if (connection != null) {
               if (this.accept != null) {
                  connection.remote = from;
               }

               connection.received(type, seq, ack, early, packet.getData(), in.position(), in.remaining(), now);
            } else {
               if (this.accept != null && type == 1 && seq == 1 && this.connections.size() < this.maxConnections && !this.closed) {
                  connection = new UdpConnection(this, id, from, this.maxQueued, true, now);
                  this.connections.put(id, connection);
                  this.accept.accept(connection);
               } else if (type != 5) {
                  ByteBuffer fin = ByteBuffer.allocate(53);
                  fin.putInt(1347569969).put((byte)5).putLong(id);
                  this.send(fin.array(), from);
               }
            }
         }
      }
   }

   private void send(byte[] datagram, SocketAddress to) {
      try {
         this.socket.send(new DatagramPacket(datagram, datagram.length, to));
      } catch (IOException var4) {
      }
   }
}
