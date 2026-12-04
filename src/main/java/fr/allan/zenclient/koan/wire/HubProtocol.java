package fr.allan.zenclient.koan.wire;

// Prismatica hub protocol (prismatica-hub/2), the same wire format as the Prismatica mod and its hub, so Koan talks to the same hub.

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class HubProtocol {
   public static final String VERSION = "prismatica-hub/2";
   public static final int DEFAULT_PORT = 25599;
   public static final int MAX_SCHEMATIC = 8388608;
   public static final int MAX_PLACEMENT = 65536;
   public static final int MAX_NOTE = 262144;
   public static final int MAX_LIVE = 1048576;
   public static final int CODE_LENGTH = 6;
   private static final String CODE_CHARACTERS = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
   private static final String CODE_PREFIX = "PRISM-";
   private static final int MAX_FRAME = 8454144;
   public static final byte HELLO = 1;
   public static final byte CHALLENGE = 2;
   public static final byte PROOF = 3;
   public static final byte WELCOME = 4;
   public static final byte DENIED = 5;
   public static final byte SEEN = 6;
   public static final byte USERS = 7;
   public static final byte SCHEMATIC = 8;
   public static final byte PLACEMENT = 9;
   public static final byte REMOVED = 10;
   public static final byte NOTE = 11;
   public static final byte KEEP = 12;
   public static final byte LIVE_OPEN = 13;
   public static final byte CODED = 14;
   public static final byte FETCH = 15;
   public static final byte FETCHED = 16;
   public static final byte LIVE = 17;
   public static final byte WATCHERS = 18;
   public static final byte LIVE_END = 19;
   public static final byte ASK = 20;
   public static final byte ANSWERED = 21;
   public static final byte SPEAK = 22;
   public static final byte SPOKEN = 23;
   public static final byte SPEAK_PARTS = 24;
   public static final byte SPOKEN_PART = 25;
   public static final byte REMARK = 26;
   public static final int MAX_SPOKEN_TEXT = 600;
   public static final int MAX_AUDIO = 4194304;
   public static final int MAX_QUESTION = 300;
   public static final int MAX_REPORT = 8000;
   public static final int MAX_EARLIER = 6;
   public static final int MAX_EARLIER_TEXT = 1000;

   private HubProtocol() {
   }

   public static List<String> sentences(String text) {
      List<String> pieces = new ArrayList<>();

      for (String s : text.strip().split("(?<=[.!?…])\\s+")) {
         while (s.length() > 220) {
            int cut = s.lastIndexOf(", ", 180);
            if (cut < 40) {
               break;
            }

            pieces.add(s.substring(0, cut + 1));
            s = s.substring(cut + 2);
         }

         pieces.add(s);
      }

      List<String> joined = new ArrayList<>();
      StringBuilder current = new StringBuilder();

      for (String p : pieces) {
         if (!p.isBlank()) {
            if (!current.isEmpty()) {
               current.append(' ');
            }

            current.append(p.strip());
            if (current.length() >= 25) {
               joined.add(current.toString());
               current.setLength(0);
            }
         }
      }

      if (!current.isEmpty()) {
         if (joined.isEmpty()) {
            joined.add(current.toString());
         } else {
            joined.set(joined.size() - 1, joined.getLast() + " " + current);
         }
      }

      return joined;
   }

   public static byte[] frame(byte type, HubProtocol.Body body) {
      try {
         ByteArrayOutputStream bytes = new ByteArrayOutputStream();
         DataOutputStream out = new DataOutputStream(bytes);
         out.writeInt(0);
         out.writeByte(type);
         body.write(out);
         out.flush();
         byte[] frame = bytes.toByteArray();
         ByteBuffer.wrap(frame).putInt(frame.length - 4);
         return frame;
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      }
   }

   public static HubProtocol.Frame read(DataInputStream in) throws IOException {
      int length = in.readInt();
      if (length >= 1 && length <= 8454144) {
         byte[] frame = new byte[length];
         in.readFully(frame);
         DataInputStream body = new DataInputStream(new ByteArrayInputStream(frame, 1, length - 1));
         return new HubProtocol.Frame(frame[0], body);
      } else {
         throw new IOException("A frame of " + length + " bytes");
      }
   }

   public static void writeUuid(DataOutputStream out, UUID id) throws IOException {
      out.writeLong(id.getMostSignificantBits());
      out.writeLong(id.getLeastSignificantBits());
   }

   public static UUID readUuid(DataInputStream in) throws IOException {
      return new UUID(in.readLong(), in.readLong());
   }

   public static String readString(DataInputStream in, int max) throws IOException {
      String s = in.readUTF();
      if (s.length() > max) {
         throw new IOException("A text of " + s.length() + " characters");
      } else {
         return s;
      }
   }

   public static void writeBytes(DataOutputStream out, byte[] data) throws IOException {
      out.writeInt(data.length);
      out.write(data);
   }

   public static byte[] readBytes(DataInputStream in, int max) throws IOException {
      int length = in.readInt();
      if (length >= 0 && length <= max) {
         byte[] data = new byte[length];
         in.readFully(data);
         return data;
      } else {
         throw new IOException("A block of " + length + " bytes");
      }
   }

   public static String newCode(SecureRandom random) {
      StringBuilder code = new StringBuilder();

      for (int i = 0; i < 6; i++) {
         code.append("23456789ABCDEFGHJKMNPQRSTUVWXYZ".charAt(random.nextInt("23456789ABCDEFGHJKMNPQRSTUVWXYZ".length())));
      }

      return code.toString();
   }

   public static String readCode(String typed) {
      String code = typed.toUpperCase(Locale.ROOT).replaceAll("[\\s-]", "");
      if (code.startsWith("PRISM")) {
         code = code.substring(5);
      }

      if (code.length() != 6) {
         return "";
      } else {
         for (int i = 0; i < code.length(); i++) {
            if ("23456789ABCDEFGHJKMNPQRSTUVWXYZ".indexOf(code.charAt(i)) < 0) {
               return "";
            }
         }

         return code;
      }
   }

   public static String showCode(String code) {
      return code.isEmpty() ? "" : "PRISM-" + code;
   }

   public static String nonce(SecureRandom random) {
      byte[] bytes = new byte[16];
      random.nextBytes(bytes);
      return HexFormat.of().formatHex(bytes);
   }

   public static String serverId(String hubNonce, String clientNonce) {
      try {
         MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
         sha1.update(("prismatica-hub:" + hubNonce + ":" + clientNonce).getBytes(StandardCharsets.UTF_8));
         return new BigInteger(sha1.digest()).toString(16);
      } catch (NoSuchAlgorithmException var3) {
         throw new IllegalStateException(var3);
      }
   }

   public static long seen(byte[] salt, UUID player) {
      try {
         MessageDigest sha = MessageDigest.getInstance("SHA-256");
         sha.update(salt);
         sha.update(ByteBuffer.allocate(16).putLong(player.getMostSignificantBits()).putLong(player.getLeastSignificantBits()).array());
         return ByteBuffer.wrap(sha.digest()).getLong();
      } catch (NoSuchAlgorithmException var3) {
         throw new IllegalStateException(var3);
      }
   }

   public static String sha256(byte[] data) {
      try {
         return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
      } catch (NoSuchAlgorithmException var2) {
         throw new IllegalStateException(var2);
      }
   }

   public record Answered(int request, String status, String text) {
      public boolean ok() {
         return "ok".equals(this.status);
      }

      public void write(DataOutputStream out) throws IOException {
         out.writeInt(this.request);
         out.writeUTF(this.status);
         out.writeUTF(this.text);
      }

      public static HubProtocol.Answered read(DataInputStream in) throws IOException {
         return new HubProtocol.Answered(in.readInt(), HubProtocol.readString(in, 32), HubProtocol.readString(in, 4000));
      }
   }

   public record Ask(int request, String name, String language, String report, List<String> earlier, String question) {
      public void write(DataOutputStream out) throws IOException {
         out.writeInt(this.request);
         out.writeUTF(this.name);
         out.writeUTF(this.language);
         out.writeUTF(this.report);
         out.writeInt(this.earlier.size());

         for (String text : this.earlier) {
            out.writeUTF(text);
         }

         out.writeUTF(this.question);
      }

      public static HubProtocol.Ask read(DataInputStream in) throws IOException {
         int request = in.readInt();
         String name = HubProtocol.readString(in, 32);
         String language = HubProtocol.readString(in, 16);
         String report = HubProtocol.readString(in, 8000);
         int n = in.readInt();
         if (n >= 0 && n <= 6) {
            List<String> earlier = new ArrayList<>();

            for (int i = 0; i < n; i++) {
               earlier.add(HubProtocol.readString(in, 1000));
            }

            return new HubProtocol.Ask(request, name, language, report, earlier, HubProtocol.readString(in, 300));
         } else {
            throw new IOException(n + " earlier texts");
         }
      }
   }

   public interface Body {
      void write(DataOutputStream var1) throws IOException;
   }

   public record Coded(int request, String code, String reason) {
      public void write(DataOutputStream out) throws IOException {
         out.writeInt(this.request);
         out.writeUTF(this.code);
         out.writeUTF(this.reason);
      }

      public static HubProtocol.Coded read(DataInputStream in) throws IOException {
         return new HubProtocol.Coded(in.readInt(), HubProtocol.readString(in, 32), HubProtocol.readString(in, 32));
      }
   }

   public record Fetched(int request, String status, boolean live, UUID owner, String ownerName, String code, String name, byte[] data) {
      public static HubProtocol.Fetched failed(int request, String status) {
         return new HubProtocol.Fetched(request, status, false, new UUID(0L, 0L), "", "", "", new byte[0]);
      }

      public boolean found() {
         return "ok".equals(this.status);
      }

      public void write(DataOutputStream out) throws IOException {
         out.writeInt(this.request);
         out.writeUTF(this.status);
         if (this.found()) {
            out.writeBoolean(this.live);
            HubProtocol.writeUuid(out, this.owner);
            out.writeUTF(this.ownerName);
            out.writeUTF(this.code);
            out.writeUTF(this.name);
            HubProtocol.writeBytes(out, this.data);
         }
      }

      public static HubProtocol.Fetched read(DataInputStream in) throws IOException {
         int request = in.readInt();
         String status = HubProtocol.readString(in, 32);
         return !"ok".equals(status)
            ? failed(request, status)
            : new HubProtocol.Fetched(
               request,
               status,
               in.readBoolean(),
               HubProtocol.readUuid(in),
               HubProtocol.readString(in, 16),
               HubProtocol.readString(in, 32),
               HubProtocol.readString(in, 128),
               HubProtocol.readBytes(in, 8388608)
            );
      }
   }

   public record Frame(byte type, DataInputStream body) {
   }

   public record Keep(int request, String code, String name, byte[] data) {
      public void write(DataOutputStream out) throws IOException {
         out.writeInt(this.request);
         out.writeUTF(this.code);
         out.writeUTF(this.name);
         HubProtocol.writeBytes(out, this.data);
      }

      public static HubProtocol.Keep read(DataInputStream in) throws IOException {
         return new HubProtocol.Keep(in.readInt(), HubProtocol.readString(in, 32), HubProtocol.readString(in, 128), HubProtocol.readBytes(in, 8388608));
      }
   }

   public record LiveEnd(String code, String reason) {
      public void write(DataOutputStream out) throws IOException {
         out.writeUTF(this.code);
         out.writeUTF(this.reason);
      }

      public static HubProtocol.LiveEnd read(DataInputStream in) throws IOException {
         return new HubProtocol.LiveEnd(HubProtocol.readString(in, 32), HubProtocol.readString(in, 32));
      }
   }

   public record LiveNews(String code, byte[] data) {
      public void write(DataOutputStream out) throws IOException {
         out.writeUTF(this.code);
         HubProtocol.writeBytes(out, this.data);
      }

      public static HubProtocol.LiveNews read(DataInputStream in) throws IOException {
         return new HubProtocol.LiveNews(HubProtocol.readString(in, 32), HubProtocol.readBytes(in, 1048576));
      }
   }

   public record Note(UUID owner, String ownerName, UUID to, String kind, String hash, byte[] data) {
      public void write(DataOutputStream out) throws IOException {
         HubProtocol.writeUuid(out, this.owner);
         out.writeUTF(this.ownerName);
         HubProtocol.writeUuid(out, this.to);
         out.writeUTF(this.kind);
         out.writeUTF(this.hash);
         HubProtocol.writeBytes(out, this.data);
      }

      public static HubProtocol.Note read(DataInputStream in) throws IOException {
         return new HubProtocol.Note(
            HubProtocol.readUuid(in),
            HubProtocol.readString(in, 16),
            HubProtocol.readUuid(in),
            HubProtocol.readString(in, 32),
            HubProtocol.readString(in, 64),
            HubProtocol.readBytes(in, 262144)
         );
      }
   }

   public record Placement(UUID owner, String ownerName, UUID id, String hash, String name, String dimension, byte[] data) {
      public void write(DataOutputStream out) throws IOException {
         HubProtocol.writeUuid(out, this.owner);
         out.writeUTF(this.ownerName);
         HubProtocol.writeUuid(out, this.id);
         out.writeUTF(this.hash);
         out.writeUTF(this.name);
         out.writeUTF(this.dimension);
         HubProtocol.writeBytes(out, this.data);
      }

      public static HubProtocol.Placement read(DataInputStream in) throws IOException {
         return new HubProtocol.Placement(
            HubProtocol.readUuid(in),
            HubProtocol.readString(in, 16),
            HubProtocol.readUuid(in),
            HubProtocol.readString(in, 64),
            HubProtocol.readString(in, 256),
            HubProtocol.readString(in, 128),
            HubProtocol.readBytes(in, 65536)
         );
      }
   }

   public record Speak(int request, String language, String text) {
      public void write(DataOutputStream out) throws IOException {
         out.writeInt(this.request);
         out.writeUTF(this.language);
         out.writeUTF(this.text);
      }

      public static HubProtocol.Speak read(DataInputStream in) throws IOException {
         return new HubProtocol.Speak(in.readInt(), HubProtocol.readString(in, 16), HubProtocol.readString(in, 600));
      }
   }

   public record Spoken(int request, String status, int rate, byte[] pcm) {
      public static HubProtocol.Spoken failed(int request, String status) {
         return new HubProtocol.Spoken(request, status, 0, new byte[0]);
      }

      public boolean ok() {
         return "ok".equals(this.status);
      }

      public void write(DataOutputStream out) throws IOException {
         out.writeInt(this.request);
         out.writeUTF(this.status);
         out.writeInt(this.rate);
         HubProtocol.writeBytes(out, this.pcm);
      }

      public static HubProtocol.Spoken read(DataInputStream in) throws IOException {
         return new HubProtocol.Spoken(in.readInt(), HubProtocol.readString(in, 32), in.readInt(), HubProtocol.readBytes(in, 4194304));
      }
   }

   public record SpokenPart(int request, int index, int count, String status, int characters, int rate, byte[] pcm) {
      public static HubProtocol.SpokenPart failed(int request, int index, int count, String status) {
         return new HubProtocol.SpokenPart(request, index, count, status, 0, 0, new byte[0]);
      }

      public boolean ok() {
         return "ok".equals(this.status);
      }

      public boolean last() {
         return this.index + 1 >= this.count || !this.ok();
      }

      public void write(DataOutputStream out) throws IOException {
         out.writeInt(this.request);
         out.writeInt(this.index);
         out.writeInt(this.count);
         out.writeUTF(this.status);
         out.writeInt(this.characters);
         out.writeInt(this.rate);
         HubProtocol.writeBytes(out, this.pcm);
      }

      public static HubProtocol.SpokenPart read(DataInputStream in) throws IOException {
         return new HubProtocol.SpokenPart(
            in.readInt(), in.readInt(), in.readInt(), HubProtocol.readString(in, 32), in.readInt(), in.readInt(), HubProtocol.readBytes(in, 4194304)
         );
      }
   }

   public record Watchers(String code, List<String> names) {
      public void write(DataOutputStream out) throws IOException {
         out.writeUTF(this.code);
         out.writeInt(this.names.size());

         for (String name : this.names) {
            out.writeUTF(name);
         }
      }

      public static HubProtocol.Watchers read(DataInputStream in) throws IOException {
         String code = HubProtocol.readString(in, 32);
         int n = in.readInt();
         if (n >= 0 && n <= 1000) {
            List<String> names = new ArrayList<>();

            for (int i = 0; i < n; i++) {
               names.add(HubProtocol.readString(in, 16));
            }

            return new HubProtocol.Watchers(code, names);
         } else {
            throw new IOException(n + " watchers");
         }
      }
   }
}
