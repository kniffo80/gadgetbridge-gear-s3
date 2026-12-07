package nodomain.freeyourgadget.gadgetbridge.devices.samsung.gear;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import nodomain.freeyourgadget.gadgetbridge.GBApplication;
import nodomain.freeyourgadget.gadgetbridge.database.DBHandler;
import nodomain.freeyourgadget.gadgetbridge.database.DBHelper;
import nodomain.freeyourgadget.gadgetbridge.entities.BaseActivitySummary;
import nodomain.freeyourgadget.gadgetbridge.entities.BaseActivitySummaryDao;
import nodomain.freeyourgadget.gadgetbridge.entities.DaoSession;
import nodomain.freeyourgadget.gadgetbridge.entities.Device;
import nodomain.freeyourgadget.gadgetbridge.entities.User;
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice;
import nodomain.freeyourgadget.gadgetbridge.model.ActivityKind;
import nodomain.freeyourgadget.gadgetbridge.model.ActivitySummaryData;
import nodomain.freeyourgadget.gadgetbridge.model.ActivitySummaryEntries;
import nodomain.freeyourgadget.gadgetbridge.service.devices.samsung.gear.sap.SapExerciseRecords;

/** Standard workout summaries, keyed by the Samsung source UUID in compact raw summary data. */
public final class GearS3ExerciseImporter {
    private static final String SOURCE = "gear-s3-exercise-v1";

    private GearS3ExerciseImporter() { }

    /**
     * Maps Samsung Health exercise types (SportTypeConstants) to Gadgetbridge activity kinds.
     * Unmapped or malformed types stay {@link ActivityKind#UNKNOWN}.
     */
    public static int activityKind(final Long samsungType) {
        if (samsungType == null || samsungType < Integer.MIN_VALUE || samsungType > Integer.MAX_VALUE) {
            return ActivityKind.UNKNOWN.getCode();
        }
        switch (samsungType.intValue()) {
            case 1001: return ActivityKind.WALKING.getCode();
            case 1002: return ActivityKind.RUNNING.getCode();
            case 11007: return ActivityKind.CYCLING.getCode();

            case 13001: return ActivityKind.HIKING.getCode();
            case 13002: return ActivityKind.ROCK_CLIMBING.getCode();
            case 13003: return ActivityKind.HIKING.getCode(); // backpacking
            case 13004: return ActivityKind.CYCLING.getCode(); // mountain biking
            case 13005: return ActivityKind.ORIENTEERING.getCode();

            case 14001: return ActivityKind.SWIMMING.getCode();
            case 14002: return ActivityKind.AEROBIC_EXERCISE.getCode(); // aquarobics
            case 14003: return ActivityKind.CANOEING.getCode();
            case 14004: return ActivityKind.SAILING.getCode();
            case 14005: return ActivityKind.SCUBA_DIVING.getCode();
            case 14006: return ActivityKind.SWIMMING_OPENWATER.getCode(); // snorkeling
            case 14007: return ActivityKind.KAYAKING.getCode();
            case 14008: return ActivityKind.KITESURFING.getCode();
            case 14009: return ActivityKind.RAFTING.getCode();
            case 14010: return ActivityKind.ROWING.getCode();
            case 14011: return ActivityKind.WINDSURFING.getCode();
            case 14012: return ActivityKind.SAILING.getCode(); // yachting
            case 14013: return ActivityKind.WATER_SKIING.getCode();

            case 15001: return ActivityKind.STAIR_STEPPER.getCode(); // step machine
            case 15002: return ActivityKind.STRENGTH_TRAINING.getCode(); // weight machine
            case 15003: return ActivityKind.INDOOR_CYCLING.getCode(); // exercise bike
            case 15004: return ActivityKind.ROWING_MACHINE.getCode();
            case 15005: return ActivityKind.TREADMILL.getCode();
            case 15006: return ActivityKind.ELLIPTICAL_TRAINER.getCode();

            case 16001: return ActivityKind.CROSS_COUNTRY_SKIING.getCode();
            case 16002: return ActivityKind.SKIING.getCode();
            case 16003: return ActivityKind.ICE_SKATING.getCode(); // ice dancing
            case 16004: return ActivityKind.ICE_SKATING.getCode();
            case 16006: return ActivityKind.ICE_HOCKEY.getCode();
            case 16007: return ActivityKind.SNOWBOARDING.getCode();
            case 16008: return ActivityKind.SKIING.getCode(); // alpine skiing
            case 16009: return ActivityKind.SNOWSHOE.getCode();

            case 2001: return ActivityKind.BASEBALL.getCode();
            case 2002: return ActivityKind.SOFTBALL.getCode();
            case 2003: return ActivityKind.CRICKET.getCode();
            case 3001: return ActivityKind.GOLF.getCode();
            case 3003: return ActivityKind.BOWLING.getCode();
            case 4001: return ActivityKind.HOCKEY.getCode(); // field hockey
            case 4002: return ActivityKind.RUGBY.getCode();
            case 4003: return ActivityKind.BASKETBALL.getCode();
            case 4004: return ActivityKind.SOCCER.getCode(); // football
            case 4005: return ActivityKind.HANDBALL.getCode();
            case 4006: return ActivityKind.AMERICAN_FOOTBALL.getCode();
            case 5001: return ActivityKind.VOLLEYBALL.getCode();
            case 5002: return ActivityKind.BEACH_VOLLEYBALL.getCode();
            case 6001: return ActivityKind.SQUASH.getCode();
            case 6002: return ActivityKind.TENNIS.getCode();
            case 6003: return ActivityKind.BADMINTON.getCode();
            case 6004: return ActivityKind.TABLE_TENNIS.getCode();
            case 6005: return ActivityKind.RACQUETBALL.getCode();
            case 7002: return ActivityKind.BOXING.getCode();
            case 7003: return ActivityKind.MARTIAL_ARTS.getCode();
            case 8001: return ActivityKind.BALLET.getCode();
            case 8002: return ActivityKind.DANCE.getCode();
            case 8003: return ActivityKind.DANCE.getCode(); // ballroom dance
            case 9001: return ActivityKind.PILATES.getCode();
            case 9002: return ActivityKind.YOGA.getCode();

            case 10001: return ActivityKind.FLEXIBILITY.getCode(); // stretching
            case 10002: return ActivityKind.JUMP_ROPING.getCode(); // skipping
            case 10003: return ActivityKind.HULA_HOOPING.getCode();
            case 10004: return ActivityKind.PUSH_UPS.getCode();
            case 10005: return ActivityKind.PULL_UPS.getCode();
            case 10006: return ActivityKind.SIT_UPS.getCode();
            case 10007: return ActivityKind.CROSSFIT.getCode(); // circuit training
            case 10008: return ActivityKind.HIIT.getCode(); // mountain climber
            case 10009: return ActivityKind.HIIT.getCode(); // star jump
            case 10010: return ActivityKind.BURPEE.getCode();
            case 10011: // bench press
            case 10012: // squat
            case 10013: // lunge
            case 10014: // leg press
            case 10015: // leg extension
            case 10016: // leg curl
            case 10017: // back extension
            case 10018: // lat pull-down
            case 10019: // deadlift
            case 10020: // shoulder press
            case 10021: // front raise
            case 10022: // lateral raise
            case 10023: // crunch
            case 10024: // leg raise
            case 10025: // plank
            case 10026: // arm curl
            case 10027: return ActivityKind.STRENGTH_TRAINING.getCode(); // arm extension

            case 11001: return ActivityKind.INLINE_SKATING.getCode();
            case 11002: return ActivityKind.HANG_GLIDING.getCode();
            case 11004: return ActivityKind.ARCHERY.getCode();
            case 11005: return ActivityKind.HORSE_RIDING.getCode();
            case 11008: return ActivityKind.ULTIMATE_DISC.getCode(); // frisbee
            case 11009: return ActivityKind.ROLLER_SKATING.getCode();
            case 12001: return ActivityKind.AEROBIC_EXERCISE.getCode();
            default: return ActivityKind.UNKNOWN.getCode();
        }
    }

