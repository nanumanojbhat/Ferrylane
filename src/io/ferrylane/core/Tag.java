package io.ferrylane.core;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class Tag {
    private static final byte[] OK = {(byte) 0x90, 0};
    private static final byte[] NOT_FOUND = {0x6A, (byte) 0x82};
    private static final byte[] AID = {(byte) 0xD2, 0x76, 0, 0, (byte) 0x85, 1, 1};
    private static final byte[] CC = {0, 15, 0x20, 0, (byte) 0xFF, 0, (byte) 0xFF, 4, 6,
            (byte) 0xE1, 4, 4, 0, 0, (byte) 0xFF};

    private byte[] selected;
    private byte[] ndef = new byte[2];

    public void reset() { selected = null; }

    public byte[] process(byte[] apdu, String url) {
        if (url == null || apdu == null || apdu.length < 4) return NOT_FOUND;
        int ins = apdu[1] & 255, p1 = apdu[2] & 255, p2 = apdu[3] & 255;
        if (ins == 0xA4) {
            if (p1 == 4 && apdu.length >= 12 && Arrays.equals(Arrays.copyOfRange(apdu, 5, 12), AID)) {
                selected = null;
                ndef = encode(url);
                return OK;
            }
            if (p1 == 0 && apdu.length >= 7) {
                int id = ((apdu[5] & 255) << 8) | (apdu[6] & 255);
                if (id == 0xE103) { selected = CC; return OK; }
                if (id == 0xE104) { selected = ndef; return OK; }
            }
            return NOT_FOUND;
        }
        if (ins == 0xB0 && selected != null && apdu.length >= 5) {
            int offset = (p1 << 8) | p2;
            int le = apdu[4] & 255;
            if (le == 0) le = 256;
            if (offset > selected.length) return NOT_FOUND;
            int n = Math.min(le, selected.length - offset);
            byte[] r = Arrays.copyOfRange(selected, offset, offset + n + 2);
            r[n] = (byte) 0x90;
            r[n + 1] = 0;
            return r;
        }
        return NOT_FOUND;
    }

    static byte[] encode(String url) {
        byte[] uri = url.getBytes(StandardCharsets.UTF_8);
        int payload = uri.length + 1;
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int len = 4 + payload;
        b.write(len >> 8);
        b.write(len);
        b.write(0xD1);
        b.write(1);
        b.write(payload);
        b.write('U');
        b.write(0);
        b.write(uri, 0, uri.length);
        return b.toByteArray();
    }
}
