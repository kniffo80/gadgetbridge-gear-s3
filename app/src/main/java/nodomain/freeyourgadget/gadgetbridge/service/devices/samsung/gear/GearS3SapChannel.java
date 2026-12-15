package nodomain.freeyourgadget.gadgetbridge.service.devices.samsung.gear;

import nodomain.freeyourgadget.gadgetbridge.service.btbr.AbstractBTBRDeviceSupport;

/**
 * Picks the RFCOMM channel for the SAP link.
 *
 * <p>The watch normally has SAP on channel 1, and connecting there directly skips an SDP query
 * that its stack often fails right after a reconnect. BlueZ on the watch hands out channels in
 * registration order, though. With debugging enabled, {@code sdbd} registers its own RFCOMM
 * service first after a reboot and takes channel 1. A connection there is closed at once,
 * before any SAP record. When that happens, the next attempt resolves SAP via SDP. If an SDP
 * attempt does not reach SAP either, the next one goes back to channel 1.
 */
final class GearS3SapChannel {
    static final int PINNED_CHANNEL = 1;

    private boolean useSdp;
    private boolean attempted;
    private boolean socketConnected;
    private boolean sapReached;

    /** The channel to connect to, or {@code RFCOMM_CHANNEL_UNSPECIFIED} for SDP. */
    synchronized int channel() {
        return useSdp ? AbstractBTBRDeviceSupport.RFCOMM_CHANNEL_UNSPECIFIED : PINNED_CHANNEL;
    }

    /**
     * Starts a connection attempt and judges the previous one.
     *
     * @return true if the channel changed
     */
    synchronized boolean beforeConnect() {
        boolean changed = false;
        if (attempted && !sapReached) {
            if (useSdp) {
                useSdp = false;
                changed = true;
            } else if (socketConnected) {
                // Channel 1 accepted the socket but did not speak SAP: another service has it.
                useSdp = true;
                changed = true;
            }
            // A pinned attempt that never connected (watch out of range) says nothing about
            // the channel; keep it.
        }
        attempted = true;
        socketConnected = false;
        sapReached = false;
        return changed;
    }

    /** The RFCOMM socket of the current attempt is connected. */
    synchronized void onSocketConnected() {
        socketConnected = true;
    }

    /** The current attempt received a SAP record, so it reached the right service. */
    synchronized void onSapRecord() {
        sapReached = true;
    }
}
