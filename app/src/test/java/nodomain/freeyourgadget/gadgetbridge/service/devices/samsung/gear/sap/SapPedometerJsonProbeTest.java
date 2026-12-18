package nodomain.freeyourgadget.gadgetbridge.service.devices.samsung.gear.sap;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import nodomain.freeyourgadget.gadgetbridge.test.GBTestApplication;

// Robolectric: CommonSync bodies are base64(gzip) via android.util.Base64.
@RunWith(RobolectricTestRunner.class)
@Config(application = GBTestApplication.class)
public class SapPedometerJsonProbeTest {
    @Test
    public void decodesUtf8AndIdentifiesGearSyncCommand() {
        final SapPedometerJsonProbe.Result result = SapPedometerJsonProbe.parse(("{\"requestMessage\":\"Gear_Sync_Cmd\",\"device\":\"Gear S\",\"version\":3.01,\"requestCode\":7} ").getBytes(StandardCharsets.UTF_8));
        assertTrue(result.isValid());
        assertEquals("Gear_Sync_Cmd", result.getRequestMessage());
        assertEquals("Gear S", result.getDevice());
        assertEquals(3.01d, ((Number) result.getVersion()).doubleValue(), 0.0d);
        assertEquals(7, ((Number) result.getRequestCode()).intValue());
    }

    @Test
    public void parsesHealthResponseAndEveryPedometerFieldPresence() {
        final String json = "{\"responseMessage\":\"Gear_SHealth_Sync\",\"responseCode\":8,\"version\":3.01,\"device\":\"Gear S\",\"LastReceiveTime\":9,\"LastSendTime\":10,\"pedometerResults\":{\"SPedoResult\":[{\"mtimeCreated\":1,\"mWalkStepCount\":2,\"mRunStepCount\":3,\"mTotalStepCount\":4,\"mDistance\":5.5,\"mCalory\":6.5,\"mSpeed\":7.5,\"mHealthyStep\":8,\"mActiveTime\":9,\"devicePKId\":\"pk\",\"mCRUD\":10,\"mUpStep\":11,\"mDownStep\":12,\"mVersionCode\":13}]}}";
        final SapPedometerJsonProbe.Result result = SapPedometerJsonProbe.parse(json.getBytes(StandardCharsets.UTF_8));
        assertTrue(result.isValid());
        assertEquals("Gear_SHealth_Sync", result.getResponseMessage());
        assertEquals(1, result.getRecords().size());
        for (SapPedometerJsonProbe.Field field : result.getRecords().get(0).getFields().values()) assertTrue(field.isPresent());
        assertEquals(4, ((Number) result.getRecords().get(0).getFields().get("mTotalStepCount").getValue()).intValue());
    }

    @Test
    public void malformedJsonIsIgnoredAsProbeInput() {
        final SapPedometerJsonProbe.Result result = SapPedometerJsonProbe.parse(new byte[]{(byte) 0xc3, 0x28});
        assertFalse(result.isValid());
        assertTrue(result.getError().contains("UTF-8"));
    }

    @Test
    public void malformedPedometerListDoesNotThrow() {
        final SapPedometerJsonProbe.Result result = SapPedometerJsonProbe.parse("{\"responseMessage\":\"Gear_SHealth_Sync\",\"pedometerResults\":{\"SPedoResult\":{}}}".getBytes(StandardCharsets.UTF_8));
        assertFalse(result.isValid());
    }