    @NonNull
    public static ActivitySummaryData summaryData(final SapExerciseRecords.Record record) {
        final ActivitySummaryData data = new ActivitySummaryData();
        data.add(ActivitySummaryEntries.ACTIVE_SECONDS, record.durationMs / 1000.0,
                ActivitySummaryEntries.UNIT_SECONDS, true);
        add(data, ActivitySummaryEntries.CALORIES_BURNT, record.number("calorie"), ActivitySummaryEntries.UNIT_KCAL);
        add(data, ActivitySummaryEntries.CALORIES_TOTAL, record.number("total_calorie"), ActivitySummaryEntries.UNIT_KCAL);
        add(data, ActivitySummaryEntries.DISTANCE_METERS, record.number("distance"), ActivitySummaryEntries.UNIT_METERS);
        add(data, ActivitySummaryEntries.SPEED_AVG, record.number("mean_speed"), ActivitySummaryEntries.UNIT_METERS_PER_SECOND);
        add(data, ActivitySummaryEntries.SPEED_MAX, record.number("max_speed"), ActivitySummaryEntries.UNIT_METERS_PER_SECOND);
        add(data, ActivitySummaryEntries.HR_AVG, record.number("mean_heart_rate"), ActivitySummaryEntries.UNIT_BPM);
        add(data, ActivitySummaryEntries.HR_MIN, record.number("min_heart_rate"), ActivitySummaryEntries.UNIT_BPM);
        add(data, ActivitySummaryEntries.HR_MAX, record.number("max_heart_rate"), ActivitySummaryEntries.UNIT_BPM);

        final Double count = record.number("count");
        final Double countType = record.number("count_type");
        if (count != null && countType != null) {
            // Field 30001 contains stride, not step count.
            if (countType == 30001) add(data, ActivitySummaryEntries.STRIDE_TOTAL, count, ActivitySummaryEntries.UNIT_NONE);
            else if (countType == 30002) add(data, ActivitySummaryEntries.STROKES, count, ActivitySummaryEntries.UNIT_STROKES);
            else if (countType == 30004) add(data, ActivitySummaryEntries.REPETITIONS, count, ActivitySummaryEntries.UNIT_REPS);
            else add(data, "gear_s3_count", count, ActivitySummaryEntries.UNIT_NONE);
        } else if (count != null) add(data, "gear_s3_count", count, ActivitySummaryEntries.UNIT_NONE);
        add(data, "gear_s3_count_type", countType, ActivitySummaryEntries.UNIT_NONE);
        add(data, "gear_s3_exercise_type", record.exerciseType == null ? null : record.exerciseType.doubleValue(),
                ActivitySummaryEntries.UNIT_NONE);
        add(data, "gear_s3_source_type", record.number("source_type"), ActivitySummaryEntries.UNIT_NONE);
        add(data, "gear_s3_completion_status", record.number("completion_status"), ActivitySummaryEntries.UNIT_NONE);
        add(data, "gear_s3_hr_sensor_sample_count", record.number("heart_rate_sample_count"), ActivitySummaryEntries.UNIT_NONE);
        return data;
    }

