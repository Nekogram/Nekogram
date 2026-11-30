package org.telegram.messenger.utils;

import android.content.Context;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.os.SystemClock;
import android.view.Surface;
import android.view.WindowManager;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

/**
 * Reads the device compass (where the phone is physically pointed) and reports it as a heading
 * in degrees clockwise from true north — the same reference the map uses for marker rotation.
 *
 * Google Maps SDK never does this on its own: its "my location" layer only turns the blue dot into
 * a chevron when the fused {@link Location} carries a bearing, which only happens while moving.
 * The magnetometer is never read by the SDK, so the live compass has to be driven by us.
 *
 * Values are reported on the main thread, already low-pass filtered, so they can be fed straight
 * into a marker rotation.
 */
public class CompassHeading implements SensorEventListener {

    public interface Callback {
        void onHeadingChanged(float heading);
    }

    // how fast the filtered value approaches the raw sensor one, in seconds
    private static final float SMOOTHING_TIME = 0.12f;
    // below this change we don't bother the callback
    private static final float MIN_REPORTED_CHANGE = 0.3f;

    private final Callback callback;

    private SensorManager sensorManager;
    private Sensor rotationVectorSensor;
    private Sensor accelerometerSensor;
    private Sensor magneticSensor;
    private boolean started;

    private final float[] rotationMatrix = new float[9];
    private final float[] remappedMatrix = new float[9];
    private final float[] truncatedRotationVector = new float[4];

    private final float[] gravityValues = new float[3];
    private final float[] magneticValues = new float[3];
    private boolean hasGravity;
    private boolean hasMagnetic;

    private float declination;

    private float heading;
    private boolean hasHeading;
    private float reportedHeading;
    private boolean hasReportedHeading;
    private long lastEventTime;

    public CompassHeading(Callback callback) {
        this.callback = callback;
    }

    public static boolean isSupported() {
        try {
            SensorManager sensorManager = (SensorManager) ApplicationLoader.applicationContext.getSystemService(Context.SENSOR_SERVICE);
            if (sensorManager == null) {
                return false;
            }
            return sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null ||
                sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null && sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null;
        } catch (Exception e) {
            FileLog.e(e);
            return false;
        }
    }

    public boolean hasHeading() {
        return hasReportedHeading;
    }

    public float getHeading() {
        return reportedHeading;
    }