    @Test
    public void inspectsV451CommonSyncAndBuildsExactSuccessEnvelope() throws org.json.JSONException {
        final String body = "{\"SYNC_REQUEST\":[{\"device_info\":[{\"device\":\"Gear S3\",\"version\":4.51}]},{\"message_info\":[{\"action\":\"SYNC_DATA\",\"start_time\":1,\"end_time\":2,\"last_sync_time\":0,\"is_last_chunk\":true}]}]}";
        final String outer = "{\"message\":\"REQUEST\",\"sender\":\"com.samsung.tizengear.app.shealth.wearable.syncmanager\",\"receiver\":\"com.samsung.android.app.shealth.wearable.syncmanager\",\"version\":4.51,\"device\":10038,\"sequence_num\":8,\"type\":\"DATA\",\"body\":" + org.json.JSONObject.quote(body) + "}";
        final SapPedometerJsonProbe.Result result = SapPedometerJsonProbe.parse(outer.getBytes(StandardCharsets.UTF_8));
        final SapPedometerJsonProbe.CommonSync sync = SapPedometerJsonProbe.inspectCommonSync(result);
        assertTrue(result.isValid());
        assertEquals("SYNC_DATA", sync.getAction());
        assertEquals(2, sync.getRequestCount());
        assertEquals(8, ((Number) sync.getSequence()).intValue());
        assertEquals(1, ((Number) sync.getStartTime()).intValue());

        final String response = new String(SapPedometerJsonProbe.commonSyncSuccessResponse(8), StandardCharsets.UTF_8);
        final org.json.JSONObject responseObject = new org.json.JSONObject(response);
        assertEquals("RESPONSE", responseObject.getString("message"));
        assertEquals(8, responseObject.getInt("sequence_num"));
        assertEquals("DATA", responseObject.getString("type"));
        final org.json.JSONArray responseArray = new org.json.JSONArray(body(responseObject));
        assertEquals("SYNC_DATA", responseArray.getJSONObject(1).getJSONArray("message_info").getJSONObject(0).getString("action"));
        assertEquals("SUCCESS", responseArray.getJSONObject(1).getJSONArray("message_info").getJSONObject(0).getString("result"));
    }

    @Test
    public void commonSyncReadsDeviceInfoLikeSamsungHealth() throws org.json.JSONException {
        // Samsung Health's WearableSyncHandler takes the chunk window and last_sync_time from device_info.
        final JSONArray body = new JSONArray()
                .put(new JSONObject().put("device_info", new JSONArray().put(new JSONObject()
                        .put("device", "Gear S3").put("last_sync_time", 1765280000000L)
                        .put("start_time", 5L).put("end_time", 6L).put("is_last_chunk", false))))
                .put(new JSONObject().put("message_info", new JSONArray().put(new JSONObject()
                        .put("action", "SYNC_DATA"))));
        final SapPedometerJsonProbe.CommonSync sync = SapPedometerJsonProbe.inspectCommonSync(
                SapPedometerJsonProbe.parse(watchMessage("REQUEST", body.toString(), 9)));
        assertEquals("SYNC_DATA", sync.getAction());
        assertEquals(1765280000000L, ((Number) sync.getLastSyncTime()).longValue());
        assertEquals(5L, ((Number) sync.getStartTime()).longValue());
        assertEquals(Boolean.FALSE, sync.getLastChunk());
    }

    @Test
    public void recognisesTheWatchAnswerToRequestData() throws org.json.JSONException {
        final JSONArray body = new JSONArray()
                .put(new JSONObject().put("device_info", new JSONArray().put(new JSONObject().put("device", "Gear S3"))))
                .put(new JSONObject().put("message_info", new JSONArray().put(new JSONObject()
                        .put("action", "REQUEST_DATA").put("result", "SUCCESS"))));
        final SapPedometerJsonProbe.CommonSyncResponse direct = SapPedometerJsonProbe.inspectCommonSyncResponse(
                SapPedometerJsonProbe.parse(watchMessage("RESPONSE", body.toString(), 11)));
        assertEquals("REQUEST_DATA", direct.getAction());
        assertTrue(direct.isSuccess());
        assertEquals(11, ((Number) direct.getSequence()).intValue());

        final String wrapped = new JSONObject().put("SYNC_RESPONSE", new JSONArray()
                .put(new JSONObject().put("message_info", new JSONArray().put(new JSONObject()
                        .put("action", "REQUEST_DATA").put("result", "OOBE_ERROR"))))).toString();
        final SapPedometerJsonProbe.CommonSyncResponse refused = SapPedometerJsonProbe.inspectCommonSyncResponse(
                SapPedometerJsonProbe.parse(watchMessage("RESPONSE", wrapped, 12)));
        assertEquals("OOBE_ERROR", refused.getResult());
        assertFalse(refused.isSuccess());

        // A watch REQUEST is CommonSync data, not an answer.
        assertEquals(null, SapPedometerJsonProbe.inspectCommonSyncResponse(
                SapPedometerJsonProbe.parse(watchMessage("REQUEST", body.toString(), 13))));
    }

