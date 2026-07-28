package com.capa.bg1ssimulator;

import java.util.UUID;

public class BleUuid {
    public static final UUID SERVICE_BG1S = UUID.fromString("636f6d2e-6a69-7561-6e2e-424756343300");
    public static final UUID CHAR_TX = UUID.fromString("7265632e-6a69-7561-6e2e-424756343300");
    public static final UUID CHAR_RX = UUID.fromString("7365642e-6a69-7561-6e2e-424756343300");

    // 設備資訊服務 (標準 0x180A)
    public static final UUID SERVICE_DEVINFO = UUID.fromString("0000180a-0000-1000-8000-00805f9b34fb");
    public static final UUID CHAR_MODEL = UUID.fromString("00002a24-0000-1000-8000-00805f9b34fb");
    public static final UUID CHAR_SERIAL = UUID.fromString("00002a25-0000-1000-8000-00805f9b34fb");
    public static final UUID CHAR_FW_REV = UUID.fromString("00002a26-0000-1000-8000-00805f9b34fb");
    public static final UUID CHAR_HW_REV = UUID.fromString("00002a27-0000-1000-8000-00805f9b34fb");
    public static final UUID CHAR_MANUF = UUID.fromString("00002a29-0000-1000-8000-00805f9b34fb");

    // Client Characteristic Configuration Descriptor
    public static final UUID CLIENT_CONFIG = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
}