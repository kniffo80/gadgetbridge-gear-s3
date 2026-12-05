package nodomain.freeyourgadget.gadgetbridge.devices.samsung.gear;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import nodomain.freeyourgadget.gadgetbridge.entities.GearS3ActivitySample;
import nodomain.freeyourgadget.gadgetbridge.model.ActivityKind;
import nodomain.freeyourgadget.gadgetbridge.service.devices.samsung.gear.sap.SapPedometerJsonProbe;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class GearS3SleepImporterTest {
    @Test
    public void expandsSleepStagesIntoMinuteSamples() throws Exception {
        final JSONArray body = new JSONArray().put(new JSONObject()
                .put("com.samsung.health.sleep_stage", new JSONArray()
                        .put(new JSONObject().put("datauuid", "sleep-1")
                                .put("start_time", 60_000L).put("end_time", 180_000L).put("stage", 40003))));
        final String outer = new JSONObject().put("message", "REQUEST")
                .put("body", body.toString()).toString();
        final SapPedometerJsonProbe.Result parsed =
                SapPedometerJsonProbe.parse(outer.getBytes(StandardCharsets.UTF_8));
        final SapPedometerJsonProbe.SleepStageRecords sleep =
                SapPedometerJsonProbe.parseSleepStageRecords(parsed);

        final List<GearS3ActivitySample> samples = GearS3SleepImporter.toSamples(sleep.getRecords());

        assertEquals(2, samples.size());
        assertEquals(60, samples.get(0).getTimestamp());
        assertEquals(120, samples.get(1).getTimestamp());
        assertEquals(ActivityKind.DEEP_SLEEP.getCode(), samples.get(0).getRawKind());
        assertTrue(samples.get(0).getDatauuid().startsWith("sleep-1:"));
    }
}