    @Test
    public void hostMessagesEchoTheWatchLastSyncTime() throws org.json.JSONException {
        final JSONObject request = new JSONObject(new String(
                SapPedometerJsonProbe.hostCommonSyncRequest(3, 1765280000000L), StandardCharsets.UTF_8));
        assertEquals(1765280000000L, new JSONArray(body(request)).getJSONObject(0)
                .getJSONArray("device_info").getJSONObject(0).getLong("last_sync_time"));
        final JSONObject ack = new JSONObject(new String(
                SapPedometerJsonProbe.commonSyncSuccessResponse(4, "SYNC_DATA", 1765280000000L), StandardCharsets.UTF_8));
        assertEquals(1765280000000L, new JSONArray(body(ack)).getJSONObject(0)
                .getJSONArray("device_info").getJSONObject(0).getLong("last_sync_time"));
    }

    @Test
    public void commonSyncBodiesAreCompressedLikeTheWatchSendsThem() throws org.json.JSONException {
        // The capability response announces gzip message compression; the watch only reads
        // base64(gzip(JSON)) bodies, as Samsung Health sends them.
        final JSONObject request = new JSONObject(new String(
                SapPedometerJsonProbe.hostCommonSyncRequest(3, 0L), StandardCharsets.UTF_8));
        final JSONObject ack = new JSONObject(new String(
                SapPedometerJsonProbe.commonSyncSuccessResponse(4, "SYNC_DATA"), StandardCharsets.UTF_8));
        for (final JSONObject message : new JSONObject[]{request, ack}) {
            final String raw = message.getString("body");
            assertTrue(raw, raw.startsWith("H4sI"));
            assertFalse(raw.contains("\n"));
            assertEquals('[', SapPedometerJsonProbe.decodeCompressedBody(raw).charAt(0));
        }
    }

    @Test
    public void ackMirrorsTheEnvelopeOfTheWatchRequest() throws org.json.JSONException {
        final JSONArray body = new JSONArray()
                .put(new JSONObject().put("device_info", new JSONArray().put(new JSONObject().put("is_last_chunk", false))))
                .put(new JSONObject().put("message_info", new JSONArray().put(new JSONObject().put("action", "SYNC_DATA"))));
        final byte[] watch = new JSONObject().put("message", "REQUEST")
                .put("sender", "com.samsung.tizengear.app.shealth.wearable.syncmanager")
                .put("receiver", "com.samsung.android.app.shealth.wearable.syncmanager")
                .put("version", 5.01).put("device", "10042").put("sequence_num", 77)
                .put("type", "DATA").put("body", SapPedometerJsonProbe.encodeCompressedBody(body.toString()))
                .toString().getBytes(StandardCharsets.UTF_8);
        final SapPedometerJsonProbe.Result request = SapPedometerJsonProbe.parse(watch);
        assertTrue(SapPedometerJsonProbe.hasCompressedBody(request));
        assertEquals(Boolean.FALSE, SapPedometerJsonProbe.inspectCommonSync(request).getLastChunk());

        final JSONObject ack = new JSONObject(new String(SapPedometerJsonProbe.commonSyncSuccessResponse(
                request, "SYNC_DATA", 1765280000000L), StandardCharsets.UTF_8));
        assertEquals("RESPONSE", ack.getString("message"));
        assertEquals("com.samsung.android.app.shealth.wearable.syncmanager", ack.getString("sender"));
        assertEquals("com.samsung.tizengear.app.shealth.wearable.syncmanager", ack.getString("receiver"));
        assertEquals(5.01d, ack.getDouble("version"), 0.0d);
        assertEquals("10042", ack.getString("device"));
        assertEquals(77, ack.getInt("sequence_num"));
        assertEquals("DATA", ack.getString("type"));
        final JSONObject info = new JSONArray(body(ack)).getJSONObject(1)
                .getJSONArray("message_info").getJSONObject(0);
        assertEquals("SYNC_DATA", info.getString("action"));
        assertEquals("SUCCESS", info.getString("result"));

        final JSONObject host = new JSONObject(new String(SapPedometerJsonProbe.hostCommonSyncRequest(
                9, 0L, 5.01d, "10042"), StandardCharsets.UTF_8));
        assertEquals(5.01d, host.getDouble("version"), 0.0d);
        assertEquals("10042", host.getString("device"));
        assertFalse(new JSONArray(body(host)).getJSONObject(1).getJSONArray("message_info")
                .getJSONObject(0).has("result"));
    }

