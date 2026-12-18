package nodomain.freeyourgadget.gadgetbridge.devices.samsung.gear;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

import nodomain.freeyourgadget.gadgetbridge.devices.DeviceCoordinator;
import nodomain.freeyourgadget.gadgetbridge.devices.MockCoordinatorDependencies;
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice;

public class GearS3CoordinatorTest {
    @Rule
    public final MockCoordinatorDependencies coordinatorDependencies = new MockCoordinatorDependencies();

    private GearS3Coordinator coordinator;

    @Before
    public void setUp() {
        // The coordinator looks up its dependencies on construction, so build it after the rule.
        coordinator = new GearS3Coordinator();
    }

    @Test
    public void firstConnectionIsAllowedToEstablishTheRequiredBond() {
        // BONDING_STYLE_NONE aborts the system pairing request, so an unbonded Gear could never
        // complete initial setup. Lazy/connect-first pairing lets the secure SAP RFCOMM connect
        // create the BR/EDR bond and then continues with the SAP handshake on the same link.
        assertEquals(DeviceCoordinator.BONDING_STYLE_LAZY, coordinator.getBondingStyle());
        assertEquals(DeviceCoordinator.ConnectionType.BT_CLASSIC, coordinator.getConnectionType());
        assertNull(coordinator.getPairingActivity());
        assertFalse(coordinator.suggestUnbindBeforePair());
        assertTrue(coordinator.supportsDataFetching(org.mockito.Mockito.mock(GBDevice.class)));
    }

    @Test
    public void supportsUnicodeEmojiSoOnlyUnknownOnesAreReplaced() {
        // The watch font supports emoji up to ~Unicode 12. Gadgetbridge's generic text
        // transliteration would otherwise turn every emoji into ASCII (e.g. :-D, :+1:) before
        // GearS3DeviceSupport can replace just the unsupported newer ones.
        assertTrue(coordinator.supportsUnicodeEmojis(org.mockito.Mockito.mock(GBDevice.class)));
    }
}
