package nodomain.freeyourgadget.gadgetbridge.service.devices.samsung.gear;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import nodomain.freeyourgadget.gadgetbridge.service.btbr.AbstractBTBRDeviceSupport;

public class GearS3SapChannelTest {
    private static final int SDP = AbstractBTBRDeviceSupport.RFCOMM_CHANNEL_UNSPECIFIED;

    @Test
    public void startsOnThePinnedChannel() {
        final GearS3SapChannel channel = new GearS3SapChannel();

        assertFalse(channel.beforeConnect());
        assertEquals(GearS3SapChannel.PINNED_CHANNEL, channel.channel());
    }

    @Test
    public void staysPinnedWhileTheLinkReachesSap() {
        final GearS3SapChannel channel = new GearS3SapChannel();
        channel.beforeConnect();
        channel.onSocketConnected();
        channel.onSapRecord();

        assertFalse(channel.beforeConnect());
        assertEquals(GearS3SapChannel.PINNED_CHANNEL, channel.channel());
    }

    @Test
    public void fallsBackToSdpWhenChannelOneClosesBeforeSap() {
        // Debugging enabled: sdbd owns channel 1 and closes the socket without a SAP record.
        final GearS3SapChannel channel = new GearS3SapChannel();
        channel.beforeConnect();
        channel.onSocketConnected();

        assertTrue(channel.beforeConnect());
        assertEquals(SDP, channel.channel());
    }

    @Test
    public void keepsChannelOneWhenTheSocketNeverConnected() {
        // Watch out of range: the failure says nothing about the channel.
        final GearS3SapChannel channel = new GearS3SapChannel();
        channel.beforeConnect();

        assertFalse(channel.beforeConnect());
        assertEquals(GearS3SapChannel.PINNED_CHANNEL, channel.channel());
    }

    @Test
    public void staysOnSdpOnceItReachesSap() {
        final GearS3SapChannel channel = new GearS3SapChannel();
        channel.beforeConnect();
        channel.onSocketConnected();
        channel.beforeConnect();
        channel.onSocketConnected();
        channel.onSapRecord();

        assertFalse(channel.beforeConnect());
        assertEquals(SDP, channel.channel());
    }

    @Test
    public void returnsToChannelOneWhenSdpFails() {
        final GearS3SapChannel channel = new GearS3SapChannel();
        channel.beforeConnect();
        channel.onSocketConnected();
        channel.beforeConnect(); // now SDP; the SDP query fails, no socket

        assertTrue(channel.beforeConnect());
        assertEquals(GearS3SapChannel.PINNED_CHANNEL, channel.channel());
    }
}