    private static String body(final JSONObject message) throws org.json.JSONException {
        return SapPedometerJsonProbe.decodeCompressedBody(message.getString("body"));
    }

    private static byte[] watchMessage(final String message, final String body, final int sequence)
            throws org.json.JSONException {
        return new JSONObject().put("message", message)
                .put("sender", "com.samsung.tizengear.app.shealth.wearable.syncmanager")
                .put("receiver", "com.samsung.android.app.shealth.wearable.syncmanager")
                .put("version", 4.51).put("device", "10038").put("sequence_num", sequence)
                .put("type", "DATA").put("body", body).toString().getBytes(StandardCharsets.UTF_8);
    }

    @Test
    public void parsesSleepStageTableFromCommonSync() throws org.json.JSONException {
        final JSONArray body = new JSONArray()
                .put(new JSONObject().put("com.samsung.health.sleep_stage", new JSONArray()
                        .put(new JSONObject().put("datauuid", "sleep-1")
                                .put("start_time", 1000L).put("end_time", 61000L).put("stage", 40002))
                        .put(new JSONObject().put("datauuid", "sleep-2")
                                .put("start_time", 61000L).put("end_time", 121000L).put("stage", 40003))
                        .put(new JSONObject().put("datauuid", "invalid")
                                .put("start_time", 121000L).put("end_time", 181000L).put("stage", 12345))));
        final String outer = new JSONObject()
                .put("message", "REQUEST")
                .put("body", body.toString())
                .toString();

        final SapPedometerJsonProbe.Result parsed = SapPedometerJsonProbe.parse(outer.getBytes(StandardCharsets.UTF_8));
        final SapPedometerJsonProbe.SleepStageRecords sleep = SapPedometerJsonProbe.parseSleepStageRecords(parsed);
        assertEquals(2, sleep.getRecords().size());
        assertEquals(1, sleep.getMalformedCount());
        assertEquals(0, sleep.getDuplicateCount());
        assertEquals(40002, sleep.getRecords().get(0).getStage());
        assertEquals(40003, sleep.getRecords().get(1).getStage());
        assertTrue(SapPedometerJsonProbe.describeTables(parsed).contains("com.samsung.health.sleep_stage"));
    }

    @Test
    public void parsesGearSleepSessionAndSleepStatusTimeline() throws org.json.JSONException {
        final JSONArray body = new JSONArray()
                .put(new JSONObject().put("com.samsung.shealth.sleep", new JSONArray()
                        .put(new JSONObject().put("datauuid", "sleep-1")
                                .put("start_time", 1_000_000L).put("end_time", 1_600_000L))))
                .put(new JSONObject().put("com.samsung.shealth.sleep_data", new JSONArray()
                        .put(new JSONObject().put("datauuid", "sleep-data-1")
                                .put("sleep_uuid", "sleep-1").put("start_time", 1_000_000L)
                                .put("sleep_status", "[{\"status\":1,\"start_time\":1000000},"
                                        + "{\"status\":3,\"start_time\":1300000}]"))));
        final String outer = new JSONObject().put("message", "REQUEST")
                .put("body", body.toString()).toString();

        final SapPedometerJsonProbe.SleepStageRecords sleep = SapPedometerJsonProbe.parseSleepStageRecords(
                SapPedometerJsonProbe.parse(outer.getBytes(StandardCharsets.UTF_8)));

        assertEquals(2, sleep.getRecords().size());
        assertEquals(40002, sleep.getRecords().get(0).getStage());
        assertEquals(1_000_000L, sleep.getRecords().get(0).getStartTimeMs());
        assertEquals(1_300_000L, sleep.getRecords().get(0).getEndTimeMs());
        assertEquals(40004, sleep.getRecords().get(1).getStage());
        assertEquals(1_600_000L, sleep.getRecords().get(1).getEndTimeMs());
    }

