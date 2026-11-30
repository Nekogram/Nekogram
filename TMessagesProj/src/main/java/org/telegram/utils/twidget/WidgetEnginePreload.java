package org.telegram.utils.twidget;

import android.content.pm.ApplicationInfo;
import android.util.Log;

import androidx.annotation.RequiresApi;

/**
 * The app zygote's preload (android:zygotePreloadName, Android 10): runs once in the process the widget engine's
 * processes are forked from (WidgetEngineService.Forked), before any of them. Whatever fails here, the zygote goes
 * on: an engine process then loads for itself what is missing.
 */
@RequiresApi(29)
public final class WidgetEnginePreload implements android.app.ZygotePreload {
    @Override
    public void doPreload(ApplicationInfo appInfo) {
        try {
            WidgetEngineService.preload(appInfo.sourceDir);
        } catch (Throwable error) {
            Log.e("WidgetEngine", "app zygote preload failed", error);
        }
    }
}
