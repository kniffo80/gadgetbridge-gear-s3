package nodomain.freeyourgadget.gadgetbridge.service.devices.samsung.gear.sap;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Receive-only parser for the Gear S health JSON schema. */
public final class SapPedometerJsonProbe {
    public static final String GEAR_SYNC_COMMAND = "Gear_Sync_Cmd";
    public static final String GEAR_SHEALTH_SYNC = "Gear_SHealth_Sync";
    private static final String[] PEDOMETER_FIELDS = {
            "mtimeCreated", "mWalkStepCount", "mRunStepCount", "mTotalStepCount", "mDistance", "mCalory",
            "mSpeed", "mHealthyStep", "mActiveTime", "devicePKId", "mCRUD", "mUpStep", "mDownStep", "mVersionCode"
    };

    private SapPedometerJsonProbe() { }

    public static Result parse(final byte[] payload) {
        if (payload == null) return Result.malformed("null payload");
        final String json;
        try {
            final CharBuffer decoded = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(payload));
            json = decoded.toString();
        } catch (final CharacterCodingException e) {
            return Result.malformed("invalid UTF-8: " + e.getMessage());
        }
        try {
            final JSONObject object = new JSONObject(json);
            final Map<String, Object> topLevel = new LinkedHashMap<>();
            final JSONArray names = object.names();
            if (names != null) {
                for (int i = 0; i < names.length(); i++) {
                    final String name = names.getString(i);
                    final Object value = object.opt(name);
                    topLevel.put(name, value == null ? JSONObject.NULL : value);
                }
            }
            final String requestMessage = nullableString(object, "requestMessage");
            final String responseMessage = nullableString(object, "responseMessage");
            final List<Record> records = new ArrayList<>();
            if (GEAR_SHEALTH_SYNC.equals(responseMessage)) {
                final JSONObject results = object.optJSONObject("pedometerResults");
                if (results != null) {
                    final JSONArray array = results.optJSONArray("SPedoResult");
                    if (array != null) {
                        for (int i = 0; i < array.length(); i++) {
                            final JSONObject record = array.optJSONObject(i);
                            if (record == null) return Result.malformed("SPedoResult[" + i + "] is not an object");
                            final Map<String, Field> fields = new LinkedHashMap<>();
                            for (final String field : PEDOMETER_FIELDS) {
                                fields.put(field, new Field(record.has(field), record.opt(field)));
                            }
                            records.add(new Record(fields));
                        }
                    } else if (results.has("SPedoResult")) {
                        return Result.malformed("pedometerResults.SPedoResult is not an array");
                    }
                }
            }
            return Result.valid(payload.length, topLevel, requestMessage, responseMessage,
                    number(object, "requestCode"), number(object, "responseCode"), number(object, "version"),
                    number(object, "device"), number(object, "LastReceiveTime"), number(object, "LastSendTime"), records);
        } catch (final JSONException | RuntimeException e) {
            return Result.malformed("invalid health JSON: " + e.getMessage());
        }
    }

    /** Bounded inspection of Samsung V4.51 CommonSync without retaining data records. */
    public static CommonSync inspectCommonSync(final Result result) {
        if (result == null || !result.isValid()) return null;
        final Object message = result.getTopLevel().get("message");
        final Object bodyValue = result.getTopLevel().get("body");
        if (!(bodyValue instanceof String) || !"REQUEST".equals(String.valueOf(message))) return null;
        final String decodedBody = decodeCompressedBody((String) bodyValue);
        try {
            JSONArray request;
            List<String> bodyKeys;
            try {
                final JSONObject body = new JSONObject(decodedBody);
                request = body.optJSONArray("SYNC_REQUEST");
                if (request == null) return null;
                bodyKeys = jsonKeys(body);
            } catch (final JSONException notWrappedObject) {
                // The V4.51 Gear request contains the SYNC_REQUEST array directly.
                request = new JSONArray(decodedBody);
                bodyKeys = Collections.emptyList();
            }
            final List<String> elementKeys = new ArrayList<>();
            final List<String> representativeFields = new ArrayList<>();
            final List<String> arraySummaries = new ArrayList<>();
            String action = null;
            Object start = JSONObject.NULL, end = JSONObject.NULL, last = JSONObject.NULL, lastChunk = JSONObject.NULL;
            // Samsung Health reads the chunk window and last_sync_time from device_info.
            Object deviceStart = null, deviceEnd = null, deviceLast = null, deviceLastChunk = null;
            for (int i = 0; i < request.length(); i++) {
                final JSONObject element = request.optJSONObject(i);
                if (element == null) continue;
                elementKeys.addAll(jsonKeys(element));
                collectArrays(element, "SYNC_REQUEST[" + i + "]", arraySummaries, representativeFields, 0);
                final JSONArray deviceInfo = element.optJSONArray("device_info");
                final JSONObject device = deviceInfo == null ? null : deviceInfo.optJSONObject(0);
                if (device != null) {
                    if (device.has("start_time")) deviceStart = device.opt("start_time");
                    if (device.has("end_time")) deviceEnd = device.opt("end_time");
                    if (device.has("last_sync_time")) deviceLast = device.opt("last_sync_time");
                    if (device.has("is_last_chunk")) deviceLastChunk = device.opt("is_last_chunk");
                }
                final JSONArray messageInfo = element.optJSONArray("message_info");
                if (messageInfo == null || messageInfo.length() == 0) continue;
                final JSONObject info = messageInfo.optJSONObject(0);
                if (info == null) continue;
                final List<String> infoFields = jsonKeys(info);
                if (representativeFields.isEmpty() || !representativeFields.contains("action")) {
                    representativeFields.addAll(infoFields);
                }
                if (action == null) action = nullableString(info, "action");
                if (info.has("start_time")) start = info.opt("start_time");
                if (info.has("end_time")) end = info.opt("end_time");
                if (info.has("last_sync_time")) last = info.opt("last_sync_time");
                if (info.has("is_last_chunk")) lastChunk = info.opt("is_last_chunk");
            }
            if (deviceStart != null) start = deviceStart;
            if (deviceEnd != null) end = deviceEnd;
            if (deviceLast != null) last = deviceLast;
            if (deviceLastChunk != null) lastChunk = deviceLastChunk;
            return new CommonSync(result.getTopLevel(), bodyKeys, request.length(), elementKeys,
                    representativeFields, arraySummaries, action, start, end, last, lastChunk,
                    result.getTopLevel().get("sequence_num"));
        } catch (final JSONException | RuntimeException ignored) {
            return null;
        }
    }

    /**
     * The watch's answer to a phone-initiated CommonSync request: a RESPONSE from its sync manager
     * whose message_info carries the action and result. Returns null for anything else.
     */
    public static CommonSyncResponse inspectCommonSyncResponse(final Result result) {
        if (result == null || !result.isValid()) return null;
        final Map<String, Object> top = result.getTopLevel();
        final Object bodyValue = top.get("body");
        if (!"RESPONSE".equals(String.valueOf(top.get("message")))
                || !"com.samsung.tizengear.app.shealth.wearable.syncmanager".equals(String.valueOf(top.get("sender")))
                || !(bodyValue instanceof String)) {
            return null;
        }
        try {
            final String decodedBody = decodeCompressedBody((String) bodyValue);
            JSONArray body;
            try {
                body = new JSONObject(decodedBody).optJSONArray("SYNC_RESPONSE");
            } catch (final JSONException notWrappedObject) {
                body = new JSONArray(decodedBody);
            }
            if (body == null) return null;
            String action = null, outcome = null;
            for (int i = 0; i < body.length(); i++) {
                final JSONObject element = body.optJSONObject(i);
                final JSONArray messageInfo = element == null ? null : element.optJSONArray("message_info");
                final JSONObject info = messageInfo == null ? null : messageInfo.optJSONObject(0);
                if (info == null) continue;
                action = nullableString(info, "action");
                outcome = nullableString(info, "result");
                break;
            }
            return action == null ? null : new CommonSyncResponse(action, outcome, top.get("sequence_num"));
        } catch (final JSONException | RuntimeException ignored) {
            return null;
        }
    }

    /** Parse complete Samsung pedometer rows while suppressing duplicate source UUIDs in one chunk. */
    public static PedometerStepRecords parsePedometerStepRecords(final Result result) {
        if (result == null || !result.isValid()) return new PedometerStepRecords(Collections.<PedometerStepRecord>emptyList(), 0, 0);
        final Object bodyValue = result.getTopLevel().get("body");
        if (!(bodyValue instanceof String)) return new PedometerStepRecords(Collections.<PedometerStepRecord>emptyList(), 0, 0);
        try {
            final Object body = parseCommonSyncBody((String) bodyValue);
            final List<JSONArray> arrays = new ArrayList<>();
            findTableArrays(body, "pedometer_step_count", arrays, 0);
            findTableArrays(body, "com.samsung.shealth.tracker.pedometer_step_count", arrays, 0);
            final Set<String> uuids = new LinkedHashSet<>();
            final List<PedometerStepRecord> records = new ArrayList<>();
            int malformed = 0;
            int duplicates = 0;
            for (final JSONArray array : arrays) {
                for (int i = 0; i < array.length(); i++) {
                    final Object value = array.opt(i);
                    if (!(value instanceof JSONObject)) {
                        malformed++;
                        continue;
                    }
                    final PedometerStepRecord record = PedometerStepRecord.parse((JSONObject) value);
                    if (record == null) {
                        malformed++;
                    } else if (!uuids.add(record.getDatauuid())) {
                        duplicates++;
                    } else {
                        records.add(record);
                    }
                }
            }
            return new PedometerStepRecords(records, malformed, duplicates);
        } catch (final JSONException | RuntimeException ignored) {
            return new PedometerStepRecords(Collections.<PedometerStepRecord>emptyList(), 1, 0);
        }
    }

    /** Parse Gear S3 V4.51 CommonSync heart-rate rows. */
    public static HeartRateRecords parseHeartRateRecords(final Result result) {
        if (result == null || !result.isValid()) {
            return new HeartRateRecords(Collections.<HeartRateRecord>emptyList(), 0, 0);
        }
        final Object bodyValue = result.getTopLevel().get("body");
        if (!(bodyValue instanceof String)) {
            return new HeartRateRecords(Collections.<HeartRateRecord>emptyList(), 0, 0);
        }
        try {
            final Object body = parseCommonSyncBody((String) bodyValue);
            final List<JSONArray> arrays = new ArrayList<>();
            findTableArrays(body, "com.samsung.shealth.tracker.heart_rate", arrays, 0);
            final Set<String> uuids = new LinkedHashSet<>();
            final List<HeartRateRecord> records = new ArrayList<>();
            int malformed = 0;
            int duplicates = 0;
            for (final JSONArray array : arrays) {
                for (int i = 0; i < array.length(); i++) {
                    final JSONObject object = array.optJSONObject(i);
                    final HeartRateRecord record = object == null ? null : HeartRateRecord.parse(object);
                    if (record == null) {
                        malformed++;
                    } else if (!uuids.add(record.getDatauuid())) {
                        duplicates++;
                    } else {
                        records.add(record);
                    }
                }
            }
            return new HeartRateRecords(records, malformed, duplicates);
        } catch (final JSONException | RuntimeException ignored) {
            return new HeartRateRecords(Collections.<HeartRateRecord>emptyList(), 1, 0);
        }
    }

    /** Parse Samsung sleep-stage rows from CommonSync. Session-only rows are ignored. */
    public static SleepStageRecords parseSleepStageRecords(final Result result) {
        if (result == null || !result.isValid()) {
            return new SleepStageRecords(Collections.<SleepStageRecord>emptyList(), 0, 0);
        }
        final Object bodyValue = result.getTopLevel().get("body");
        if (!(bodyValue instanceof String)) {
            return new SleepStageRecords(Collections.<SleepStageRecord>emptyList(), 0, 0);
        }
        try {
            final Object body = parseCommonSyncBody((String) bodyValue);
            final Set<String> uuids = new LinkedHashSet<>();
            final List<SleepStageRecord> records = new ArrayList<>();
            int malformed = 0;
            int duplicates = 0;

            // Some firmware exposes explicit sleep-stage rows.
            final List<JSONArray> stageArrays = new ArrayList<>();
            findTableArraysContaining(body, "sleep_stage", stageArrays, 0);
            for (final JSONArray array : stageArrays) {
                for (int i = 0; i < array.length(); i++) {
                    final JSONObject object = array.optJSONObject(i);
                    final SleepStageRecord record = object == null ? null : SleepStageRecord.parse(object);
                    if (record == null) {
                        malformed++;
                    } else if (!uuids.add(record.getDatauuid())) {
                        duplicates++;
                    } else {
                        records.add(record);
                    }
                }
            }

            // The Gear S3 sends sessions and a per-status timeline separately.
            final List<JSONArray> sessionArrays = new ArrayList<>();
            findTableArrays(body, "com.samsung.shealth.sleep", sessionArrays, 0);
            final Map<String, Long> sessionEnds = new LinkedHashMap<>();
            final Map<String, long[]> sessionRanges = new LinkedHashMap<>();
            final Set<String> sessionsFlaggedWithData = new HashSet<>();
            for (final JSONArray array : sessionArrays) {
                for (int i = 0; i < array.length(); i++) {
                    final JSONObject session = array.optJSONObject(i);
                    if (session == null) continue;
                    final Object uuid = session.opt("datauuid");
                    final Long start = exactLongValue(session.opt("start_time"));
                    final Long end = exactLongValue(session.opt("end_time"));
                    if (uuid instanceof String && end != null && end > 0) {
                        sessionEnds.put((String) uuid, end);
                        if (start != null && start > 0 && end > start) {
                            sessionRanges.put((String) uuid, new long[]{start, end});
                        }
                        if (isTrueFlag(session.opt("has_sleep_data"))) {
                            sessionsFlaggedWithData.add((String) uuid);
                        }
                    }
                }
            }

            final int explicitStageRecords = records.size();
            final Set<String> sessionsWithDataRows = new HashSet<>();
            final Set<String> sessionsWithStages = new HashSet<>();
            final List<JSONArray> dataArrays = new ArrayList<>();
            findTableArraysContaining(body, "sleep_data", dataArrays, 0);
            for (final JSONArray array : dataArrays) {
                for (int i = 0; i < array.length(); i++) {
                    final JSONObject data = array.optJSONObject(i);
                    if (data == null) {
                        malformed++;
                        continue;
                    }
                    final Object sleepUuid = data.opt("sleep_uuid");
                    if (sleepUuid instanceof String) sessionsWithDataRows.add((String) sleepUuid);
                    final int before = records.size();
                    final int bad = appendSleepStatusStages(data, sessionEnds, uuids, records);
                    malformed += bad;
                    if (before == records.size() && bad == 0) duplicates++;
                    if (records.size() > before && sleepUuid instanceof String) {
                        sessionsWithStages.add((String) sleepUuid);
                    }
                }
            }
            if (explicitStageRecords == 0) {
                // A night can arrive without a usable sleep_status timeline (the watch then
                // shows 0% for every stage). Surface such a session as light sleep so the night
                // is not dropped just because other nights in the same chunk have a timeline.
                // A session that announces sleep data the chunk does not carry is left to the
                // chunk that does, so a timeline already stored is not overwritten.
                for (final Map.Entry<String, long[]> entry : sessionRanges.entrySet()) {
                    final String sessionUuid = entry.getKey();
                    if (sessionsWithStages.contains(sessionUuid)) continue;
                    if (sessionsFlaggedWithData.contains(sessionUuid)
                            && !sessionsWithDataRows.contains(sessionUuid)) continue;
                    final String uuid = "sleep_session:" + sessionUuid;
                    if (uuids.add(uuid)) {
                        records.add(new SleepStageRecord(uuid, entry.getValue()[0], entry.getValue()[1], 40002));
                    }
                }
            }
            return new SleepStageRecords(records, malformed, duplicates);
        } catch (final JSONException | RuntimeException ignored) {
            return new SleepStageRecords(Collections.<SleepStageRecord>emptyList(), 1, 0);
        }
    }

    private static int appendSleepStatusStages(final JSONObject data, final Map<String, Long> sessionEnds,
                                               final Set<String> uuids, final List<SleepStageRecord> out) {
        final Object value = data.opt("sleep_status");
        JSONArray statuses = null;
        if (value instanceof JSONArray) {
            statuses = (JSONArray) value;
        } else if (value instanceof String) {
            try {
                statuses = new JSONArray((String) value);
            } catch (final JSONException ignored) {
                return 1;
            }
        }
        if (statuses == null || statuses.length() == 0) return 0;

        final String datauuid = data.opt("datauuid") instanceof String
                ? (String) data.opt("datauuid") : "sleep_data:" + data.opt("start_time");
        final String sleepUuid = data.opt("sleep_uuid") instanceof String ? (String) data.opt("sleep_uuid") : null;
        final Long sessionEnd = sleepUuid == null ? null : sessionEnds.get(sleepUuid);

        final List<long[]> points = new ArrayList<>();
        boolean allStageCodes = true;
        for (int i = 0; i < statuses.length(); i++) {
            final JSONObject status = statuses.optJSONObject(i);
            final Long start = status == null ? null : exactLongValue(status.opt("start_time"));
            final Object code = status == null ? null : status.opt("status");
            if (start == null || start <= 0 || !(code instanceof Number)) continue;
            // Floor, not round: Samsung compares the raw value against its band limits.
            final int valueCode = (int) Math.floor(((Number) code).doubleValue());
            // Some firmware sends explicit stage codes (0-3); the Gear S3 normally sends
            // the motion-based 0-100 sleep-depth timeline instead.
            if (valueCode < 0 || valueCode > 100) return 0;
            if (valueCode > 3) allStageCodes = false;
            points.add(new long[]{start, valueCode});
        }
        points.sort(java.util.Comparator.comparingLong(point -> point[0]));
        int malformed = 0;
        for (int i = 0; i < points.size(); i++) {
            final long start = points.get(i)[0];
            long end = i + 1 < points.size() ? points.get(i + 1)[0] : (sessionEnd == null ? 0 : sessionEnd);
            if (end <= start) end = start + 60_000L;
            final String uuid = datauuid + ":" + start;
            if (!uuids.add(uuid)) continue;
            final int statusValue = (int) points.get(i)[1];
            final int stage = allStageCodes ? 40001 + statusValue : motionStatusToStage(statusValue);
            out.add(new SleepStageRecord(uuid, start, end, stage));
        }
        return malformed;
    }

    /**
     * Maps the Gear S3's motion-based 0-100 sleep status to Gadgetbridge's stage codes, using
     * Samsung Health's own bands (SleepChartDataManager / SleepDataRepository): 95-100 =
     * motionless ("unbeweglich", displayed as deep sleep), 65-94 = light ("leicht") and
     * 0-64 = restless ("unruhig", displayed as REM). Samsung counts 0 as restless sleep, not
     * as awake, so the total matches the watch.
     */
    private static int motionStatusToStage(final int value) {
        if (value >= 95) return 40003;
        if (value >= 65) return 40002;
        return 40004;
    }

    private static boolean isTrueFlag(final Object value) {
        if (value instanceof Number) return ((Number) value).intValue() == 1;
        if (value instanceof Boolean) return (Boolean) value;
        return "1".equals(value) || "true".equals(value);
    }

    private static Long exactLongValue(final Object value) {
        if (!(value instanceof Number)) return null;
        final double number = ((Number) value).doubleValue();
        if (!Double.isFinite(number) || number < Long.MIN_VALUE || number > Long.MAX_VALUE
                || number != Math.rint(number)) return null;
        return ((Number) value).longValue();
    }

    /** Debug aid: first-record shape of sleep-related tables in a CommonSync body. */
    public static String describeSleepTables(final Result result) {
        if (result == null || !result.isValid()) return "[]";
        final Object bodyValue = result.getTopLevel().get("body");
        if (!(bodyValue instanceof String)) return "[]";
        try {
            final List<String> descriptions = new ArrayList<>();
            collectSleepTableShapes(parseCommonSyncBody((String) bodyValue), descriptions, 0);
            return descriptions.toString();
        } catch (final JSONException | RuntimeException ignored) {
            return "[]";
        }
    }

    private static void collectSleepTableShapes(final Object value, final List<String> out, final int depth) {
        if (depth > 8 || value == null || value == JSONObject.NULL) return;
        if (value instanceof JSONArray) {
            final JSONArray array = (JSONArray) value;
            for (int i = 0; i < array.length(); i++) collectSleepTableShapes(array.opt(i), out, depth + 1);
            return;
        }
        if (!(value instanceof JSONObject)) return;
        final JSONObject object = (JSONObject) value;
        final JSONArray keys = object.names();
        if (keys == null) return;
        for (int i = 0; i < keys.length(); i++) {
            final String name = keys.optString(i);
            final Object child = object.opt(name);
            if (name.toLowerCase(java.util.Locale.ROOT).contains("sleep") && child instanceof JSONArray
                    && ((JSONArray) child).length() > 0) {
                final Object first = ((JSONArray) child).opt(0);
                if (first instanceof JSONObject) {
                    final StringBuilder shape = new StringBuilder(name).append('{');
                    final JSONArray fields = ((JSONObject) first).names();
                    if (fields != null) for (int f = 0; f < fields.length(); f++) {
                        if (f > 0) shape.append(',');
                        final String field = fields.optString(f);
                        String fieldValue = String.valueOf(((JSONObject) first).opt(field));
                        if (fieldValue.length() > 48) fieldValue = fieldValue.substring(0, 48) + "...";
                        shape.append(field).append('=').append(fieldValue);
                    }
                    out.add(shape.append('}').toString());
                }
            }
            collectSleepTableShapes(child, out, depth + 1);
        }
    }

    /** Debug aid: one compact line per sleep session and per sleep_data row. */
    public static String describeSleepSessions(final Result result) {
        if (result == null || !result.isValid()) return "[]";
        final Object bodyValue = result.getTopLevel().get("body");
        if (!(bodyValue instanceof String)) return "[]";
        try {
            final Object body = parseCommonSyncBody((String) bodyValue);
            final List<String> out = new ArrayList<>();
            final List<JSONArray> sessions = new ArrayList<>();
            findTableArrays(body, "com.samsung.shealth.sleep", sessions, 0);
            for (final JSONArray array : sessions) {
                for (int i = 0; i < array.length(); i++) {
                    final JSONObject s = array.optJSONObject(i);
                    if (s == null) continue;
                    out.add("session " + s.opt("datauuid") + " " + s.opt("start_time") + ".." + s.opt("end_time")
                            + " update=" + s.opt("update_time") + " hasData=" + s.opt("has_sleep_data")
                            + " efficiency=" + s.opt("efficiency") + " extra=" + s.opt("extra_data"));
                }
            }
            final List<JSONArray> data = new ArrayList<>();
            findTableArraysContaining(body, "sleep_data", data, 0);
            for (final JSONArray array : data) {
                for (int i = 0; i < array.length(); i++) {
                    final JSONObject d = array.optJSONObject(i);
                    if (d == null) continue;
                    Object statusValue = d.opt("sleep_status");
                    if (statusValue instanceof String) {
                        try {
                            statusValue = new JSONArray((String) statusValue);
                        } catch (final JSONException ignored) {
                        }
                    }
                    String statuses = String.valueOf(statusValue);
                    if (statusValue instanceof JSONArray) {
                        final JSONArray points = (JSONArray) statusValue;
                        double min = Double.MAX_VALUE;
                        double max = -Double.MAX_VALUE;
                        for (int p = 0; p < points.length(); p++) {
                            final JSONObject point = points.optJSONObject(p);
                            final Object code = point == null ? null : point.opt("status");
                            if (!(code instanceof Number)) continue;
                            min = Math.min(min, ((Number) code).doubleValue());
                            max = Math.max(max, ((Number) code).doubleValue());
                        }
                        statuses = "n=" + points.length() + (points.length() > 0 ? " status=" + min + ".." + max : "");
                    } else if (statuses.length() > 80) {
                        statuses = statuses.substring(0, 80) + "...";
                    }
                    out.add("data " + d.opt("datauuid") + " sleep=" + d.opt("sleep_uuid") + " start="
                            + d.opt("start_time") + " update=" + d.opt("update_time") + " " + statuses);
                }
            }
            return out.toString();
        } catch (final JSONException | RuntimeException ignored) {
            return "[]";
        }
    }

    /** Debug aid: bounded prefix of the first sleep_data record. */
    public static String describeSleepData(final Result result) {
        if (result == null || !result.isValid()) return "";
        final Object bodyValue = result.getTopLevel().get("body");
        if (!(bodyValue instanceof String)) return "";
        try {
            final List<JSONArray> arrays = new ArrayList<>();
            findTableArraysContaining(parseCommonSyncBody((String) bodyValue), "sleep_data", arrays, 0);
            for (final JSONArray array : arrays) {
                for (int i = 0; i < array.length(); i++) {
                    final JSONObject object = array.optJSONObject(i);
                    if (object == null) continue;
                    final String json = object.toString();
                    return json.length() <= 3000 ? json : json.substring(0, 3000) + "...";
                }
            }
        } catch (final JSONException | RuntimeException ignored) {
        }
        return "";
    }

    /** Debug aid: names of array-valued tables present in a CommonSync body. */
    public static String describeTables(final Result result) {
        if (result == null || !result.isValid()) return "[]";
        final Object bodyValue = result.getTopLevel().get("body");
        if (!(bodyValue instanceof String)) return "[]";
        try {
            final Set<String> names = new LinkedHashSet<>();
            collectTableNames(parseCommonSyncBody((String) bodyValue), names, 0);
            return names.toString();
        } catch (final JSONException | RuntimeException ignored) {
            return "[]";
        }
    }

    private static void collectTableNames(final Object value, final Set<String> names, final int depth) {
        if (depth > 8 || value == null || value == JSONObject.NULL) return;
        if (value instanceof JSONArray) {
            final JSONArray array = (JSONArray) value;
            for (int i = 0; i < array.length(); i++) collectTableNames(array.opt(i), names, depth + 1);
            return;
        }
        if (!(value instanceof JSONObject)) return;
        final JSONObject object = (JSONObject) value;
        final JSONArray keys = object.names();
        if (keys == null) return;
        for (int i = 0; i < keys.length(); i++) {
            final String name = keys.optString(i);
            final Object child = object.opt(name);
            if (child instanceof JSONArray && ((JSONArray) child).length() > 0) names.add(name);
            collectTableNames(child, names, depth + 1);
        }
    }

    private static void findTableArraysContaining(final Object value, final String needle,
                                                  final List<JSONArray> arrays, final int depth) {
        if (depth > 8 || value == null || value == JSONObject.NULL) return;
        if (value instanceof JSONArray) {
            final JSONArray array = (JSONArray) value;
            for (int i = 0; i < array.length(); i++) {
                findTableArraysContaining(array.opt(i), needle, arrays, depth + 1);
            }
            return;
        }
        if (!(value instanceof JSONObject)) return;
        final JSONObject object = (JSONObject) value;
        final JSONArray keys = object.names();
        if (keys == null) return;
        for (int i = 0; i < keys.length(); i++) {
            final String name = keys.optString(i);
            final Object child = object.opt(name);
            if (name.toLowerCase(java.util.Locale.ROOT).contains(needle)) {
                if (child instanceof JSONArray && !arrays.contains(child)) arrays.add((JSONArray) child);
                else collectArrays(child, arrays, depth + 1);
            }
            if (("table".equals(name) || "table_name".equals(name) || "data_type".equals(name)
                    || "dataType".equals(name) || "tableName".equals(name) || "type".equals(name)
                    || "name".equals(name)) && child instanceof String
                    && ((String) child).toLowerCase(java.util.Locale.ROOT).contains(needle)) {
                collectNamedRecordArrays(object, arrays, depth + 1);
            }
            findTableArraysContaining(child, needle, arrays, depth + 1);
        }
    }

    static Object parseCommonSyncBody(final String bodyValue) throws JSONException {
        final String decoded = decodeCompressedBody(bodyValue);
        try {
            final JSONObject body = new JSONObject(decoded);
            final JSONArray request = body.optJSONArray("SYNC_REQUEST");
            if (request == null) throw new JSONException("SYNC_REQUEST is not an array");
            return request;
        } catch (final JSONException notWrappedObject) {
            return new JSONArray(decoded);
        }
    }

    /**
     * V4.51 CommonSync carries a plain JSON body. When the host advertises the
     * V5.01 wearable-message capability the watch switches to a base64(gzip(JSON))
     * body, which starts with the gzip magic "H4sI" in base64.
     */
    static String decodeCompressedBody(final String bodyValue) {
        if (bodyValue == null || !bodyValue.startsWith("H4sI")) return bodyValue;
        try {
            final byte[] compressed = android.util.Base64.decode(bodyValue, android.util.Base64.DEFAULT);
            try (java.util.zip.GZIPInputStream input =
                         new java.util.zip.GZIPInputStream(new java.io.ByteArrayInputStream(compressed));
                 java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
                final byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                }
                return output.toString(StandardCharsets.UTF_8.name());
            }
        } catch (final java.io.IOException | IllegalArgumentException ignored) {
            return bodyValue;
        }
    }

    private static void findTableArrays(final Object value, final String tableName,
                                        final List<JSONArray> arrays, final int depth) {
        if (depth > 8 || value == null || value == JSONObject.NULL) return;
        if (value instanceof JSONArray) {
            final JSONArray array = (JSONArray) value;
            for (int i = 0; i < array.length(); i++) {
                findTableArrays(array.opt(i), tableName, arrays, depth + 1);
            }
            return;
        }
        if (!(value instanceof JSONObject)) return;
        final JSONObject object = (JSONObject) value;
        final JSONArray names = object.names();
        if (names == null) return;
        for (int i = 0; i < names.length(); i++) {
            final String name = names.optString(i);
            final Object child = object.opt(name);
            if (tableName.equals(name)) {
                if (child instanceof JSONArray && !arrays.contains(child)) {
                    arrays.add((JSONArray) child);
                } else {
                    collectArrays(child, arrays, depth + 1);
                }
            }
            // Table names are strings. Never stringify containers (or numbers)
            // while recursively visiting every field: that repeatedly serializes
            // whole subtrees, including all records, for each table being sought.
            if (("table".equals(name) || "table_name".equals(name) || "data_type".equals(name)
                    || "dataType".equals(name) || "tableName".equals(name) || "type".equals(name)
                    || "name".equals(name)) && tableName.equals(child)) {
                collectNamedRecordArrays(object, arrays, depth + 1);
            }
            findTableArrays(child, tableName, arrays, depth + 1);
        }
    }

    private static void collectNamedRecordArrays(final JSONObject object, final List<JSONArray> arrays,
                                                 final int depth) {
        for (final String key : new String[]{"records", "data", "values", "items", "rows", "result"}) {
            final Object value = object.opt(key);
            if (value instanceof JSONArray) collectArrays(value, arrays, depth);
        }
    }

    private static void collectArrays(final Object value, final List<JSONArray> arrays, final int depth) {
        if (depth > 8 || value == null || value == JSONObject.NULL) return;
        if (value instanceof JSONArray) {
            if (!arrays.contains(value)) arrays.add((JSONArray) value);
        } else if (value instanceof JSONObject) {
            final JSONObject object = (JSONObject) value;
            final JSONArray names = object.names();
            if (names != null) for (int i = 0; i < names.length(); i++) {
                collectArrays(object.opt(names.optString(i)), arrays, depth + 1);
            }
        }
    }

    private static List<String> jsonKeys(final JSONObject object) {
        final List<String> keys = new ArrayList<>();
        final JSONArray names = object.names();
        if (names != null) for (int i = 0; i < names.length(); i++) keys.add(names.optString(i));
        return keys;
    }

    private static void collectArrays(final Object value, final String path, final List<String> summaries,
                                      final List<String> representativeFields, final int depth) {
        if (depth > 3 || value == null || value == JSONObject.NULL) return;
        if (value instanceof JSONArray) {
            final JSONArray array = (JSONArray) value;
            summaries.add(path + "[count=" + array.length() + "]");
            if (array.length() > 0) {
                final Object first = array.opt(0);
                if (first instanceof JSONObject && representativeFields.isEmpty()) {
                    representativeFields.addAll(jsonKeys((JSONObject) first));
                }
                collectArrays(first, path + "[0]", summaries, representativeFields, depth + 1);
            }
        } else if (value instanceof JSONObject) {
            final JSONObject object = (JSONObject) value;
            final JSONArray names = object.names();
            if (names != null) for (int i = 0; i < names.length(); i++) {
                final String name = names.optString(i);
                collectArrays(object.opt(name), path + "." + name, summaries, representativeFields, depth + 1);
            }
        }
    }

    /** Samsung Health's CommonSync endpoints on either side. */
    public static final String HOST_SYNC_MANAGER = "com.samsung.android.app.shealth.wearable.syncmanager";
    public static final String WATCH_SYNC_MANAGER = "com.samsung.tizengear.app.shealth.wearable.syncmanager";
    /**
     * Envelope used before the watch has sent any CommonSync message: the wearable-message
     * version our capability response negotiates (and the Gear S3 then uses), and its device id.
     */
    public static final double DEFAULT_ENVELOPE_VERSION = SapPedometerCapabilityResponse.MESSAGE_VERSION;
    public static final String DEFAULT_ENVELOPE_DEVICE = "10038";

    /**
     * Phone-initiated CommonSync request, as Samsung Health sends it (WearableSyncHandler):
     * REQUEST_DATA with the watch's own last reported last_sync_time. The watch answers with a
     * RESPONSE and then pushes its backlog as SYNC_DATA chunks.
     */
    public static byte[] hostCommonSyncRequest(final Object sequence, final long lastSyncTime) {
        return hostCommonSyncRequest(sequence, lastSyncTime, DEFAULT_ENVELOPE_VERSION, DEFAULT_ENVELOPE_DEVICE);
    }

    /**
     * Like {@link #hostCommonSyncRequest(Object, long)}, with the envelope version and device the
     * watch itself uses (Samsung Health takes both from the negotiated device capability).
     */
    public static byte[] hostCommonSyncRequest(final Object sequence, final long lastSyncTime,
                                               final Object envelopeVersion, final Object envelopeDevice) {
        try {
            final JSONObject outer = new JSONObject();
            outer.put("message", "REQUEST");
            outer.put("sender", HOST_SYNC_MANAGER);
            outer.put("receiver", WATCH_SYNC_MANAGER);
            outer.put("version", present(envelopeVersion) ? envelopeVersion : DEFAULT_ENVELOPE_VERSION);
            outer.put("device", present(envelopeDevice) ? envelopeDevice : DEFAULT_ENVELOPE_DEVICE);
            if (present(sequence)) outer.put("sequence_num", sequence);
            outer.put("type", "DATA");
            outer.put("body", encodeCompressedBody(commonSyncBody("REQUEST_DATA", null, lastSyncTime)));
            return outer.toString().getBytes(StandardCharsets.UTF_8);
        } catch (final JSONException e) {
            throw new IllegalStateException("Unable to build CommonSync request", e);
        }
    }

    /** V4.51 CommonSync response envelope. */
    public static byte[] commonSyncSuccessResponse(final Object sequence) {
        return commonSyncSuccessResponse(sequence, "SYNC_DATA");
    }

    /** V4.51 response envelope for a supported CommonSync action. */
    public static byte[] commonSyncSuccessResponse(final Object sequence, final String action) {
        return commonSyncSuccessResponse(sequence, action, 0L);
    }

    public static byte[] commonSyncSuccessResponse(final Object sequence, final String action,
                                                   final long lastSyncTime) {
        final Map<String, Object> request = new LinkedHashMap<>();
        request.put("sender", WATCH_SYNC_MANAGER);
        request.put("receiver", HOST_SYNC_MANAGER);
        request.put("version", DEFAULT_ENVELOPE_VERSION);
        request.put("device", DEFAULT_ENVELOPE_DEVICE);
        request.put("sequence_num", sequence);
        request.put("type", "DATA");
        return commonSyncSuccessResponse(request, action, lastSyncTime);
    }

    /**
     * Answer to a watch CommonSync REQUEST, built like Samsung Health's response (cyn.h): the
     * envelope mirrors the request (sender and receiver swapped; version, device, sequence_num
     * and type copied) and the body echoes the last_sync_time the watch reported.
     */
    public static byte[] commonSyncSuccessResponse(final Result request, final String action,
                                                   final long lastSyncTime) {
        return commonSyncSuccessResponse(request.getTopLevel(), action, lastSyncTime);
    }

    private static byte[] commonSyncSuccessResponse(final Map<String, Object> request, final String action,
                                                    final long lastSyncTime) {
        try {
            final JSONObject outer = new JSONObject();
            outer.put("message", "RESPONSE");
            outer.put("sender", stringOr(request.get("receiver"), HOST_SYNC_MANAGER));
            outer.put("receiver", stringOr(request.get("sender"), WATCH_SYNC_MANAGER));
            outer.put("version", present(request.get("version")) ? request.get("version") : DEFAULT_ENVELOPE_VERSION);
            outer.put("device", present(request.get("device")) ? request.get("device") : DEFAULT_ENVELOPE_DEVICE);
            if (present(request.get("sequence_num"))) outer.put("sequence_num", request.get("sequence_num"));
            outer.put("type", stringOr(request.get("type"), "DATA"));
            outer.put("body", encodeCompressedBody(commonSyncBody(action, "SUCCESS", lastSyncTime)));
            return outer.toString().getBytes(StandardCharsets.UTF_8);
        } catch (final JSONException e) {
            throw new IllegalStateException("Unable to build CommonSync response", e);
        }
    }

    /** CommonSync body as Samsung Health builds it (yzn.b): device_info, then message_info. */
    private static String commonSyncBody(final String action, final String result, final long lastSyncTime)
            throws JSONException {
        final JSONObject deviceInfo = new JSONObject();
        deviceInfo.put("device", "Gadgetbridge");
        deviceInfo.put("device_type", 0);
        deviceInfo.put("version", 4.51d);
        deviceInfo.put("last_sync_time", lastSyncTime);

        final JSONObject messageInfo = new JSONObject();
        messageInfo.put("action", action);
        if (result != null) messageInfo.put("result", result);

        final JSONArray body = new JSONArray();
        body.put(new JSONObject().put("device_info", new JSONArray().put(deviceInfo)));
        body.put(new JSONObject().put("message_info", new JSONArray().put(messageInfo)));
        return body.toString();
    }

    /**
     * Our capability response announces gzip message compression, so the watch sends its bodies
     * as base64(gzip(JSON)) and only accepts ours in the same form, as Samsung Health sends them.
     */
    static String encodeCompressedBody(final String json) {
        final java.io.ByteArrayOutputStream compressed = new java.io.ByteArrayOutputStream();
        try (java.util.zip.GZIPOutputStream gzip = new java.util.zip.GZIPOutputStream(compressed)) {
            gzip.write(json.getBytes(StandardCharsets.UTF_8));
        } catch (final java.io.IOException e) {
            throw new IllegalStateException("Unable to compress CommonSync body", e);
        }
        return android.util.Base64.encodeToString(compressed.toByteArray(), android.util.Base64.NO_WRAP);
    }

    /** Whether a watch message carries its body in the compressed form. */
    public static boolean hasCompressedBody(final Result result) {
        if (result == null || !result.isValid()) return false;
        final Object body = result.getTopLevel().get("body");
        return body instanceof String && ((String) body).startsWith("H4sI");
    }

    private static boolean present(final Object value) {
        return value != null && value != JSONObject.NULL;
    }

    private static String stringOr(final Object value, final String fallback) {
        return present(value) ? String.valueOf(value) : fallback;
    }

    private static String nullableString(final JSONObject object, final String key) {
        final Object value = object.opt(key);
        return value == null || value == JSONObject.NULL ? null : String.valueOf(value);
    }

    private static Object number(final JSONObject object, final String key) {
        final Object value = object.opt(key);
        return value == null ? JSONObject.NULL : value;
    }

    public static final class Result {
        private final boolean valid;
        private final String error;
        private final int byteLength;
        private final Map<String, Object> topLevel;
        private final String requestMessage, responseMessage;
        private final Object requestCode, responseCode, version, device, lastReceiveTime, lastSendTime;
        private final List<Record> records;

        private Result(final boolean valid, final String error, final int byteLength, final Map<String, Object> topLevel,
                       final String requestMessage, final String responseMessage, final Object requestCode,
                       final Object responseCode, final Object version, final Object device, final Object lastReceiveTime,
                       final Object lastSendTime, final List<Record> records) {
            this.valid = valid; this.error = error; this.byteLength = byteLength;
            this.topLevel = Collections.unmodifiableMap(new LinkedHashMap<>(topLevel));
            this.requestMessage = requestMessage; this.responseMessage = responseMessage;
            this.requestCode = requestCode; this.responseCode = responseCode; this.version = version;
            this.device = device; this.lastReceiveTime = lastReceiveTime; this.lastSendTime = lastSendTime;
            this.records = Collections.unmodifiableList(new ArrayList<>(records));
        }

        private static Result valid(final int length, final Map<String, Object> topLevel, final String requestMessage,
                                    final String responseMessage, final Object requestCode, final Object responseCode,
                                    final Object version, final Object device, final Object lastReceiveTime,
                                    final Object lastSendTime, final List<Record> records) {
            return new Result(true, null, length, topLevel, requestMessage, responseMessage, requestCode,
                    responseCode, version, device, lastReceiveTime, lastSendTime, records);
        }

        private static Result malformed(final String error) {
            return new Result(false, error, 0, Collections.<String, Object>emptyMap(), null, null,
                    JSONObject.NULL, JSONObject.NULL, JSONObject.NULL, JSONObject.NULL, JSONObject.NULL, JSONObject.NULL,
                    Collections.<Record>emptyList());
        }

        public boolean isValid() { return valid; }
        public String getError() { return error; }
        public int getByteLength() { return byteLength; }
        public Map<String, Object> getTopLevel() { return topLevel; }
        public String getRequestMessage() { return requestMessage; }
        public String getResponseMessage() { return responseMessage; }
        public Object getRequestCode() { return requestCode; }
        public Object getResponseCode() { return responseCode; }
        public Object getVersion() { return version; }
        public Object getDevice() { return device; }
        public Object getLastReceiveTime() { return lastReceiveTime; }
        public Object getLastSendTime() { return lastSendTime; }
        public List<Record> getRecords() { return records; }
    }

    public static final class CommonSyncResponse {
        private final String action, result;
        private final Object sequence;

        private CommonSyncResponse(final String action, final String result, final Object sequence) {
            this.action = action; this.result = result; this.sequence = sequence;
        }

        public String getAction() { return action; }
        public String getResult() { return result; }
        public Object getSequence() { return sequence; }
        public boolean isSuccess() { return "SUCCESS".equals(result); }
    }

    public static final class CommonSync {
        private final Map<String, Object> topLevel;
        private final List<String> bodyKeys, elementKeys, representativeFields, arraySummaries;
        private final int requestCount;
        private final String action;
        private final Object startTime, endTime, lastSyncTime, lastChunk, sequence;

        private CommonSync(final Map<String, Object> topLevel, final List<String> bodyKeys, final int requestCount,
                           final List<String> elementKeys, final List<String> representativeFields,
                           final List<String> arraySummaries, final String action,
                           final Object startTime, final Object endTime, final Object lastSyncTime,
                           final Object lastChunk, final Object sequence) {
            this.topLevel = Collections.unmodifiableMap(new LinkedHashMap<>(topLevel));
            this.bodyKeys = Collections.unmodifiableList(new ArrayList<>(bodyKeys));
            this.requestCount = requestCount;
            this.elementKeys = Collections.unmodifiableList(new ArrayList<>(elementKeys));
            this.representativeFields = Collections.unmodifiableList(new ArrayList<>(representativeFields));
            this.arraySummaries = Collections.unmodifiableList(new ArrayList<>(arraySummaries));
            this.action = action;
            this.startTime = startTime; this.endTime = endTime; this.lastSyncTime = lastSyncTime;
            this.lastChunk = lastChunk; this.sequence = sequence;
        }

        public Map<String, Object> getTopLevel() { return topLevel; }
        public List<String> getBodyKeys() { return bodyKeys; }
        public int getRequestCount() { return requestCount; }
        public List<String> getElementKeys() { return elementKeys; }
        public List<String> getRepresentativeFields() { return representativeFields; }
        public List<String> getArraySummaries() { return arraySummaries; }
        public String getAction() { return action; }
        public Object getStartTime() { return startTime; }
        public Object getEndTime() { return endTime; }
        public Object getLastSyncTime() { return lastSyncTime; }
        public Object getLastChunk() { return lastChunk; }
        public Object getSequence() { return sequence; }
    }

    public static final class Record {
        private final Map<String, Field> fields;
        private Record(final Map<String, Field> fields) { this.fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields)); }
        public Map<String, Field> getFields() { return fields; }
    }

    public static final class Field {
        private final boolean present;
        private final Object value;
        private Field(final boolean present, final Object value) { this.present = present; this.value = value; }
        public boolean isPresent() { return present; }
        public Object getValue() { return value == null ? JSONObject.NULL : value; }
    }

    public static final class PedometerStepRecords {
        private final List<PedometerStepRecord> records;
        private final int malformedCount;
        private final int duplicateCount;

        private PedometerStepRecords(final List<PedometerStepRecord> records, final int malformedCount,
                                     final int duplicateCount) {
            this.records = Collections.unmodifiableList(new ArrayList<>(records));
            this.malformedCount = malformedCount;
            this.duplicateCount = duplicateCount;
        }

        public List<PedometerStepRecord> getRecords() { return records; }
        public int getMalformedCount() { return malformedCount; }
        public int getDuplicateCount() { return duplicateCount; }
    }

    public static final class HeartRateRecords {
        private final List<HeartRateRecord> records;
        private final int malformedCount;
        private final int duplicateCount;

        private HeartRateRecords(final List<HeartRateRecord> records, final int malformedCount,
                                 final int duplicateCount) {
            this.records = Collections.unmodifiableList(new ArrayList<>(records));
            this.malformedCount = malformedCount;
            this.duplicateCount = duplicateCount;
        }

        public List<HeartRateRecord> getRecords() { return records; }
        public int getMalformedCount() { return malformedCount; }
        public int getDuplicateCount() { return duplicateCount; }
    }

    public static final class SleepStageRecords {
        private final List<SleepStageRecord> records;
        private final int malformedCount;
        private final int duplicateCount;

        private SleepStageRecords(final List<SleepStageRecord> records, final int malformedCount,
                                  final int duplicateCount) {
            this.records = Collections.unmodifiableList(new ArrayList<>(records));
            this.malformedCount = malformedCount;
            this.duplicateCount = duplicateCount;
        }

        public List<SleepStageRecord> getRecords() { return records; }
        public int getMalformedCount() { return malformedCount; }
        public int getDuplicateCount() { return duplicateCount; }
    }

    public static final class SleepStageRecord {
        private final String datauuid;
        private final long startTimeMs;
        private final long endTimeMs;
        private final int stage;

        private SleepStageRecord(final String datauuid, final long startTimeMs,
                                 final long endTimeMs, final int stage) {
            this.datauuid = datauuid;
            this.startTimeMs = startTimeMs;
            this.endTimeMs = endTimeMs;
            this.stage = stage;
        }

        private static SleepStageRecord parse(final JSONObject object) {
            final Long start = exactLong(object.opt("start_time"));
            final Long end = exactLong(object.opt("end_time"));
            final Object stageValue = object.opt("stage");
            if (!(stageValue instanceof Number) || start == null || end == null
                    || start <= 0 || end <= start || start / 1000L > Integer.MAX_VALUE) return null;
            final int stage = ((Number) stageValue).intValue();
            if (stage < 40001 || stage > 40004) return null;
            final Object uuidValue = object.opt("datauuid");
            final String uuid = uuidValue instanceof String && !((String) uuidValue).trim().isEmpty()
                    ? (String) uuidValue
                    : "sleep_stage:" + start + ":" + end + ":" + stage;
            return new SleepStageRecord(uuid, start, end, stage);
        }

        private static Long exactLong(final Object value) {
            if (!(value instanceof Number)) return null;
            final double number = ((Number) value).doubleValue();
            if (!Double.isFinite(number) || number < Long.MIN_VALUE || number > Long.MAX_VALUE
                    || number != Math.rint(number)) return null;
            return ((Number) value).longValue();
        }

        public String getDatauuid() { return datauuid; }
        public long getStartTimeMs() { return startTimeMs; }
        public long getEndTimeMs() { return endTimeMs; }
        public int getStage() { return stage; }
    }

    public static final class HeartRateRecord {
        private final String datauuid;
        private final long startTimeMs;
        private final long endTimeMs;
        private final int heartRate;

        private HeartRateRecord(final String datauuid, final long startTimeMs,
                                final long endTimeMs, final int heartRate) {
            this.datauuid = datauuid;
            this.startTimeMs = startTimeMs;
            this.endTimeMs = endTimeMs;
            this.heartRate = heartRate;
        }

        private static HeartRateRecord parse(final JSONObject object) {
            final Object uuid = object.opt("datauuid");
            final Long start = exactLong(object.opt("start_time"));
            final Long end = exactLong(object.opt("end_time"));
            final Object value = object.opt("heart_rate");
            if (!(uuid instanceof String) || ((String) uuid).trim().isEmpty()
                    || start == null || end == null || start <= 0 || end < start
                    || start / 1000L > Integer.MAX_VALUE || !(value instanceof Number)) {
                return null;
            }
            final double bpm = ((Number) value).doubleValue();
            // ActivitySample and the default chart cannot represent a valid value above 250 bpm.
            if (!Double.isFinite(bpm) || bpm < 1.0d || bpm > 250.0d) return null;
            return new HeartRateRecord((String) uuid, start, end, (int) Math.round(bpm));
        }

        private static Long exactLong(final Object value) {
            if (!(value instanceof Number)) return null;
            final double number = ((Number) value).doubleValue();
            if (!Double.isFinite(number) || number < Long.MIN_VALUE || number > Long.MAX_VALUE
                    || number != Math.rint(number)) return null;
            return ((Number) value).longValue();
        }

        public String getDatauuid() { return datauuid; }
        public long getStartTimeMs() { return startTimeMs; }
        public long getEndTimeMs() { return endTimeMs; }
        public int getHeartRate() { return heartRate; }
    }

    public static final class PedometerStepRecord {
        private final String datauuid;
        private final long startTimeMs, endTimeMs;
        private final int count, walkStep, runStep;
        private final float distance, calorie, speed;
        private final long duration;

        private PedometerStepRecord(final String datauuid, final long startTimeMs, final long endTimeMs,
                                    final int count, final int walkStep, final int runStep, final float distance,
                                    final float calorie, final long duration, final float speed) {
            this.datauuid = datauuid;
            this.startTimeMs = startTimeMs; this.endTimeMs = endTimeMs;
            this.count = count; this.walkStep = walkStep; this.runStep = runStep;
            this.distance = distance; this.calorie = calorie; this.duration = duration; this.speed = speed;
        }

        private static PedometerStepRecord parse(final JSONObject object) {
            final Object uuidValue = object.opt("datauuid");
            final Long start = requiredLong(object.opt("start_time"));
            final Long end = requiredLong(object.opt("end_time"));
            final Integer count = requiredInt(object.opt("count"));
            if (!(uuidValue instanceof String) || ((String) uuidValue).trim().isEmpty()
                    || start == null || end == null || count == null || start < 0 || end < start || count < 0) {
                return null;
            }
            // These fields are persisted verbatim; silently substituting zero for a partial row
            // would create a plausible-looking but incorrect activity sample.
            final Integer walk = requiredInt(object.opt("walk_step"));
            final Integer run = requiredInt(object.opt("run_step"));
            final Float distance = requiredFloat(object.opt("distance"));
            final Float calorie = requiredFloat(object.opt("calorie"));
            final Long duration = requiredLong(object.opt("duration"));
            final Float speed = requiredFloat(object.opt("speed"));
            if (walk == null || run == null || distance == null || calorie == null || duration == null || speed == null) {
                return null;
            }
            return new PedometerStepRecord((String) uuidValue, start, end, count, walk, run,
                    distance, calorie, duration, speed);
        }

        private static Long requiredLong(final Object value) {
            return value instanceof Number ? ((Number) value).longValue() : null;
        }

        private static Integer requiredInt(final Object value) {
            if (!(value instanceof Number)) return null;
            final long number = ((Number) value).longValue();
            return number < Integer.MIN_VALUE || number > Integer.MAX_VALUE ? null : (int) number;
        }

        private static Float requiredFloat(final Object value) {
            if (!(value instanceof Number)) return null;
            final float number = ((Number) value).floatValue();
            return Float.isFinite(number) ? number : null;
        }

        public String getDatauuid() { return datauuid; }
        public long getStartTimeMs() { return startTimeMs; }
        public long getEndTimeMs() { return endTimeMs; }
        public int getCount() { return count; }
        public int getWalkStep() { return walkStep; }
        public int getRunStep() { return runStep; }
        public float getDistance() { return distance; }
        public float getCalorie() { return calorie; }
        public long getDuration() { return duration; }
        public float getSpeed() { return speed; }
    }
}