    @Test
    public void keepsANightWithoutTimelineNextToANightWithOne() throws org.json.JSONException {
        final JSONArray body = new JSONArray()
                .put(new JSONObject().put("com.samsung.shealth.sleep", new JSONArray()
                        .put(new JSONObject().put("datauuid", "night-with-stages").put("has_sleep_data", 1)
                                .put("start_time", 1_000_000L).put("end_time", 1_600_000L))
                        .put(new JSONObject().put("datauuid", "night-without-stages").put("has_sleep_data", 1)
                                .put("start_time", 5_000_000L).put("end_time", 5_600_000L))
                        .put(new JSONObject().put("datauuid", "night-without-data").put("has_sleep_data", 0)
                                .put("start_time", 9_000_000L).put("end_time", 9_600_000L))))
                .put(new JSONObject().put("com.samsung.shealth.sleep_data", new JSONArray()
                        .put(new JSONObject().put("datauuid", "data-1")
                                .put("sleep_uuid", "night-with-stages").put("start_time", 1_000_000L)
                                .put("sleep_status", "[{\"status\":90,\"start_time\":1000000}]"))
                        .put(new JSONObject().put("datauuid", "data-2")
                                .put("sleep_uuid", "night-without-stages").put("start_time", 5_000_000L)
                                .put("sleep_status", "[]"))));
        final String outer = new JSONObject().put("message", "REQUEST")
                .put("body", body.toString()).toString();

        final SapPedometerJsonProbe.SleepStageRecords sleep = SapPedometerJsonProbe.parseSleepStageRecords(
                SapPedometerJsonProbe.parse(outer.getBytes(StandardCharsets.UTF_8)));

        assertEquals(3, sleep.getRecords().size());
        assertEquals("data-1:1000000", sleep.getRecords().get(0).getDatauuid());
        assertEquals("sleep_session:night-without-stages", sleep.getRecords().get(1).getDatauuid());
        assertEquals(5_000_000L, sleep.getRecords().get(1).getStartTimeMs());
        assertEquals(5_600_000L, sleep.getRecords().get(1).getEndTimeMs());
        assertEquals(40002, sleep.getRecords().get(1).getStage());
        assertEquals("sleep_session:night-without-data", sleep.getRecords().get(2).getDatauuid());
    }

    @Test
    public void leavesASessionToTheChunkThatCarriesItsTimeline() throws org.json.JSONException {
        final JSONArray body = new JSONArray()
                .put(new JSONObject().put("com.samsung.shealth.sleep", new JSONArray()
                        .put(new JSONObject().put("datauuid", "night").put("has_sleep_data", 1)
                                .put("start_time", 1_000_000L).put("end_time", 1_600_000L))));
        final String outer = new JSONObject().put("message", "REQUEST")
                .put("body", body.toString()).toString();

        final SapPedometerJsonProbe.SleepStageRecords sleep = SapPedometerJsonProbe.parseSleepStageRecords(
                SapPedometerJsonProbe.parse(outer.getBytes(StandardCharsets.UTF_8)));

        assertTrue(sleep.getRecords().isEmpty());
    }

    @Test
    public void mapsGearMotionSleepStatusToSamsungBands() throws org.json.JSONException {
        // Samsung Health: >= 95 motionless (deep), >= 65 light, below that restless (REM).
        final JSONArray body = new JSONArray()
                .put(new JSONObject().put("com.samsung.shealth.sleep", new JSONArray()
                        .put(new JSONObject().put("datauuid", "sleep-1")
                                .put("start_time", 1_000_000L).put("end_time", 1_800_000L))))
                .put(new JSONObject().put("com.samsung.shealth.sleep_data", new JSONArray()
                        .put(new JSONObject().put("datauuid", "sleep-data-1")
                                .put("sleep_uuid", "sleep-1").put("start_time", 1_000_000L)
                                .put("sleep_status", "[{\"status\":0,\"start_time\":1000000},"
                                        + "{\"status\":64.9,\"start_time\":1100000},"
                                        + "{\"status\":65,\"start_time\":1200000},"
                                        + "{\"status\":80,\"start_time\":1300000},"
                                        + "{\"status\":94.9,\"start_time\":1400000},"
                                        + "{\"status\":95,\"start_time\":1500000},"
                                        + "{\"status\":100,\"start_time\":1600000}]"))));
        final String outer = new JSONObject().put("message", "REQUEST")
                .put("body", body.toString()).toString();

        final SapPedometerJsonProbe.SleepStageRecords sleep = SapPedometerJsonProbe.parseSleepStageRecords(
                SapPedometerJsonProbe.parse(outer.getBytes(StandardCharsets.UTF_8)));

        assertEquals(7, sleep.getRecords().size());
        assertEquals(40004, sleep.getRecords().get(0).getStage());
        assertEquals(40004, sleep.getRecords().get(1).getStage());
        assertEquals(40002, sleep.getRecords().get(2).getStage());
        assertEquals(40002, sleep.getRecords().get(3).getStage());
        assertEquals(40002, sleep.getRecords().get(4).getStage());
        assertEquals(40003, sleep.getRecords().get(5).getStage());
        assertEquals(40003, sleep.getRecords().get(6).getStage());
        assertEquals(1_800_000L, sleep.getRecords().get(6).getEndTimeMs());
    }

