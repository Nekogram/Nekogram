package org.telegram.ui.ActionBar;

import android.graphics.Paint;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;

/**
 * The service fills of one view: its own paints over the {@link ServiceBackground} of its resources provider, at the
 * place of the wallpaper the view sets before drawing. Parts the view draws (buttons, separators, reactions) fill with
 * the view's instance, so no place is shared between views. The background is looked up on every fill: a provider
 * may switch to another one, e.g. on a chat theme change.
 */
public final class ServiceFill {

    private final Paint[] paints = new Paint[ServiceType.values().length];

    {
        for (int i = 0; i < paints.length; i++) {
            paints[i] = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        }
    }

    private @Nullable Theme.ResourcesProvider resourcesProvider;
    private float width, height, x, y;

    public ServiceFill(@Nullable Theme.ResourcesProvider resourcesProvider) {
        this.resourcesProvider = resourcesProvider;
    }

    public void setResourcesProvider(@Nullable Theme.ResourcesProvider resourcesProvider) {
        this.resourcesProvider = resourcesProvider;
    }

    public @NonNull ServiceBackground getBackground() {
        return Theme.getServiceBackground(resourcesProvider);
    }

    /** The wallpaper covers width x height, and the canvas origin is at (x, y) of it: for the next fills. */
    public void setPosition(float width, float height, float x, float y) {
        this.width = width;
        this.height = height;
        this.x = x;
        this.y = y;
    }

    /** The view's paint of the type, set up now; it is set up again by the next call for the type. */
    public @NonNull Paint getPaint(@NonNull ServiceType type, float alpha) {
        final Paint paint = paints[type.ordinal()];
        apply(type, paint, alpha);
        return paint;
    }

    /** Sets up a paint of the caller to fill with the type at the current place; alpha multiplies the type's. */
    public void apply(@NonNull ServiceType type, @NonNull Paint paint, float alpha) {
        getBackground().apply(type, paint, placeWidth(), placeHeight(), x, y, alpha);
    }

    /** As {@link #apply}, without the type's matrix: for callers with a color filter of their own. */
    public void applyRaw(@NonNull ServiceType type, @NonNull Paint paint, float alpha) {
        getBackground().applyRaw(type, paint, placeWidth(), placeHeight(), x, y, alpha);
    }

    /** Before the view has set a place, the wallpaper covers the screen: an empty place cannot be filled. */
    private float placeWidth() {
        return width > 0 ? width : AndroidUtilities.displaySize.x;
    }

    private float placeHeight() {
        return height > 0 ? height : AndroidUtilities.displaySize.y;
    }
}
