package org.telegram.utils.server.config;

import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import org.telegram.messenger.FileLog;
import org.telegram.tlgen.*;

final class ConfigFloatImpl extends ConfigEntry implements ConfigFloat {
    private final float defaultValue;
    private final float min;
    private final float max;
    private final AbsentPolicy absentPolicy;
    private volatile float value;

    ConfigFloatImpl(@NonNull String key, float defaultValue, float min, float max, @NonNull AbsentPolicy absentPolicy) {
        super(key);
        this.defaultValue = defaultValue;
        this.min = min;
        this.max = max;
        this.absentPolicy = absentPolicy;
        this.value = defaultValue;
    }

    private float clamp(float v) {
        return Math.max(min, Math.min(max, v));
    }

    @Override
    public float get() {
        return value;
    }

    @Override
    boolean apply(@NonNull SharedPreferences.Editor editor, @NonNull TLGen_JSONValue json) {
        if (!(json instanceof TLGen_JSONValue_jsonNumber)) {
            return false;
        }
        final float number = (float) ((TLGen_JSONValue_jsonNumber) json).value;
        if (Float.isNaN(number) || Float.isInfinite(number)) {
            return false;
        }
        final float newValue = clamp(number);
        if (newValue == value) {
            return false;
        }
        value = newValue;
        editor.putFloat(storageKey(), newValue);
        return true;
    }

    @Override
    boolean applyAbsent(@NonNull SharedPreferences.Editor editor) {
        if (absentPolicy != AbsentPolicy.RESET_TO_DEFAULT || value == defaultValue) {
            return false;
        }
        value = defaultValue;
        editor.remove(storageKey());
        return true;
    }

    @Override
    void load(@NonNull SharedPreferences preferences) {
        try {
            value = clamp(preferences.getFloat(storageKey(), defaultValue));
        } catch (ClassCastException e) {
            FileLog.e(e);
            value = defaultValue;
        }
    }

    @NonNull
    @Override
    public String toString() {
        return key() + "=" + value;
    }
}
