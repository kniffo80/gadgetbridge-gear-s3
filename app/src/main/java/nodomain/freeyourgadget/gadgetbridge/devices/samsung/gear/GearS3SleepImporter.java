package nodomain.freeyourgadget.gadgetbridge.devices.samsung.gear;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import nodomain.freeyourgadget.gadgetbridge.GBApplication;
import nodomain.freeyourgadget.gadgetbridge.database.DBHandler;
import nodomain.freeyourgadget.gadgetbridge.entities.GearS3ActivitySample;
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice;
import nodomain.freeyourgadget.gadgetbridge.model.ActivityKind;
import nodomain.freeyourgadget.gadgetbridge.model.ActivitySample;
import nodomain.freeyourgadget.gadgetbridge.service.devices.samsung.gear.sap.SapPedometerJsonProbe;

/** Converts Samsung sleep-stage intervals into the per-minute samples used by sleep charts. */
public final class GearS3SleepImporter {
    private static final Logger LOG = LoggerFactory.getLogger(GearS3SleepImporter.class);
    private static final long MINUTE_MILLIS = 60_000L;

    private GearS3SleepImporter() {
    }

    @NonNull
    public static List<GearS3ActivitySample> toSamples(
            @NonNull final List<SapPedometerJsonProbe.SleepStageRecord> records) {
        if (records.isEmpty()) return Collections.emptyList();
        final List<GearS3ActivitySample> samples = new ArrayList<>();
        for (final SapPedometerJsonProbe.SleepStageRecord record : records) {
            final ActivityKind kind = stageKind(record.getStage());
            for (long timestamp = record.getStartTimeMs(); timestamp < record.getEndTimeMs();
                 timestamp += MINUTE_MILLIS) {
                final GearS3ActivitySample sample = new GearS3ActivitySample();
                sample.setDatauuid(record.getDatauuid() + ":" + timestamp);
                sample.setTimestamp((int) (timestamp / 1000L));
                sample.setStartTimeMs(timestamp);
                sample.setEndTimeMs(Math.min(timestamp + MINUTE_MILLIS, record.getEndTimeMs()));
                sample.setSteps(0);
                sample.setRawKind(kind.getCode());
                sample.setRawIntensity(ActivitySample.NOT_MEASURED);
                sample.setDistanceCm(0);
                sample.setActiveCalories(0);
                sample.setCount(0);
                sample.setWalkStep(0);
                sample.setRunStep(0);
                sample.setDistance(0.0f);
                sample.setCalorie(0.0f);
                sample.setDuration(0L);
                sample.setSpeed(0.0f);
                samples.add(sample);
            }
        }
        return samples;
    }

    private static ActivityKind stageKind(final int stage) {
        switch (stage) {
            case 40001:
                return ActivityKind.AWAKE_SLEEP;
            case 40003:
                return ActivityKind.DEEP_SLEEP;
            case 40004:
                return ActivityKind.REM_SLEEP;
            case 40002:
            default:
                return ActivityKind.LIGHT_SLEEP;
        }
    }

    /**
     * Sleep and step rows share one row per minute. A minute that already carries steps was
     * spent awake, so the sleep sample must not replace it and drop those steps.
     */
    @NonNull
    static List<GearS3ActivitySample> withoutStepMinutes(@NonNull final List<GearS3ActivitySample> samples,
                                                         @NonNull final Set<Integer> stepTimestamps) {
        if (stepTimestamps.isEmpty()) return samples;
        final List<GearS3ActivitySample> kept = new ArrayList<>(samples.size());
        for (final GearS3ActivitySample sample : samples) {
            if (!stepTimestamps.contains(sample.getTimestamp())) kept.add(sample);
        }
        return kept;
    }

    public static boolean persist(@NonNull final GBDevice device,
                                  @NonNull final List<SapPedometerJsonProbe.SleepStageRecord> records,
                                  @Nullable final Context context) {
        if (records.isEmpty()) return true;
        final List<GearS3ActivitySample> samples = toSamples(records);
        if (samples.isEmpty()) return true;
        try (DBHandler db = GBApplication.acquireDB()) {
            final GearS3ActivitySampleProvider provider =
                    new GearS3ActivitySampleProvider(device, db.getDaoSession());
            int from = Integer.MAX_VALUE;
            int to = Integer.MIN_VALUE;
            for (final GearS3ActivitySample sample : samples) {
                from = Math.min(from, sample.getTimestamp());
                to = Math.max(to, sample.getTimestamp());
            }
            final List<GearS3ActivitySample> sleep =
                    withoutStepMinutes(samples, provider.getStepTimestamps(from, to));
            if (sleep.size() != samples.size()) {
                LOG.info("Gear S3 sleep import skipped {} minutes that already carry steps", samples.size() - sleep.size());
            }
            return provider.persistSamples(sleep, context);
        } catch (final Exception e) {
            LOG.error("Gear S3 sleep import failed", e);
            return false;
        }
    }
}