    public void start() {
        if (started) {
            return;
        }
        try {
            if (sensorManager == null) {
                sensorManager = (SensorManager) ApplicationLoader.applicationContext.getSystemService(Context.SENSOR_SERVICE);
                if (sensorManager == null) {
                    return;
                }
                rotationVectorSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
                if (rotationVectorSensor == null) {
                    accelerometerSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
                    magneticSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
                }
            }
            if (rotationVectorSensor != null) {
                sensorManager.registerListener(this, rotationVectorSensor, SensorManager.SENSOR_DELAY_GAME);
            } else if (accelerometerSensor != null && magneticSensor != null) {
                sensorManager.registerListener(this, accelerometerSensor, SensorManager.SENSOR_DELAY_GAME);
                sensorManager.registerListener(this, magneticSensor, SensorManager.SENSOR_DELAY_GAME);
            } else {
                return;
            }
            started = true;
            lastEventTime = 0;
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    public void stop() {
        if (!started) {
            return;
        }
        started = false;
        hasGravity = false;
        hasMagnetic = false;
        try {
            sensorManager.unregisterListener(this);
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    /**
     * The compass points at the magnetic north, the map is drawn around the true one: feeding the
     * current position here lets us correct for the local declination between them.
     */
    public void setLocation(Location location) {
        if (location == null) {
            return;
        }
        try {
            GeomagneticField field = new GeomagneticField(
                (float) location.getLatitude(),
                (float) location.getLongitude(),
                (float) location.getAltitude(),
                System.currentTimeMillis()
            );
            declination = field.getDeclination();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (!started) {
            return;
        }
        if (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
            try {
                if (event.values.length > 4) {
                    // some Samsung devices report 5 values and crash getRotationMatrixFromVector on older versions
                    System.arraycopy(event.values, 0, truncatedRotationVector, 0, 4);
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, truncatedRotationVector);
                } else {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values);
                }
            } catch (Exception e) {
                return;
            }
        } else if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            System.arraycopy(event.values, 0, gravityValues, 0, 3);
            hasGravity = true;
            return;
        } else if (event.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD) {
            System.arraycopy(event.values, 0, magneticValues, 0, 3);
            hasMagnetic = true;
            if (!hasGravity || !SensorManager.getRotationMatrix(rotationMatrix, null, gravityValues, magneticValues)) {
                return;
            }
        } else {
            return;
        }

        final int axisX, axisY;
        switch (getDisplayRotation()) {
            case Surface.ROTATION_90:
                axisX = SensorManager.AXIS_Y;
                axisY = SensorManager.AXIS_MINUS_X;
                break;
            case Surface.ROTATION_180:
                axisX = SensorManager.AXIS_MINUS_X;
                axisY = SensorManager.AXIS_MINUS_Y;
                break;
            case Surface.ROTATION_270:
                axisX = SensorManager.AXIS_MINUS_Y;
                axisY = SensorManager.AXIS_X;
                break;
            case Surface.ROTATION_0:
            default:
                axisX = SensorManager.AXIS_X;
                axisY = SensorManager.AXIS_Y;
                break;
        }
        if (!SensorManager.remapCoordinateSystem(rotationMatrix, axisX, axisY, remappedMatrix)) {
            return;
        }

        // Where the device points: the top edge of the screen when it lies flat, the back of the
        // device when it is held upright, like while walking with the map in hand. Both are taken
        // as they fall on the ground — the first column of the matrix is the top edge in world
        // coordinates, the second one is the screen's normal — and simply added up, because
        // whichever of the two the current tilt makes meaningless is also the one that shrinks to
        // nothing. Picking one of them by the tilt angle instead would read a degenerate projection
        // right at the pose the arrow is looked at the most: a device held perfectly upright has no
        // "top edge direction" at all, and the few last digits of the sensor noise become the whole
        // answer — which is exactly what makes the arrow jump around on an emulator, where the pose
        // is exactly vertical and never moves.
        final float east = remappedMatrix[1] - remappedMatrix[2];
        final float north = remappedMatrix[4] - remappedMatrix[5];
        if (east == 0 && north == 0) {
            return;
        }

        final float rawHeading = normalize((float) Math.toDegrees(Math.atan2(east, north)) + declination);
        final long time = SystemClock.elapsedRealtime();
        if (!hasHeading) {
            heading = rawHeading;
            hasHeading = true;
        } else {
            final float dt = lastEventTime == 0 ? 0.02f : Math.min(0.25f, (time - lastEventTime) / 1000.0f);
            final float alpha = 1.0f - (float) Math.exp(-dt / SMOOTHING_TIME);
            heading = normalize(heading + difference(heading, rawHeading) * alpha);
        }
        lastEventTime = time;

        if (!hasReportedHeading || Math.abs(difference(reportedHeading, heading)) >= MIN_REPORTED_CHANGE) {
            reportedHeading = heading;
            hasReportedHeading = true;
            if (callback != null) {
                callback.onHeadingChanged(heading);
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {

    }

    private int getDisplayRotation() {
        try {
            WindowManager manager = (WindowManager) ApplicationLoader.applicationContext.getSystemService(Context.WINDOW_SERVICE);
            if (manager != null && manager.getDefaultDisplay() != null) {
                return manager.getDefaultDisplay().getRotation();
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        return Surface.ROTATION_0;
    }

    private static float normalize(float degrees) {
        degrees %= 360.0f;
        if (degrees < 0) {
            degrees += 360.0f;
        }
        return degrees;
    }

    /** signed shortest way from one angle to another, in (-180; 180] */
    private static float difference(float from, float to) {
        float delta = (to - from) % 360.0f;
        if (delta > 180.0f) {
            delta -= 360.0f;
        } else if (delta <= -180.0f) {
            delta += 360.0f;
        }
        return delta;
    }
}
