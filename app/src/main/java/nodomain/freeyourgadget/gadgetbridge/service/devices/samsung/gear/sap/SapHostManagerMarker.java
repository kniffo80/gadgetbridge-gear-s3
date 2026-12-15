package nodomain.freeyourgadget.gadgetbridge.service.devices.samsung.gear.sap;

import java.util.Arrays;

/** two-byte marker for one clear Host Manager message. */
public final class SapHostManagerMarker {
    public static final int SIZE = 2;
    private static final byte[] SINGLE_MESSAGE = new byte[]{0, 0};

    private SapHostManagerMarker() {
    }

    public static byte[] singleMessage() {
        return Arrays.copyOf(SINGLE_MESSAGE, SIZE);
    }

    /** True if a marker is present at offset and it is not the single-message marker. */
    public static boolean isMultipart(final byte[] bytes, final int offset) {
        return bytes != null && offset >= 0 && bytes.length - offset >= SIZE
                && (bytes[offset] != 0 || bytes[offset + 1] != 0);
    }

    /** The marker at offset as a big-endian number. */
    public static int read(final byte[] bytes, final int offset) {
        if (bytes == null || offset < 0 || bytes.length - offset < SIZE) {
            throw new IllegalArgumentException("Truncated Host Manager marker");
        }
        return ((bytes[offset] & 0xff) << 8) | (bytes[offset + 1] & 0xff);
    }

    public static int requireSingleMessage(final byte[] bytes, final int offset) {
        if (bytes == null || offset < 0 || bytes.length - offset < SIZE
                || bytes[offset] != 0 || bytes[offset + 1] != 0) {
            throw new IllegalArgumentException("Invalid Host Manager single-message marker");
        }
        return offset + SIZE;
    }
}
