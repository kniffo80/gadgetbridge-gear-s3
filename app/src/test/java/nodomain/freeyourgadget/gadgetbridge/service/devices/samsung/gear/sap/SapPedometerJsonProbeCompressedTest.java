package nodomain.freeyourgadget.gadgetbridge.service.devices.samsung.gear.sap;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.GZIPOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class SapPedometerJsonProbeCompressedTest {
    @Test
    public void parsesV501Base64GzipCommonSyncBody() throws Exception {
        final String inner = "[{\"message_info\":[{\"action\":\"SYNC_DATA\"}]},"
                + "{\"com.samsung.shealth.sleep\":[{\"datauuid\":\"sleep-1\"}]}]";
        final ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(compressed)) {
            gzip.write(inner.getBytes(StandardCharsets.UTF_8));
        }
        final String body = Base64.getEncoder().encodeToString(compressed.toByteArray());
        final String outer = "{\"message\":\"REQUEST\",\"version\":5.01,\"sequence_num\":12,\"body\":\""
                + body + "\"}";

        final SapPedometerJsonProbe.Result result =
                SapPedometerJsonProbe.parse(outer.getBytes(StandardCharsets.UTF_8));
        final SapPedometerJsonProbe.CommonSync sync = SapPedometerJsonProbe.inspectCommonSync(result);

        assertNotNull(sync);
        assertEquals("SYNC_DATA", sync.getAction());
        assertTrue(SapPedometerJsonProbe.describeTables(result)
                .contains("com.samsung.shealth.sleep"));
    }
}