    private static void add(final ActivitySummaryData data, final String key, final Double value, final String unit) {
        if (value != null) data.add(key, value, unit, true);
    }

    /** Store only identity and measured HR points, never the full private CommonSync row. */
    @NonNull
    public static byte[] rawSummary(final SapExerciseRecords.Record record) throws JSONException {
        final JSONObject object = new JSONObject();
        object.put("source", SOURCE);
        object.put("datauuid", record.uuid);
        final JSONArray points = new JSONArray();
        for (final SapExerciseRecords.Point point : record.heartRatePoints) {
            points.put(new JSONArray().put(point.timeMs).put(point.bpm));
        }
        object.put("heart_rate", points);
        return object.toString().getBytes(StandardCharsets.UTF_8);
    }

    public static JSONObject storedData(final BaseActivitySummary summary) {
        final byte[] raw = summary.getRawSummaryData();
        if (raw == null || raw.length == 0 || raw.length > 1_048_576) return null;
        try {
            final JSONObject data = new JSONObject(new String(raw, StandardCharsets.UTF_8));
            return SOURCE.equals(data.optString("source")) ? data : null;
        } catch (final JSONException ignored) {
            return null;
        }
    }

    public static final class Outcome {
        public final int inserted;
        public final int updated;
        public final int unchanged;
        public final boolean success;

        private Outcome(final int inserted, final int updated, final int unchanged, final boolean success) {
            this.inserted = inserted;
            this.updated = updated;
            this.unchanged = unchanged;
            this.success = success;
        }

        public boolean changed() { return inserted + updated > 0; }
    }

    public static Outcome persist(@NonNull final GBDevice device, @NonNull final List<SapExerciseRecords.Record> records) {
        if (records.isEmpty()) return new Outcome(0, 0, 0, true);
        try (DBHandler db = GBApplication.acquireDB()) {
            return persist(db.getDaoSession(), DBHelper.getDevice(device, db.getDaoSession()),
                    DBHelper.getUser(db.getDaoSession()), records);
        } catch (final Exception ignored) {
            return new Outcome(0, 0, 0, false);
        }
    }

    /** Package-visible for database-backed regression tests. */
    static Outcome persist(final DaoSession session, final Device device, final User user,
                           final List<SapExerciseRecords.Record> records) throws JSONException {
        final BaseActivitySummaryDao dao = session.getBaseActivitySummaryDao();
        final Map<String, BaseActivitySummary> existing = new HashMap<>();
        final List<BaseActivitySummary> summaries = dao.queryBuilder()
                .where(BaseActivitySummaryDao.Properties.DeviceId.eq(device.getId()),
                        BaseActivitySummaryDao.Properties.UserId.eq(user.getId())).list();
        for (final BaseActivitySummary summary : summaries) {
            final JSONObject stored = storedData(summary);
            if (stored != null) existing.put(stored.optString("datauuid"), summary);
        }
        int inserted = 0, updated = 0, unchanged = 0;
        for (final SapExerciseRecords.Record record : records) {
            BaseActivitySummary summary = existing.get(record.uuid);
            final boolean isNew = summary == null;
            if (isNew) {
                summary = new BaseActivitySummary();
                summary.setDevice(device);
                summary.setUser(user);
            }
            final byte[] raw = rawSummary(record);
            final String details = summaryData(record).toJson();
            final int kind = activityKind(record.exerciseType);
            if (!isNew && summary.getStartTime().getTime() == record.startMs
                    && summary.getEndTime().getTime() == record.endMs
                    && summary.getActivityKind() == kind
                    && Objects.equals(summary.getSummaryData(), details)
                    && Arrays.equals(summary.getRawSummaryData(), raw)) {
                unchanged++;
                continue;
            }
            summary.setStartTime(new Date(record.startMs));
            summary.setEndTime(new Date(record.endMs));
            summary.setActivityKind(kind);
            summary.setSummaryData(details);
            summary.setRawSummaryData(raw);
            dao.insertOrReplace(summary);
            existing.put(record.uuid, summary);
            if (isNew) inserted++; else updated++;
        }
        return new Outcome(inserted, updated, unchanged, true);
    }
}
