package ro.geovila.app;

import java.io.DataInputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/**
 * Talks to the Wi-Fi stick of a Deye inverter on the house's own network (Solarman V5 on port 8899, Modbus inside).
 * It can only read holding registers (Modbus function 3): there is no code here that writes to the inverter.
 */
final class SolarLink {
    private SolarLink() {}

    private static final int PORT = 8899, FIND_PORT = 48899;
    private static final Random RND = new Random();

    /** Asks the network "which sticks are here?": { serial: ip }. A mesh router may not pass the call to everyone: if nobody answers, each address is asked by itself. */
    static Map<String, String> find(DatagramSocket s, Collection<InetAddress> to, Collection<InetAddress> each, long millis) throws IOException {
        Map<String, String> out = new LinkedHashMap<>();
        byte[][] ask = { "WIFIKIT-214028-READ".getBytes(StandardCharsets.US_ASCII), "HF-A11ASSISTHREAD".getBytes(StandardCharsets.US_ASCII) };
        s.setBroadcast(true);
        s.setSoTimeout(250);
        long end = System.currentTimeMillis() + millis, next = 0;
        boolean asked = each.isEmpty();
        byte[] buf = new byte[512];
        while (System.currentTimeMillis() < end || !asked && out.isEmpty()) {
            if (System.currentTimeMillis() >= end) {
                asked = true;
                for (InetAddress a : each) {
                    try { s.send(new DatagramPacket(ask[0], ask[0].length, a, FIND_PORT)); } catch (IOException e) { /* nobody there */ }
                    try { Thread.sleep(3); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return out; }
                }
                end = System.currentTimeMillis() + 2500; next = end;
            }
            if (System.currentTimeMillis() >= next) {
                for (InetAddress a : to) for (byte[] q : ask) try { s.send(new DatagramPacket(q, q.length, a, FIND_PORT)); } catch (IOException e) { /* this address cannot be reached: the others may */ }
                next = System.currentTimeMillis() + 900;
            }
            DatagramPacket p = new DatagramPacket(buf, buf.length);
            try { s.receive(p); } catch (SocketTimeoutException e) { continue; }
            String[] f = new String(p.getData(), 0, p.getLength(), StandardCharsets.US_ASCII).trim().split(",");   // ip,mac,serial
            if (f.length >= 3 && f[2].trim().matches("\\d{6,10}")) out.put(f[2].trim(), p.getAddress().getHostAddress());
        }
        return out;
    }

    /** Reads groups of registers, one after another on the same connection; a group the inverter does not have is null. */
    static Map<Integer, int[]> read(Socket s, InetAddress ip, long serial, int[][] groups) throws IOException {
        Map<Integer, int[]> out = new LinkedHashMap<>();
        try {
            s.connect(new InetSocketAddress(ip, PORT), 3500);
            s.setSoTimeout(5000);
            s.setTcpNoDelay(true);
            DataInputStream in = new DataInputStream(s.getInputStream());
            int seq = RND.nextInt(200) + 1;
            for (int[] g : groups) {
                seq = seq % 255 + 1;
                s.getOutputStream().write(frame(serial, seq, modbus(g[0], g[1])));
                s.getOutputStream().flush();
                out.put(g[0], registers(answer(in, seq), g[1]));
            }
        } finally { try { s.close(); } catch (IOException e) { /* already closed */ } }
        return out;
    }

    private static byte[] modbus(int start, int count) {
        byte[] m = { 1, 3, (byte) (start >> 8), (byte) start, (byte) (count >> 8), (byte) count, 0, 0 };
        int crc = crc(m, 6);
        m[6] = (byte) crc; m[7] = (byte) (crc >> 8);
        return m;
    }

    private static byte[] frame(long serial, int seq, byte[] modbus) {
        int len = 15 + modbus.length;
        byte[] f = new byte[11 + len + 2];
        f[0] = (byte) 0xA5; f[1] = (byte) len; f[2] = (byte) (len >> 8);
        f[3] = 0x10; f[4] = 0x45;                                   // request
        f[5] = (byte) seq; f[6] = 0;
        for (int i = 0; i < 4; i++) f[7 + i] = (byte) (serial >> (8 * i));
        f[11] = 2;                                                  // "for the inverter"; the 14 bytes after it stay 0
        System.arraycopy(modbus, 0, f, 26, modbus.length);
        f[f.length - 2] = sum(f);
        f[f.length - 1] = 0x15;
        return f;
    }

    /** The Modbus part of the answer to request number seq; other messages of the stick (heartbeats) are passed over. */
    private static byte[] answer(DataInputStream in, int seq) throws IOException {
        for (int tries = 0; tries < 12; tries++) {
            int b; do { b = in.readUnsignedByte(); } while (b != 0xA5);
            byte[] h = new byte[10]; in.readFully(h);
            int len = (h[0] & 0xFF) | (h[1] & 0xFF) << 8;
            if (len > 1024) throw new IOException("frame");
            byte[] f = new byte[11 + len + 2];
            f[0] = (byte) 0xA5; System.arraycopy(h, 0, f, 1, 10); in.readFully(f, 11, len + 2);
            if (f[f.length - 1] != 0x15 || f[f.length - 2] != sum(f)) throw new IOException("checksum");
            if ((f[4] & 0xFF) != 0x15 || (f[5] & 0xFF) != seq || len < 14) continue;
            byte[] m = new byte[len - 14]; System.arraycopy(f, 25, m, 0, m.length);
            return m;
        }
        throw new IOException("no answer");
    }

    private static int[] registers(byte[] m, int count) throws IOException {
        int n = count * 2;
        if (m.length < 5 || (m[1] & 0x80) != 0) return null;        // the inverter does not know these registers
        if (m[1] != 3 || (m[2] & 0xFF) != n || m.length < n + 5) throw new IOException("answer");
        int crc = crc(m, n + 3);
        if ((byte) crc != m[n + 3] || (byte) (crc >> 8) != m[n + 4]) throw new IOException("crc");
        int[] r = new int[count];
        for (int i = 0; i < count; i++) r[i] = (m[3 + 2 * i] & 0xFF) << 8 | (m[4 + 2 * i] & 0xFF);
        return r;
    }

    private static byte sum(byte[] f) { int c = 0; for (int i = 1; i < f.length - 2; i++) c += f[i]; return (byte) c; }

    private static int crc(byte[] b, int n) {
        int c = 0xFFFF;
        for (int i = 0; i < n; i++) { c ^= b[i] & 0xFF; for (int k = 0; k < 8; k++) c = (c & 1) != 0 ? c >> 1 ^ 0xA001 : c >> 1; }
        return c;
    }
}
