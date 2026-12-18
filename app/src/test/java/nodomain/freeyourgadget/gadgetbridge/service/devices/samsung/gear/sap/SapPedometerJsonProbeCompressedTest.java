package nodomain.freeyourgadget.gadgetbridge.service.devices.samsung.gear.sap;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.GZIPOutputStream;

import nodomain.freeyourgadget.gadgetbridge.devices.samsung.gear.GearS3ExerciseImporter;
import nodomain.freeyourgadget.gadgetbridge.model.ActivityKind;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import nodomain.freeyourgadget.gadgetbridge.test.GBTestApplication;

@RunWith(RobolectricTestRunner.class)
@Config(application = GBTestApplication.class)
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

    @Test
    public void parsesV501CompressedExerciseRecords() throws Exception {
        final String inner = "[{\"message_info\":[{\"action\":\"SYNC_DATA\"}]},"
                + "{\"com.samsung.shealth.exercise\":[{\"datauuid\":\"exercise-1\","
                + "\"start_time\":1765000000000,\"end_time\":1765003600000,"
                + "\"duration\":3600000,\"exercise_type\":1001,\"calorie\":210,"
                + "\"live_data\":\"[]\"}]}]";
        final String body = compressedBody(inner);
        final String outer = "{\"message\":\"REQUEST\",\"version\":5.01,\"sequence_num\":12,\"body\":\""
                + body + "\"}";

        final SapPedometerJsonProbe.Result result =
                SapPedometerJsonProbe.parse(outer.getBytes(StandardCharsets.UTF_8));
        final SapExerciseRecords.Result exercise = SapExerciseRecords.parse(result);

        assertEquals(0, exercise.malformedCount);
        assertEquals(1, exercise.records.size());
        final SapExerciseRecords.Record record = exercise.records.get(0);
        assertEquals("exercise-1", record.uuid);
        assertEquals(Long.valueOf(1001L), record.exerciseType);
        assertEquals(ActivityKind.WALKING.getCode(), GearS3ExerciseImporter.activityKind(record.exerciseType));
    }

    private static String compressedBody(final String inner) throws Exception {
        final ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(compressed)) {
            gzip.write(inner.getBytes(StandardCharsets.UTF_8));
        }
        return Base64.getEncoder().encodeToString(compressed.toByteArray());
    }
}