    @Test
    public void buildsHostInitiatedCommonSyncRequest() throws org.json.JSONException {
        final JSONObject request = new JSONObject(new String(
                SapPedometerJsonProbe.hostCommonSyncRequest(7L, 0L), StandardCharsets.UTF_8));
        assertEquals("REQUEST", request.getString("message"));
        assertEquals(5.01d, request.getDouble("version"), 0.00001d);
        final JSONArray body = new JSONArray(body(request));
        assertEquals("Gadgetbridge",
                body.getJSONObject(0).getJSONArray("device_info").getJSONObject(0).getString("device"));
        assertEquals("REQUEST_DATA",
                body.getJSONObject(1).getJSONArray("message_info").getJSONObject(0).getString("action"));
    }

    @Test
    public void buildsRequestDataWithTheSameDirectArrayBodyAndSequence() throws org.json.JSONException {
        final String response = new String(SapPedometerJsonProbe.commonSyncSuccessResponse(21, "REQUEST_DATA"), StandardCharsets.UTF_8);
        final org.json.JSONObject responseObject = new org.json.JSONObject(response);
        assertEquals("RESPONSE", responseObject.getString("message"));
        assertEquals(21, responseObject.getInt("sequence_num"));
        assertEquals("DATA", responseObject.getString("type"));

        final String body = body(responseObject);
        final org.json.JSONArray responseArray = new org.json.JSONArray(body);
        assertEquals(2, responseArray.length());
        assertEquals("REQUEST_DATA", responseArray.getJSONObject(1).getJSONArray("message_info")
                .getJSONObject(0).getString("action"));
        assertEquals("SUCCESS", responseArray.getJSONObject(1).getJSONArray("message_info")
                .getJSONObject(0).getString("result"));
        assertFalse(body.trim().startsWith("{"));
        assertFalse(body.contains("SYNC_RESPONSE"));
    }

    @Test
    public void mixedV451HealthTablesKeepFunctionalSelectionAndNumericValues() throws org.json.JSONException {
        final JSONObject firstStep = new JSONObject()
                .put("datauuid", "step-001")
                .put("start_time", 1000L)
                .put("end_time", 2000L)
                .put("count", 12)
                .put("walk_step", 9)
                .put("run_step", 3)
                .put("distance", 4.5)
                .put("calorie", 1.25)
                .put("duration", 1000)
                .put("speed", 2.5)
                .put("update_time", 2100L)
                .put("create_time", 900L);
        final JSONObject secondStep = new JSONObject()
                .put("datauuid", "step-002")
                .put("start_time", 3000L)
                .put("end_time", 4000L)
                .put("count", 8);
        final JSONArray body = new JSONArray()
                .put(new JSONObject().put("com.samsung.shealth.tracker.pedometer_step_count",
                        new JSONArray().put(firstStep).put(secondStep)))
                .put(new JSONObject().put("com.samsung.shealth.tracker.heart_rate",
                        new JSONArray().put(new JSONObject().put("heart_rate", 70))))
                .put(new JSONObject().put("sleep_data",
                        new JSONArray().put(new JSONObject().put("sleep_status", "compressed"))));
        final String outer = new JSONObject()
                .put("message", "REQUEST")
                .put("body", body.toString())
                .toString();

        final SapPedometerJsonProbe.Result parsed = SapPedometerJsonProbe.parse(outer.getBytes(StandardCharsets.UTF_8));
        // Master removed the verbose table-summary API. Assert the surviving functional
        // mixed-table selection and original numeric values instead of restoring that dump.
        final SapPedometerJsonProbe.PedometerStepRecords steps = SapPedometerJsonProbe.parsePedometerStepRecords(parsed);
        assertEquals(1, steps.getRecords().size());
        assertEquals(1, steps.getMalformedCount());
        assertEquals(0, steps.getDuplicateCount());
        assertEquals("step-001", steps.getRecords().get(0).getDatauuid());
        assertEquals(1000L, steps.getRecords().get(0).getStartTimeMs());
        assertEquals(2000L, steps.getRecords().get(0).getEndTimeMs());
        assertEquals(12, steps.getRecords().get(0).getCount());
        assertEquals(4.5f, steps.getRecords().get(0).getDistance(), 0);
        final SapPedometerJsonProbe.HeartRateRecords heart = SapPedometerJsonProbe.parseHeartRateRecords(parsed);
        assertTrue(heart.getRecords().isEmpty());
        assertEquals(1, heart.getMalformedCount());
    }

