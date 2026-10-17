package dev.totem.core.gametest.client;

public final class ManualPacketProbe {
    private static int sent;
    private ManualPacketProbe() { }
    public static void record() { sent++; }
    public static void reset() { sent = 0; }
    public static int sent() { return sent; }
}
