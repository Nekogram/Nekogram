package org.telegram.ui.Components;

import android.view.View;

import androidx.annotation.NonNull;

import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.SimpleActionBar;

/**
 * The header of the attach sheet: how much it is shown, whether the sheet is pinned under it, whether the shown layout
 * has one, and its translation with the keyboard. One state for both bars: it shows the glass {@link SimpleActionBar},
 * or the old {@link ActionBar} for the layouts that keep it (the wallet, the rich editor); the other bar stays hidden.
 */
public class ChatAttachAlertHeader {

    public interface Listener {
        /** The header's alpha changed (whichever bar shows it). */
        void onHeaderAlphaChanged(float oldAlpha, float alpha);
    }

    public static final AnimationProperties.FloatProperty<ChatAttachAlertHeader> ALPHA = new AnimationProperties.FloatProperty<ChatAttachAlertHeader>("headerAlpha") {
        @Override
        public void setValue(ChatAttachAlertHeader object, float value) {
            object.setAlpha(value);
        }

        @Override
        public Float get(ChatAttachAlertHeader object) {
            return object.alpha;
        }
    };

    private final ActionBar legacyBar;
    private final SimpleActionBar simpleBar;
    private final Listener listener;

    private float alpha;
    /** How much the half state's band shows the header (its title and pill, not its back button). */
    private float halfShown;
    private boolean pinned;
    // the gallery, the first layout, has one and is not switched to
    private boolean available = true;
    private boolean simple = true;
    private float translationY;

    public ChatAttachAlertHeader(@NonNull ActionBar legacyBar, @NonNull SimpleActionBar simpleBar, @NonNull Listener listener) {
        this.legacyBar = legacyBar;
        this.simpleBar = simpleBar;
        this.listener = listener;
        apply();
    }

    /** How much the header is shown, 0..1. */
    public float getAlpha() {
        return alpha;
    }

    public void setAlpha(float alpha) {
        if (this.alpha == alpha) {
            return;
        }
        final float oldAlpha = this.alpha;
        this.alpha = alpha;
        apply();
        listener.onHeaderAlphaChanged(oldAlpha, alpha);
    }

    public void setHalfShown(float halfShown) {
        if (this.halfShown != halfShown) {
            this.halfShown = halfShown;
            apply();
        }
    }

    /** The sheet is pinned under the header (it shows, or is about to). */
    public boolean isPinned() {
        return pinned;
    }

    public void setPinned(boolean pinned) {
        this.pinned = pinned;
    }

    /** The shown layout has a header at all. */
    public boolean isAvailable() {
        return available;
    }

    public void setAvailable(boolean available) {
        if (this.available != available) {
            this.available = available;
            apply();
        }
    }

    /** The glass header shows it; otherwise the old one (switched while the header is hidden). */
    public boolean isSimple() {
        return simple;
    }

    public void setSimple(boolean simple) {
        if (this.simple != simple) {
            this.simple = simple;
            apply();
        }
    }

    /** How much the glass header is shown: the floating buttons that have a copy in it give way to it. */
    public float getSimpleAlpha() {
        return simple && available ? alpha : 0f;
    }

    public float getTranslationY() {
        return translationY;
    }

    public void setTranslationY(float translationY) {
        if (this.translationY != translationY) {
            this.translationY = translationY;
            legacyBar.setTranslationY(translationY);
            simpleBar.setTranslationY(translationY);
        }
    }

    private void apply() {
        final float legacyAlpha = !simple && available ? alpha : 0f;
        final float simpleAlpha = simple && available ? Math.max(alpha, halfShown) : 0f;
        legacyBar.setAlpha(legacyAlpha);
        legacyBar.setVisibility(legacyAlpha > 0 ? View.VISIBLE : View.INVISIBLE);
        simpleBar.setAlpha(simpleAlpha);
        simpleBar.setVisibility(simpleAlpha > 0 ? View.VISIBLE : View.INVISIBLE);
    }
}