    @Test
    public void parsesMinuteStepIntervalsAndSuppressesRepeatedUuidRows() throws org.json.JSONException {
        final JSONObject row = new JSONObject()
                .put("datauuid", "same-row")
                .put("start_time", 1790176980000L)
                .put("end_time", 1790177039999L)
                .put("count", 13)
                .put("walk_step", 13)
                .put("run_step", 0)
                .put("distance", 9.09)
                .put("calorie", 0.4)
                .put("duration", 8844)
                .put("speed", 1.027777777777778);
        final JSONArray body = new JSONArray()
                .put(new JSONObject().put("com.samsung.shealth.tracker.pedometer_step_count",
                        new JSONArray().put(row).put(new JSONObject(row.toString()))))
                .put(new JSONObject().put("message_info", new JSONArray()));
        final JSONObject outer = new JSONObject()
                .put("message", "REQUEST")
                .put("body", body.toString());

        final SapPedometerJsonProbe.PedometerStepRecords parsed = SapPedometerJsonProbe.parsePedometerStepRecords(
                SapPedometerJsonProbe.parse(outer.toString().getBytes(StandardCharsets.UTF_8)));
        assertEquals(1, parsed.getRecords().size());
        assertEquals(0, parsed.getMalformedCount());
        assertEquals(1, parsed.getDuplicateCount());
        final SapPedometerJsonProbe.PedometerStepRecord record = parsed.getRecords().get(0);
        assertEquals(1790176980000L, record.getStartTimeMs());
        assertEquals(59999L, record.getEndTimeMs() - record.getStartTimeMs());
        assertEquals(13, record.getCount());
        assertEquals(13, record.getWalkStep());
        assertEquals(0, record.getRunStep());
    }

    @Test
    public void rejectsMalformedOrPartialStepRows() throws org.json.JSONException {
        final JSONArray body = new JSONArray().put(new JSONObject().put("pedometer_step_count", new JSONArray()
                .put(new JSONObject().put("datauuid", "missing-count").put("start_time", 1).put("end_time", 2))
                .put(new JSONObject().put("datauuid", "bad-time").put("start_time", 3).put("end_time", 2).put("count", 1))));
        final JSONObject outer = new JSONObject().put("message", "REQUEST").put("body", body.toString());

        final SapPedometerJsonProbe.PedometerStepRecords parsed = SapPedometerJsonProbe.parsePedometerStepRecords(
                SapPedometerJsonProbe.parse(outer.toString().getBytes(StandardCharsets.UTF_8)));
        assertTrue(parsed.getRecords().isEmpty());
        assertEquals(2, parsed.getMalformedCount());
    }

