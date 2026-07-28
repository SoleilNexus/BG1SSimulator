package com.capa.bg1ssimulator;

import java.util.Arrays;

public class FrameHelper {
    public static byte[] buildFrame(int cmd, byte[] payload) {
        int payloadLen = (payload == null) ? 0 : payload.length;
        int len = payloadLen + 3; // reserved(2) + 0xA2
        byte[] frame = new byte[6 + payloadLen + 1];
        frame[0] = (byte) 0xA0;
        frame[1] = (byte) len;
        frame[2] = 0x00;
        frame[3] = 0x00;
        frame[4] = (byte) 0xA2;
        frame[5] = (byte) cmd;
        if (payload != null) {
            System.arraycopy(payload, 0, frame, 6, payloadLen);
        }
        byte checksum = 0;
        for (int i = 0; i < frame.length - 1; i++) {
            checksum ^= frame[i];
        }
        frame[frame.length - 1] = checksum;
        return frame;
    }

    public static class ParsedFrame {
        public int cmd;
        public byte[] payload;
    }

    public static ParsedFrame parseFrame(byte[] data) {
        if (data == null || data.length < 6) return null;
        if (data[0] != (byte) 0xA0) return null;
        int len = data[1] & 0xFF;
        if (data.length < 6 + len) return null;
        byte checksum = 0;
        for (int i = 0; i <= 5 + len; i++) {
            checksum ^= data[i];
        }
        if (checksum != 0) return null;
        ParsedFrame frame = new ParsedFrame();
        frame.cmd = data[5] & 0xFF;
        int payloadLen = len - 3;
        frame.payload = new byte[payloadLen];
        System.arraycopy(data, 6, frame.payload, 0, payloadLen);
        return frame;
    }
}