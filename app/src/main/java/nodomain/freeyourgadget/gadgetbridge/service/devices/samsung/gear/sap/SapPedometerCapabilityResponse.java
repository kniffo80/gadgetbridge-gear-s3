package nodomain.freeyourgadget.gadgetbridge.service.devices.samsung.gear.sap;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import androidx.core.content.pm.PackageInfoCompat;

import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;

/** Samsung Health capability JSON builders for API999 CommonSync negotiation. */
public final class SapPedometerCapabilityResponse {
    public static final String SAMSUNG_HEALTH_PACKAGE = "com.sec.android.app.shealth";
    public static final String REQUEST = "com.samsung.shealth.REQUEST_CAPABILITY";
    public static final String RESPONSE = "com.samsung.shealth.RESPONSE_CAPABILITY";
    public static final String RICH_REQUEST = "com.samsung.wearable.app.shealth.REQUEST_CAPABILITY";
    public static final String RICH_RESPONSE = "com.samsung.android.app.shealth.RESPONSE_CAPABILITY";

    /**
     * Samsung Health version code advertised to the watch when the real app is absent.
     * Gadgetbridge implements the phone side of the API999 sync itself. A negative version
     * makes the Gear treat health sync as unavailable and it never starts CommonSync, so the
     * watch-facing capability response uses this compatible version instead.
     */
    public static final long COMPATIBLE_SAMSUNG_HEALTH_VERSION = 7006011L;
    /** Wearable-message version we negotiate; the watch then uses it in its CommonSync envelopes. */
    public static final double MESSAGE_VERSION = 5.01d;

    private SapPedometerCapabilityResponse() { }

    public static byte[] managerResponseJson(final Context context) {
        try {
            final long healthVersion = watchHealthVersion(context);
            final JSONObject response = new JSONObject();
            response.put("capability_type", RESPONSE);
            response.put("gear_plugin_version", 0);
            response.put("health_version", healthVersion);
            response.put("os", "android");
            response.put("receiver", "wearable");
            response.put("sender", "wearable_manager");
            response.put("status", "installed");
            // Samsung's three true message_feature claims are not Gadgetbridge capabilities.
            return response.toString().getBytes(StandardCharsets.UTF_8);
        } catch (final JSONException e) {
            throw new IllegalStateException("Unable to encode health manager capability response", e);
        }
    }

    /** Version advertised to the watch; falls back when Samsung Health is not installed. */
    public static long watchHealthVersion(final Context context) {
        final long installed = samsungHealthVersionCode(context);
        return installed > 0 ? installed : COMPATIBLE_SAMSUNG_HEALTH_VERSION;
    }

    /**
     * V4.51 response. Besides the basic health version, mirror the wearable-message,
     * compression and sleep-message capabilities the watch advertises. The V5.01 message
     * settings make the Gear use the compressed base64(gzip(JSON)) CommonSync body that
     * {@link SapPedometerJsonProbe} decodes.
     */
    public static byte[] richResponseJson(final Context context) {
        try {
            final JSONObject config = new JSONObject();
            config.put("os", "android");

            final JSONObject wearableMessage = new JSONObject();
            wearableMessage.put("message_support", true);
            wearableMessage.put("message_version", MESSAGE_VERSION);
            wearableMessage.put("message_compression", true);
            wearableMessage.put("message_compression_format", "gzip");
            wearableMessage.put("message_size", 2000);

            final JSONObject protocolFeature = new JSONObject();
            protocolFeature.put("wearable_messaging", true);
            protocolFeature.put("compression", true);
            protocolFeature.put("wm_body_key", false);
            protocolFeature.put("sync_duration", 30);

            final JSONObject sleepMessage = new JSONObject();
            sleepMessage.put("sleep_message_version", 1000);
            final JSONObject trackerFeature = new JSONObject();
            trackerFeature.put("sleep_message", sleepMessage);

            final JSONObject binning = new JSONObject();
            binning.put("pedometer", 4);
            binning.put("sleep", 10);

            final JSONObject deviceFeature = new JSONObject();
            deviceFeature.put("profile", "com.samsung.health.user_profile");
            deviceFeature.put("pedometer", "com.samsung.shealth.tracker.pedometer_step_count,"
                    + "com.samsung.shealth.tracker.pedometer_event,"
                    + "com.samsung.shealth.tracker.pedometer_recommendation,"
                    + "com.samsung.shealth.tracker.pedometer_day_summary");
            deviceFeature.put("hrm", "com.samsung.shealth.tracker.heart_rate");
            deviceFeature.put("sleep", "com.samsung.shealth.sleep,com.samsung.shealth.sleep_data");
            deviceFeature.put("exercise", "com.samsung.shealth.exercise,"
                    + "com.samsung.shealth.exercise.weather,com.samsung.shealth.exercise.pacesetter");
            deviceFeature.put("floor", "com.samsung.health.floors_climbed,com.samsung.shealth.floor_goal");
            deviceFeature.put("daily_summary", "com.samsung.shealth.daily_activity.goal,"
                    + "com.samsung.shealth.stand_day_summary");

            final JSONObject response = new JSONObject();
            response.put("capability_type", RESPONSE);
            response.put("message_type", RICH_RESPONSE);
            response.put("sender", "shealth");
            response.put("receiver", "wearable");
            response.put("shealth_version", watchHealthVersion(context));
            response.put("protocol_version", 4.51);
            response.put("config", config);
            response.put("wearable_message", wearableMessage);
            response.put("protocol_feature", protocolFeature);
            response.put("tracker_feature", trackerFeature);
            response.put("binning", binning);
            response.put("device_feature", deviceFeature);
            return response.toString().getBytes(StandardCharsets.UTF_8);
        } catch (final JSONException e) {
            throw new IllegalStateException("Unable to encode rich health capability response", e);
        }
    }

    public static boolean isRichCapabilityRequest(final SapPedometerJsonProbe.Result result) {
        return result != null
                && RICH_REQUEST.equals(stringField(result, "message_type"))
                && REQUEST.equals(stringField(result, "capability_type"))
                && "wearable".equals(stringField(result, "sender"))
                && "shealth".equals(stringField(result, "receiver"));
    }

    private static String stringField(final SapPedometerJsonProbe.Result result, final String name) {
        final Object value = result.getTopLevel().get(name);
        return value == null || value == JSONObject.NULL ? null : String.valueOf(value);
    }

    static long samsungHealthVersionCode(final Context context) {
        try {
            final PackageInfo packageInfo = context.getPackageManager().getPackageInfo(SAMSUNG_HEALTH_PACKAGE, 0);
            final long versionCode = PackageInfoCompat.getLongVersionCode(packageInfo);
            return versionCode > 0 ? versionCode : -1;
        } catch (final PackageManager.NameNotFoundException e) {
            return -1;
        }
    }
}