    @Test
    public void parsesSanitizedHeartRateRowsAndRejectsInvalidMeasurements() throws org.json.JSONException {
        final JSONObject valid = new JSONObject()
                .put("datauuid", "synthetic-heart-0001")
                .put("start_time", 1790176980123L)
                .put("end_time", 1790176981123L)
                .put("heart_rate", 72.5);
        final JSONObject missingRate = new JSONObject(valid.toString());
        missingRate.remove("heart_rate");
        final JSONArray rows = new JSONArray()
                .put(valid)
                .put(new JSONObject(valid.toString()))
                .put(new JSONObject(valid.toString()).put("datauuid", "zero").put("heart_rate", 0))
                .put(new JSONObject(valid.toString()).put("datauuid", "too-high").put("heart_rate", 251))
                .put(new JSONObject(valid.toString()).put("datauuid", "bad-time").put("start_time", 1790176980123.5))
                .put(missingRate.put("datauuid", "missing-rate"));
        final String body = new JSONArray().put(new JSONObject()
                .put("com.samsung.shealth.tracker.heart_rate", rows)).toString();
        final SapPedometerJsonProbe.Result result = SapPedometerJsonProbe.parse(new JSONObject()
                .put("message", "REQUEST").put("body", body).toString().getBytes(StandardCharsets.UTF_8));

        final SapPedometerJsonProbe.HeartRateRecords parsed = SapPedometerJsonProbe.parseHeartRateRecords(result);
        assertEquals(1, parsed.getRecords().size());
        assertEquals(4, parsed.getMalformedCount());
        assertEquals(1, parsed.getDuplicateCount());
        assertEquals("synthetic-heart-0001", parsed.getRecords().get(0).getDatauuid());
        assertEquals(1790176980123L, parsed.getRecords().get(0).getStartTimeMs());
        assertEquals(1790176981123L, parsed.getRecords().get(0).getEndTimeMs());
        assertEquals(73, parsed.getRecords().get(0).getHeartRate());
    }
    @Test
    public void tableDiscoveryNeverStringifiesJsonContainers() throws Exception {
        final JSONArray records = new JSONArray() {
            @Override public String toString() { throw new AssertionError("serialized records during traversal"); }
        };
        records.put(new JSONObject().put("count", 3));
        final JSONObject wrapper = new JSONObject() {
            @Override public String toString() { throw new AssertionError("serialized object during traversal"); }
        };
        wrapper.put("table_name", "pedometer_step_count").put("records", records);
        final java.util.List<JSONArray> found = findTables(wrapper);
        assertEquals(1, found.size()); assertTrue(found.get(0) == records);
    }

    @Test
    public void tableDiscoveryDoesNotConvertUnrelatedScalarValues() throws Exception {
        final Number expensive = new Number() {
            @Override public int intValue() { return 1; }
            @Override public long longValue() { return 1; }
            @Override public float floatValue() { return 1; }
            @Override public double doubleValue() { return 1; }
            @Override public String toString() { throw new AssertionError("converted unrelated scalar"); }
        };
        final JSONObject wrapper = new JSONObject().put("timestamp", expensive).put("type", expensive)
                .put("pedometer_step_count", new JSONArray().put(new JSONObject().put("count", expensive)));
        assertEquals(1, findTables(wrapper).size());
    }

    @Test
    public void largeSyntheticTableStillProvidesEveryFunctionalPedometerRow() throws Exception {
        final JSONArray rows = new JSONArray();
        for (int i = 0; i < 1000; i++) rows.put(new JSONObject().put("datauuid", "synthetic-" + i)
                .put("start_time", 1700000000000L + i * 60000L).put("end_time", 1700000060000L + i * 60000L)
                .put("count", 3).put("walk_step", 2).put("run_step", 1)
                .put("distance", 1).put("calorie", 1).put("duration", 60000).put("speed", 1));
        final String body = new JSONArray().put(new JSONObject().put("table_name", "pedometer_step_count")
                .put("records", rows)).toString();
        final SapPedometerJsonProbe.Result result = SapPedometerJsonProbe.parse(new JSONObject()
                .put("message", "REQUEST").put("body", body).toString().getBytes(StandardCharsets.UTF_8));
        assertEquals(1000, SapPedometerJsonProbe.parsePedometerStepRecords(result).getRecords().size());
    }

    private static java.util.List<JSONArray> findTables(Object body) throws Exception {
        final java.lang.reflect.Method method = SapPedometerJsonProbe.class.getDeclaredMethod("findTableArrays",
                Object.class, String.class, java.util.List.class, int.class);
        method.setAccessible(true);
        final java.util.List<JSONArray> found = new java.util.ArrayList<>();
        method.invoke(null, body, "pedometer_step_count", found, 0);
        return found;
    }

}
