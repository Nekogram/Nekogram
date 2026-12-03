/*
 * This is the source code of Telegram for Android v. 5.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 */

package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.TimeAnimator;
import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ResultReceiver;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.Interpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.core.graphics.Insets;
import androidx.core.math.MathUtils;
import androidx.core.view.NestedScrollingParent;
import androidx.core.view.NestedScrollingParentHelper;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsAnimationCompat;
import androidx.core.view.WindowInsetsCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.utils.LeakDetector;
import org.telegram.messenger.utils.WindowVisibilityManager;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeDescription;
import org.telegram.ui.Components.inset.WindowAnimatedInsetsProvider;
import org.telegram.ui.Components.inset.WindowInsetsStateHolder;
import org.telegram.utils.glass.GlassEngine;

import java.util.ArrayList;

/**
 * The window of the chat attach menu: an edge to edge dialog whose root ({@link #container}) gets the system bars, the
 * cutout and the keyboard from its window insets ({@link SheetInsets}, {@link #keyboardInsets}), and lays the sheet
 * ({@link #containerView}, set by the subclass in its constructor) out at its bottom at the window's full height: the
 * keyboard only moves what sits at the sheet's bottom, never the sheet itself. The root dims what is behind the sheet, closes the sheet on a tap
 * outside of it or when a list inside drags it down far enough, and runs the default close animations.
 */
public abstract class AttachSheetDialog extends Dialog {

    protected int currentAccount = UserConfig.selectedAccount;
    protected final Theme.ResourcesProvider resourcesProvider;

    /** The window's root view; the sheet, the camera views and the dim of menus are its children. */
    public final RootView container;
    /** An empty focusable view: a focus let go lands on it (see clearInputFocus). */
    private final View focusSink;
    /** The sheet itself, at the bottom of {@link #container}. */
    protected ViewGroup containerView;

    protected final GlassEngine glassEngine = new GlassEngine();

    /**
     * The dim behind the sheet: only its alpha (animated with the sheet) is used. The root dims the window's sides of the
     * sheet's column, the sheet the part of its column above its edge (see drawDim): the dim never lies under the sheet.
     */
    protected final Drawable backDrawable = new DimDrawable(this::onDimAlphaChanged);
    protected boolean dimBehind = true;
    protected int dimBehindAlpha = 51;

    /** The sheet's background, drawn by the sheet itself; its padding is the shadow around it. */
    protected final Drawable shadowDrawable;
    protected final int backgroundPaddingTop;
    protected final int backgroundPaddingLeft;

    protected BottomSheet.BottomSheetDelegateInterface delegate;

    protected AnimatorSet currentSheetAnimation;
    /** 1 while the sheet opens, 2 while it closes, 0 otherwise. */
    protected int currentSheetAnimationType;
    protected Interpolator openInterpolator = CubicBezierInterpolator.EASE_OUT_QUINT;

    /** The keyboard is up (its settled inset, see {@link SheetInsets#ime}). */
    protected boolean keyboardVisible;

    /**
     * The keyboard as it moves: the animated IME inset and the in-app keyboard (an emoji panel) requested by the sheet,
     * both measured from the window's bottom. Fed only by the root's insets listener; {@link #onKeyboardFrame} on each
     * change. The keyboard never resizes the sheet: it is always laid out at the window's full height.
     */
    protected final WindowInsetsStateHolder keyboardInsets = new WindowInsetsStateHolder(this::onKeyboardFrame) {
        @Nullable
        @Override
        protected WindowInsetsCompat filterInsets(@Nullable WindowInsetsCompat insets) {
            return insets != null && !hasOwnIme(insets) ? withoutIme(insets) : insets;
        }
    };
    private final WindowAnimatedInsetsProvider keyboardAnimation;

    protected boolean allowNestedScroll = true;
    private boolean allowCustomAnimation = true;
    private boolean canDismissWithTouchOutside = true;

    private boolean focusable;
    /** The window shows the keyboard when it gets the focus (a web view asking for it). */
    private boolean softInputStateVisible;

    private boolean dismissed;
    private Runnable startAnimationRunnable;
    /** The open was due before the window's first insets: it starts as they come. */
    private boolean openWaitsForInsets;
    private int layoutCount;

    private OnDismissListener onHideListener;
    private WindowVisibilityManager windowVisibilityManager;

    public AttachSheetDialog(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context, R.style.TransparentDialog);
        this.resourcesProvider = resourcesProvider;
        if (BuildConfig.DEBUG_PRIVATE_VERSION) {
            LeakDetector.getInstance().add(this);
        }

        final Window window = getWindow();
        AndroidUtilities.enableEdgeToEdge(window);
        // The window spans the whole screen and gets every inset (bars, cutout, keyboard) in the root's listener, it is
        // never resized for them. Below API 30 that takes FLAG_LAYOUT_INSET_DECOR + FLAG_LAYOUT_IN_SCREEN (the dialog
        // theme is floating: without them the window is placed inside the decor's insets), ADJUST_RESIZE while focusable
        // (only then the IME reaches the insets of such a window, see writeSoftInputParams) and the decor's
        // LAYOUT_STABLE | LAYOUT_FULLSCREEN (+ LAYOUT_HIDE_NAVIGATION from 30) set on the root below; those system UI
        // flags are only ever added to (light bars), never written wholesale.
        if (Build.VERSION.SDK_INT >= 30) {
            window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_INSET_DECOR | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        }

        final Rect padding = new Rect();
        shadowDrawable = context.getResources().getDrawable(R.drawable.sheet_shadow_round).mutate();
        shadowDrawable.setColorFilter(new PorterDuffColorFilter(getThemedColor(Theme.key_dialogBackground), PorterDuff.Mode.MULTIPLY));
        shadowDrawable.getPadding(padding);
        backgroundPaddingLeft = padding.left;
        backgroundPaddingTop = padding.top;

        container = new RootView(context);
        focusSink = new View(context);
        container.setClipChildren(false);
        container.setClipToPadding(false);
        if (Build.VERSION.SDK_INT >= 30) {
            container.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        } else {
            container.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
        backDrawable.setAlpha(0);
        ViewCompat.setOnApplyWindowInsetsListener(container, this::applyWindowInsets);
        // after the listener: below API 30 the compat animation is driven from that listener's dispatch
        keyboardAnimation = new WindowAnimatedInsetsProvider(container) {
            @Override
            public void onPrepare(@NonNull WindowInsetsAnimationCompat animation) {
                super.onPrepare(animation);
                if (Build.VERSION.SDK_INT >= 30 && (animation.getTypeMask() & WindowInsetsCompat.Type.ime()) != 0) {
                    // the insets of the keyboard's end come before its animation starts: it counts as moving already
                    // (an order of the platform's animation; below API 30 the compat follow covers that instant)
                    imeAnimationPreparing = true;
                    container.removeCallbacks(clearImeAnimationPreparing);
                    container.postDelayed(clearImeAnimationPreparing, IME_ANIMATION_START_WAIT);
                }
            }

            @NonNull
            @Override
            public WindowInsetsAnimationCompat.BoundsCompat onStart(@NonNull WindowInsetsAnimationCompat animation, @NonNull WindowInsetsAnimationCompat.BoundsCompat bounds) {
                if ((animation.getTypeMask() & WindowInsetsCompat.Type.ime()) != 0) {
                    endImeAnimationPreparing();
                }
                return super.onStart(animation, bounds);
            }

            @Override
            public void onEnd(@NonNull WindowInsetsAnimationCompat animation) {
                if ((animation.getTypeMask() & WindowInsetsCompat.Type.ime()) != 0) {
                    endImeAnimationPreparing();
                }
                super.onEnd(animation);
            }
        };
        keyboardInsets.setupAnimatedInsetsProvider(keyboardAnimation, container);
        keyboardInsets.setUseLastInsetsOnAnimationEnd(true);
    }

    /* Window insets */

    /**
     * The window's insets as the root got them last: the only source of insets of the attach menu. Immutable, a new one
     * on every change; built only in {@link #applyWindowInsets}, from {@link WindowInsetsCompat}.
     */
    public static final class SheetInsets {
        /** Before the first insets: no room anywhere. */
        public static final SheetInsets NONE = new SheetInsets(false, 0, 0, 0, 0, 0, 0, 0, 0);

        /** Whether the window gave its insets yet. */
        public final boolean valid;
        /** The system bars and the cutout at each side: the room the sheet keeps off (without the keyboard). */
        public final int left, top, right, bottom;
        /** The navigation bar's height at the bottom, also while it is hidden. */
        public final int stableNavigationBottom;
        /** The keyboard, measured from the window's bottom (with the navigation bar under it); 0 while it is hidden. */
        public final int ime;
        /** The radii of the screen's rounded bottom corners, 0 on a square screen or below API 31. */
        public final int cornerBottomLeft, cornerBottomRight;

        SheetInsets(boolean valid, int left, int top, int right, int bottom, int stableNavigationBottom, int ime, int cornerBottomLeft, int cornerBottomRight) {
            this.valid = valid;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            this.stableNavigationBottom = stableNavigationBottom;
            this.ime = ime;
            this.cornerBottomLeft = cornerBottomLeft;
            this.cornerBottomRight = cornerBottomRight;
        }

        /** {@code withIme}: the window takes the keyboard; otherwise the keyboard is another window's and is ignored. */
        static SheetInsets of(@NonNull WindowInsetsCompat insets, boolean withIme) {
            final Insets safe = AndroidUtilities.getDefaultWindowInsets(insets, false);
            final int stableNavigation = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.navigationBars()).bottom;
            final int ime = withIme ? insets.getInsets(WindowInsetsCompat.Type.ime()).bottom : 0;
            int cornerLeft = 0, cornerRight = 0;
            if (Build.VERSION.SDK_INT >= 31) {
                final android.view.WindowInsets platform = insets.toWindowInsets();
                if (platform != null) {
                    cornerLeft = RoundedCorners.bottomLeftRadius(platform);
                    cornerRight = RoundedCorners.bottomRightRadius(platform);
                }
            }
            return new SheetInsets(true, safe.left, safe.top, safe.right, safe.bottom, stableNavigation, ime, cornerLeft, cornerRight);
        }

        /** The same room at the sides (the system bars, the cutout, the corners), the keyboard aside. */
        public boolean sameSafeArea(@NonNull SheetInsets other) {
            return valid == other.valid && left == other.left && top == other.top && right == other.right && bottom == other.bottom
                && stableNavigationBottom == other.stableNavigationBottom
                && cornerBottomLeft == other.cornerBottomLeft && cornerBottomRight == other.cornerBottomRight;
        }

        public boolean sameAs(@NonNull SheetInsets other) {
            return sameSafeArea(other) && ime == other.ime;
        }

        /** The screen's rounded corners (API 31): only this class names their type. */
        @RequiresApi(31)
        private static final class RoundedCorners {

            static int bottomLeftRadius(@NonNull android.view.WindowInsets insets) {
                final android.view.RoundedCorner corner = insets.getRoundedCorner(android.view.RoundedCorner.POSITION_BOTTOM_LEFT);
                return corner == null ? 0 : corner.getRadius();
            }

            static int bottomRightRadius(@NonNull android.view.WindowInsets insets) {
                final android.view.RoundedCorner corner = insets.getRoundedCorner(android.view.RoundedCorner.POSITION_BOTTOM_RIGHT);
                return corner == null ? 0 : corner.getRadius();
            }
        }

        @NonNull
        @Override
        public String toString() {
            return "SheetInsets{" + left + "," + top + "," + right + "," + bottom + " nav=" + stableNavigationBottom + " ime=" + ime
                + " corners=" + cornerBottomLeft + "," + cornerBottomRight + (valid ? "" : " none") + "}";
        }
    }

    @NonNull
    private SheetInsets sheetInsets = SheetInsets.NONE;

    @NonNull
    private static WindowInsetsCompat withoutIme(@NonNull WindowInsetsCompat insets) {
        return new WindowInsetsCompat.Builder(insets).setInsets(WindowInsetsCompat.Type.ime(), Insets.NONE).build();
    }

    /**
     * The keyboard as this window counts it: none while the window does not take the keyboard (another window's), and
     * below API 30 none while the compat IME is not thicker than the navigation bar: compat reads the IME as the system
     * window inset over the root's stable one, which lags a dispatch after a rotation; that dispatch shows the new
     * navigation bar as an IME while the stable navigation bar is still at the old side. A real keyboard is always
     * thicker than the navigation bar on whatever side it is.
     */
    private boolean hasOwnIme(@NonNull WindowInsetsCompat insets) {
        if (!focusable) {
            return false;
        }
        if (Build.VERSION.SDK_INT < 30) {
            final int ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            final Insets navigation = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.navigationBars());
            final Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            final int thickness = Math.max(Math.max(navigation.left, navigation.right), Math.max(navigation.bottom,
                Math.max(bars.bottom, Math.max(bars.left, bars.right))));
            return ime > thickness;
        }
        return true;
    }

    @NonNull
    private WindowInsetsCompat applyWindowInsets(@NonNull View v, @NonNull WindowInsetsCompat insets) {
        final SheetInsets old = sheetInsets;
        final SheetInsets next = SheetInsets.of(insets, hasOwnIme(insets));
        final boolean changed = !next.sameAs(old);
        imeChangePredicted = false;
        if (Build.VERSION.SDK_INT < 30 && old.valid && old.ime != next.ime) {
            if (predictedIme >= 0 && next.ime == predictedIme) {
                // the predicted hide came: its motion goes on (or is already) to the same place
                endImePrediction();
                imeChangePredicted = true;
            } else {
                endImePrediction();
                startCompatImeFollow(next.ime > old.ime);
            }
        }
        if (changed) {
            sheetInsets = next;
            keyboardVisible = next.ime > dp(20);
        }
        // after the snapshot: the holder's frame callback reads it; below API 30 the keyboard's motion is the compat
        // follow's (see startCompatImeFollow), the holder takes its inset at once
        if (Build.VERSION.SDK_INT < 30 && old.valid && old.ime != next.ime) {
            keyboardInsets.setInsetsWithoutAnimation(insets);
        } else {
            keyboardInsets.setInsets(insets);
        }
        if (changed) {
            container.requestLayout();
            if (containerView != null) {
                containerView.requestLayout();
            }
            onWindowInsetsChanged(old, next);
            if (!old.valid && startAnimationRunnable == null && openWaitsForInsets) {
                openWaitsForInsets = false;
                scheduleOpenAnimation();
            }
        }
        return WindowInsetsCompat.CONSUMED;
    }

    /**
     * Forgets the insets and the keyboard of the last time the window was shown: a window shown again waits for its new
     * insets, a keyboard of the previous session never moves anything during the open.
     */
    private void resetKeyboardState() {
        sheetInsets = SheetInsets.NONE;
        keyboardVisible = false;
        endCompatImeFollow();
        endImePrediction();
        lastObstruction = 0;
        if (keyboardAnimation != null) {
            keyboardAnimation.resetActiveAnimations();
        }
        endImeAnimationPreparing();
        keyboardInsets.reset();
        onKeyboardStateReset();
        if (container.isAttachedToWindow()) {
            // a window shown again without being added anew gets no dispatch of its own
            container.requestApplyInsets();
        }
    }

    /** The keyboard state was forgotten (see resetKeyboardState): what follows the keyboard goes back to its place. */
    protected void onKeyboardStateReset() {
    }

    /**
     * A list in the sheet dragged down past its top by {@code distance} px, before the sheet moves down with it: returns
     * how much of it the content takes (it moves the list itself, which keeps the finger's tracking by its position).
     */
    protected int onSheetContentDraggedDown(@NonNull View target, int distance) {
        return 0;
    }

    /**
     * The finger is about to move the sheet (its translation): an open animation still writing the same translation
     * has to stop first, the finger is its only writer from now on.
     */
    protected void onSheetDragged() {
    }

    /**
     * A drag of the sheet's content by {@code dy} px (negative: the finger moves down), before the content scrolls by it:
     * returns how much of it is taken (the content does not scroll by that).
     */
    protected int onSheetContentPreScroll(@NonNull View target, int dy) {
        return 0;
    }

    /** The sheet's content is about to fling by {@code velocityY} at the end of a drag: true takes the fling (no fling). */
    protected boolean onSheetContentPreFling(@NonNull View target, float velocityY) {
        return false;
    }

    /** A drag of the sheet's content starts (see onSheetContentPreScroll). */
    protected void onSheetContentDragStart(@NonNull View target) {
    }

    /** Whether {@code target} may take a drag down now (see onSheetContentDraggedDown), also where the sheet stays. */
    protected boolean canSheetContentTakeDragDown(@NonNull View target) {
        return false;
    }

    /** The window's size changed (a rotation, a fold): what follows the window's geometry starts over. */
    protected void onWindowSizeChanged() {
    }

    /** The window insets changed (see {@link #getSheetInsets}); the root and the sheet are already asked to lay out again. */
    protected void onWindowInsetsChanged(@NonNull SheetInsets old, @NonNull SheetInsets insets) {
    }

    /** A frame of the keyboard's motion (or of the in-app keyboard's), see {@link #keyboardInsets}. */
    protected void onKeyboardFrame() {
    }

    /** Whether the keyboard's inset is animating now (another window's keyboard aside). */
    public boolean isKeyboardAnimating() {
        return compatImeFollowing || focusable && (imeAnimationPreparing || keyboardAnimation != null && keyboardAnimation.hasActiveAnimations());
    }

    /**
     * The keyboard's insets animation is prepared and its end insets are dispatched, but it has not started: what waits
     * for the keyboard to stop (an emoji panel it replaces) waits on. An animation that does not start is not waited for
     * longer than this.
     */
    private boolean imeAnimationPreparing;
    private static final long IME_ANIMATION_START_WAIT = 150;
    // a settle skipped while the flag was set waits for a keyboard frame: the fallback gives it one
    private final Runnable clearImeAnimationPreparing = () -> {
        imeAnimationPreparing = false;
        if (!dismissed) {
            onKeyboardFrame();
        }
    };

    private void endImeAnimationPreparing() {
        imeAnimationPreparing = false;
        container.removeCallbacks(clearImeAnimationPreparing);
    }

    /*
     * Below API 30 the keyboard's inset comes in one dispatch, and the compat animation starts a frame or more after it.
     * The panels move from where they are at that dispatch, at once, by an animation of their own (not the state
     * holder's, which with its curve puts them at the target in a frame). The keyboard does not travel there: its window
     * fades in at its place over a short time, so the panels rise with a plain ease-out over about that time (the compat
     * animation's show curve is at its end in a frame, a jump after a busy frame); going down they take the compat
     * animation's hide curve.
     */
    private static final long COMPAT_IME_SHOW_DURATION = 200;
    private static final long COMPAT_IME_HIDE_DURATION = 160;
    private static final Interpolator COMPAT_IME_SHOW = new android.view.animation.DecelerateInterpolator(1.5f);
    private static final Interpolator COMPAT_IME_HIDE = new androidx.interpolator.view.animation.FastOutLinearInInterpolator();
    /**
     * A predicted hide starts about as the keyboard does, a couple of frames after this window handed it the hide (or the
     * Back), and takes about the keyboard's own time to go, so the panels do not drop ahead of it.
     */
    private static final long COMPAT_IME_PREDICTED_DELAY = 32;
    private static final long COMPAT_IME_PREDICTED_DURATION = 180;
    private boolean compatImeFollowing;
    private float compatImeFrom, compatImeFraction;
    @Nullable
    private TimeAnimator compatImeAnimator;
    /** The most a frame advances the compat follow (ms). */
    private static final long COMPAT_IME_MAX_FRAME_STEP = 34;
    /** The keyboard's obstruction the frame callback read last (where the panels are). */
    private float lastObstruction;

    private void startCompatImeFollow(boolean showing) {
        startCompatImeFollow(showing, false);
    }

    /** {@code predicted}: a hide this window predicted (see predictImeHidden), the keyboard has not started yet. */
    private void startCompatImeFollow(boolean showing, boolean predicted) {
        endCompatImeFollow();
        compatImeFollowing = true;
        compatImeFrom = lastObstruction;
        compatImeFraction = 0;
        // a predicted hide waits at its start inside the animation (its frames come from the start: what follows the
        // keyboard's frames sees them, see AttachAlertLayout#onKeyboardTransition)
        final long delay = predicted ? COMPAT_IME_PREDICTED_DELAY : 0;
        final long duration = predicted ? COMPAT_IME_PREDICTED_DURATION : showing ? COMPAT_IME_SHOW_DURATION : COMPAT_IME_HIDE_DURATION;
        final Interpolator interpolator = showing ? COMPAT_IME_SHOW : COMPAT_IME_HIDE;
        // ValueAnimator#getDurationScale is public from Android 13; below, the same scale from the settings
        final float scale = Build.VERSION.SDK_INT >= 33 ? ValueAnimator.getDurationScale() : AndroidUtilities.getAnimatorDurationScale();
        final float total = (delay + duration) * (scale > 0 ? scale : 1f);
        // animations off: to the end on the first frame, as an animator does
        final float step = scale > 0 ? COMPAT_IME_MAX_FRAME_STEP * scale : total;
        final TimeAnimator animator = new TimeAnimator();
        final float[] elapsed = new float[1];
        animator.setTimeListener((a, totalTime, deltaTime) -> {
            if (compatImeAnimator != a) {
                return;
            }
            // by frames, each counted for at most a couple of frame times: a long frame (the dispatch's own
            // traversal) does not take the motion to its end in one step
            elapsed[0] = Math.min(total, elapsed[0] + Math.min(deltaTime, step));
            final float time = elapsed[0] / total * (delay + duration) - delay;
            compatImeFraction = interpolator.getInterpolation(MathUtils.clamp(time / duration, 0f, 1f));
            if (elapsed[0] >= total) {
                compatImeAnimator = null;
                compatImeFollowing = false;
                a.cancel();
            }
            onKeyboardFrame();
        });
        compatImeAnimator = animator;
        animator.start();
    }

    private void endCompatImeFollow() {
        compatImeFollowing = false;
        if (compatImeAnimator != null) {
            final TimeAnimator animator = compatImeAnimator;
            compatImeAnimator = null;
            animator.cancel();
        }
    }

    /** The keyboard's obstruction as the frame callback read it last (where the panels are now). */
    protected float getLastKeyboardObstruction() {
        return lastObstruction;
    }

    /**
     * The keyboard as it covers the window's bottom now (from the window's bottom): the larger of the moving IME and
     * the in-app keyboard. Read once per frame by the frame callback.
     */
    protected float getKeyboardObstruction() {
        float value;
        // the in-app keyboard alone as the holder moves it (its height is 0 from a close's first frame on); while the
        // window still has the IME's inset the holder's value holds the IME too, so the in-app keyboard is its height
        final float inApp = keyboardInsets.isAnimating() && keyboardInsets.inAppViewIsVisible() && sheetInsets.ime == 0
            ? keyboardInsets.getHolderAnimatedImeBottomInset() : keyboardInsets.getInAppKeyboardHeight();
        if (compatImeFollowing) {
            final float to = Math.max(getObstructionImeInset(), inApp);
            value = compatImeFrom + (to - compatImeFrom) * compatImeFraction;
        } else if (predictedIme >= 0) {
            value = Math.max(predictedIme, inApp);
        } else if (Build.VERSION.SDK_INT < 30) {
            // the keyboard's motion was the compat follow's: the compat insets animation (later, slower) is not read
            value = keyboardInsets.getHolderAnimatedImeBottomInset();
        } else if (keyboardInsets.isSystemImeAnimating() && sheetInsets.ime < keyboardInsets.getSystemAnimatedImeBottomInset()) {
            // the keyboard goes down: the system's motion of it frame by frame (the holder's own animation of the same
            // change has a slower start, the panels would trail the keyboard); an in-app keyboard it uncovers holds
            // (an in-app keyboard taller than the IME rises from where the holder has it, not at once to its height)
            value = Math.max(keyboardInsets.getSystemAnimatedImeBottomInset(), Math.min(keyboardInsets.getInAppKeyboardHeight(), keyboardInsets.getHolderAnimatedImeBottomInset()));
        } else {
            value = keyboardInsets.getAnimatedImeBottomInset();
        }
        lastObstruction = value;
        return value;
    }

    /*
     * Below API 30 the keyboard's inset goes only once the keyboard's window is gone (frames after it): a hide this
     * window asks for (or a Back the keyboard takes) is predicted, the panels start down with the keyboard. The prediction
     * is only for the keyboard's obstruction (getKeyboardObstruction, getObstructionImeInset), never for the insets; the
     * keyboard's own inset ends it, a keyboard that stays (the hide was refused, or nothing came in time) takes it back.
     */
    private static final long IME_PREDICTION_TIMEOUT = 400;
    /** A hide the system confirmed waits this long for the keyboard's own inset. */
    private static final long IME_PREDICTION_CONFIRMED_TIMEOUT = 2500;
    /** The keyboard's inset as predicted, -1: none. */
    private int predictedIme = -1;
    /** Counts the predictions: a late result of an earlier hide does not touch a newer one. */
    private int imePredictionGeneration;
    /** A show of the keyboard was asked while the hide is predicted: the hide's own answer no longer extends the wait. */
    private boolean imeShowAsked;
    private final Runnable imePredictionTimeout = () -> {
        if (dismissed) {
            // the sheet is leaving: its panels stay where the hide took them (the next show starts over)
            return;
        }
        if (predictedIme >= 0 && sheetInsets.ime > 0) {
            revertImePrediction();
        } else {
            endImePrediction();
        }
    };

    /** The last change of the keyboard's inset was a predicted hide: what moves with the keyboard is moving already. */
    private boolean imeChangePredicted;

    /** Whether the keyboard's inset that just changed (see onWindowInsetsChanged) had been predicted. */
    protected boolean isImeChangePredicted() {
        return imeChangePredicted;
    }

    /** The keyboard's inset the obstruction goes to: a predicted hide's, else the window's. */
    protected int getObstructionImeInset() {
        return predictedIme >= 0 ? predictedIme : sheetInsets.ime;
    }

    /** Whether a hide may be predicted now (a layout resized by the keyboard waits for the keyboard's own inset). */
    protected boolean allowsImePrediction() {
        return true;
    }

    /**
     * Predicts the keyboard's hide; false: nothing predicted (see the rules above). A Back the keyboard took is a hide
     * (below API 30 it closes the whole keyboard, see confirmBackImeHide): it is taken back only when the system says
     * the keyboard stays, or after the long wait.
     */
    private boolean predictImeHidden(boolean byBack) {
        if (Build.VERSION.SDK_INT >= 30 || predictedIme >= 0 || sheetInsets.ime <= 0 || !focusable || !allowsImePrediction()) {
            return false;
        }
        predictedIme = 0;
        imePredictionGeneration++;
        imeShowAsked = false;
        startCompatImeFollow(false, true);
        armImePredictionTimeout(byBack ? IME_PREDICTION_CONFIRMED_TIMEOUT : IME_PREDICTION_TIMEOUT);
        onImePredictionChanged(false);
        return true;
    }

    private void armImePredictionTimeout(long timeout) {
        AndroidUtilities.cancelRunOnUIThread(imePredictionTimeout);
        AndroidUtilities.runOnUIThread(imePredictionTimeout, timeout);
    }

    /**
     * A show of the keyboard was asked (or a field was tapped) while a hide is predicted: a keyboard that stays sends
     * no inset, so the prediction waits only the short time for the hide's inset.
     */
    public void onImeShowRequested() {
        if (predictedIme >= 0) {
            imeShowAsked = true;
            armImePredictionTimeout(IME_PREDICTION_TIMEOUT);
        }
    }

    /**
     * After the keyboard had a predicted Back: the hide is asked of the system too, so its answer confirms the prediction
     * (or takes it back) however late the keyboard's inset comes.
     */
    private void confirmBackImeHide() {
        if (predictedIme < 0 || container.getWindowToken() == null) {
            return;
        }
        try {
            final InputMethodManager imm = (InputMethodManager) container.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null && !imm.hideSoftInputFromWindow(container.getWindowToken(), 0, new ImeHideResult(this, imePredictionGeneration))
                && !imeShowAsked) {
                // not asked: the keyboard that took the Back is going already, the prediction waits for its inset
                armImePredictionTimeout(IME_PREDICTION_CONFIRMED_TIMEOUT);
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    /** A hide was predicted ({@code visible} false), or taken back (true): what moves with the keyboard starts so. */
    protected void onImePredictionChanged(boolean visible) {
    }

    /** The system's answer to the hide that made prediction {@code generation}. */
    private void onImeHideResult(int generation, int resultCode) {
        // a leaving sheet keeps its panels where the hide took them (see imePredictionTimeout)
        if (dismissed || generation != imePredictionGeneration || predictedIme < 0) {
            return;
        }
        if (resultCode == InputMethodManager.RESULT_UNCHANGED_SHOWN) {
            revertImePrediction();
        } else if ((resultCode == InputMethodManager.RESULT_HIDDEN || resultCode == InputMethodManager.RESULT_UNCHANGED_HIDDEN) && !imeShowAsked) {
            // the keyboard goes: its inset may come late, the prediction waits longer for it (not after a show was asked)
            armImePredictionTimeout(IME_PREDICTION_CONFIRMED_TIMEOUT);
        }
    }

    /** Takes the hide's result to the sheet without holding it (the input method service keeps the receiver). */
    private static final class ImeHideResult extends ResultReceiver {
        private final java.lang.ref.WeakReference<AttachSheetDialog> sheet;
        private final int generation;

        ImeHideResult(AttachSheetDialog sheet, int generation) {
            super(new Handler(Looper.getMainLooper()));
            this.sheet = new java.lang.ref.WeakReference<>(sheet);
            this.generation = generation;
        }

        @Override
        protected void onReceiveResult(int resultCode, Bundle resultData) {
            final AttachSheetDialog sheet = this.sheet.get();
            if (sheet != null) {
                sheet.onImeHideResult(generation, resultCode);
            }
        }
    }

    private void endImePrediction() {
        AndroidUtilities.cancelRunOnUIThread(imePredictionTimeout);
        predictedIme = -1;
        imeShowAsked = false;
    }

    /** The keyboard stayed: the panels go back up to it. */
    private void revertImePrediction() {
        if (predictedIme < 0) {
            return;
        }
        endImePrediction();
        startCompatImeFollow(true);
        onImePredictionChanged(true);
    }

    /**
     * The focus leaves {@code view} without going anywhere that takes the keyboard: below API 28 a cleared focus goes to
     * the window's first focusable view (an edit text, a button), so an empty view takes it there.
     */
    public void clearInputFocus(@Nullable View view) {
        if (view == null || !view.hasFocus()) {
            return;
        }
        if (Build.VERSION.SDK_INT < 28) {
            focusSink.requestFocus();
        } else {
            view.clearFocus();
        }
    }

    /** Every show of the keyboard this sheet's layouts ask for: a predicted hide waits only the short time then. */
    public void showSoftInput(@Nullable View view) {
        if (view == null) {
            return;
        }
        onImeShowRequested();
        AndroidUtilities.showKeyboard(view);
    }

    /** Every hide of the keyboard this sheet asks for: below API 30 the panels start down at once (see predictImeHidden). */
    public void hideSoftInput(@Nullable View view) {
        if (view == null) {
            return;
        }
        try {
            final InputMethodManager imm = (InputMethodManager) view.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm == null || !imm.isActive()) {
                return;
            }
            if (Build.VERSION.SDK_INT < 30 && sheetInsets.ime > 0 && view.getWindowToken() == container.getWindowToken()) {
                final boolean predicted = predictImeHidden(false);
                if (!imm.hideSoftInputFromWindow(view.getWindowToken(), 0, new ImeHideResult(this, imePredictionGeneration)) && predicted) {
                    // not asked (not the keyboard's window): nothing goes
                    revertImePrediction();
                }
            } else {
                imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    /** The window's insets, {@link SheetInsets#NONE} until the first ones came. */
    @NonNull
    public SheetInsets getSheetInsets() {
        return sheetInsets;
    }

    /** The status bar's height, or the cutout's above the sheet; 0 until the first insets (the sheet is not shown yet). */
    public int getSafeInsetTop() {
        return sheetInsets.top;
    }

    /** The navigation bar's height at the bottom (without the keyboard); 0 until the first insets. */
    public int getSafeInsetBottom() {
        return sheetInsets.bottom;
    }

    /** The cutout or the navigation bar at the left. */
    public int getSafeInsetLeft() {
        return sheetInsets.left;
    }

    /** The cutout or the navigation bar at the right. */
    public int getSafeInsetRight() {
        return sheetInsets.right;
    }

    /** The keyboard's inset, measured from the window's bottom (it includes the navigation bar under it). */
    public int getImeInsetBottom() {
        return sheetInsets.ime;
    }

    public boolean isKeyboardVisible() {
        return keyboardVisible;
    }

    /* The window's size, as the root was measured last: the sheet's geometry follows it, not the display's */

    private int windowWidth, windowHeight;

    public int getWindowWidth() {
        return windowWidth;
    }

    public int getWindowHeight() {
        return windowHeight;
    }

    /** The window is wider than tall. */
    public boolean isWindowLandscape() {
        return windowWidth > windowHeight;
    }

    /** A large screen (a tablet, an unfolded foldable): the sheet is a column narrower than the window. */
    public boolean isLargeScreen() {
        return Math.min(windowWidth, windowHeight) >= dp(600);
    }

    /** A phone held sideways: the layouts take less of the height in their half state. */
    public boolean isLandscapeSheet() {
        return !isLargeScreen() && isWindowLandscape();
    }

    /* The root */

    /** The speed of a release down that dismisses the sheet whatever the distance, dp per second. */
    private static final int DISMISS_FLING_DP = 700;
    /** How far the gesture has to move the sheet down for its fling to dismiss it, dp. */
    private static final int DISMISS_FLING_TRAVEL_DP = 24;
    /** The speed of a release up that keeps the sheet whatever the distance (the finger threw it back), dp per second. */
    private static final int KEEP_FLING_DP = 400;

    public class RootView extends FrameLayout implements NestedScrollingParent, Theme.Colorable {

        private final NestedScrollingParentHelper nestedScrollingParentHelper;
        private final Paint backgroundPaint = new Paint();
        private AnimatorSet currentAnimation;
        private boolean maybeStartTracking;
        private int startedTrackingPointerId = -1;

        public RootView(Context context) {
            super(context);
            nestedScrollingParentHelper = new NestedScrollingParentHelper(this);
            setWillNotDraw(false);
        }

        @Override
        public void updateColors() {
            onThemeColorsChanged();
        }

        /* Drag to dismiss: a list inside the sheet scrolled past its top moves the sheet down */

        @Override
        public boolean onStartNestedScroll(@NonNull View child, @NonNull View target, int nestedScrollAxes) {
            // the sheet's content may take a drag down also where the sheet itself stays (see onSheetContentDraggedDown)
            return !dismissed && (allowNestedScroll || canSheetContentTakeDragDown(target)) && nestedScrollAxes == ViewCompat.SCROLL_AXIS_VERTICAL;
        }

        /**
         * The drag started while the sheet's content could take it (see canSheetContentTakeDragDown): it only drains
         * that, the sheet is neither dragged nor dismissed by it; the next drag does that.
         */
        private boolean contentDragGesture;
        /** The accepted gesture stopped the sheet's way back (see animateSheetBack): its end starts it again. */
        private boolean sheetBackInterrupted;
        /** The accepted gesture moved the sheet: only then does its end decide between dismissing and going back. */
        private boolean sheetDraggedInGesture;
        /**
         * The sheet's translation where the gesture took it over (during the open, mid-rise): the dismiss counts only the
         * gesture's own move down from there.
         */
        private float gestureStartTranslation;

        /** The finger moves the sheet now: the first move of a gesture marks where it took the sheet over. */
        private void onGestureMovesSheet() {
            onSheetDragged();
            if (!sheetDraggedInGesture) {
                sheetDraggedInGesture = true;
                gestureStartTranslation = containerView.getTranslationY();
            }
        }

        @Override
        public void onNestedScrollAccepted(@NonNull View child, @NonNull View target, int nestedScrollAxes) {
            nestedScrollingParentHelper.onNestedScrollAccepted(child, target, nestedScrollAxes);
            onSheetContentDragStart(target);
            contentDragGesture = !dismissed && canSheetContentTakeDragDown(target);
            sheetBackInterrupted = false;
            sheetDraggedInGesture = false;
            if (dismissed || !allowNestedScroll) {
                return;
            }
            sheetBackInterrupted = currentAnimation != null;
            cancelCurrentAnimation();
        }

        @Override
        public void onStopNestedScroll(@NonNull View target) {
            nestedScrollingParentHelper.onStopNestedScroll(target);
            if (contentDragGesture) {
                contentDragGesture = false;
                // the gesture neither drags nor dismisses the sheet, but it may have stopped its way back: it goes on
                if (sheetBackInterrupted && !dismissed && allowNestedScroll && containerView.getTranslationY() > 0) {
                    animateSheetBack();
                }
                return;
            }
            if (dismissed || !allowNestedScroll) {
                return;
            }
            if (!sheetDraggedInGesture) {
                // a touch that did not move the sheet (a tap, a scroll of the list): an open or a close goes on as it
                // was, a way back that the touch stopped goes on
                if (currentSheetAnimation == null && currentAnimation == null && containerView.getTranslationY() > 0) {
                    animateSheetBack();
                }
                return;
            }
            checkDismiss();
        }

        @Override
        public void onNestedScroll(@NonNull View target, int dxConsumed, int dyConsumed, int dxUnconsumed, int dyUnconsumed) {
            if (dismissed) {
                return;
            }
            if (dyUnconsumed < 0 && containerView.getTranslationY() == 0) {
                // what the sheet's content takes of a drag down goes first
                dyUnconsumed += Math.max(0, Math.min(-dyUnconsumed, onSheetContentDraggedDown(target, -dyUnconsumed)));
            }
            if (!allowNestedScroll || contentDragGesture) {
                return;
            }
            cancelCurrentAnimation();
            if (dyUnconsumed != 0) {
                onGestureMovesSheet();
                containerView.setTranslationY(Math.max(0, containerView.getTranslationY() - dyUnconsumed));
                invalidate();
            }
        }

        @Override
        public void onNestedPreScroll(@NonNull View target, int dx, int dy, @NonNull int[] consumed) {
            if (!dismissed && dy != 0) {
                final int taken = onSheetContentPreScroll(target, dy);
                if (taken != 0) {
                    consumed[1] = taken;
                    return;
                }
            }
            if (dismissed || !allowNestedScroll) {
                return;
            }
            cancelCurrentAnimation();
            final float translationY = containerView.getTranslationY();
            if (translationY > 0 && dy > 0) {
                consumed[1] = dy;
                onGestureMovesSheet();
                containerView.setTranslationY(Math.max(0, containerView.getTranslationY() - dy));
                invalidate();
            }
        }

        @Override
        public boolean onNestedFling(@NonNull View target, float velocityX, float velocityY, boolean consumed) {
            return false;
        }

        @Override
        public boolean onNestedPreFling(@NonNull View target, float velocityX, float velocityY) {
            return !dismissed && onSheetContentPreFling(target, velocityY);
        }

        @Override
        public int getNestedScrollAxes() {
            return nestedScrollingParentHelper.getNestedScrollAxes();
        }

        /**
         * At the drag's release: dismisses the sheet the gesture moved down by at least 0.8 cm from where it took it
         * over, or flung down (DISMISS_FLING_DP) after moving it by DISMISS_FLING_TRAVEL_DP; a fling up (KEEP_FLING_DP)
         * keeps it whatever the distance, and a cancelled gesture is never a fling. Otherwise it goes back.
         */
        private void checkDismiss() {
            final float travel = containerView.getTranslationY() - gestureStartTranslation;
            final float threshold = AndroidUtilities.getPixelsInCM(0.8f, false);
            final float velocity = getDragVelocityY();
            final boolean dismissByFling = !dragGestureCancelled && velocity >= AndroidUtilities.dp(DISMISS_FLING_DP)
                && travel >= AndroidUtilities.dp(DISMISS_FLING_TRAVEL_DP);
            if (velocity > -AndroidUtilities.dp(KEEP_FLING_DP) && (travel >= threshold || dismissByFling)) {
                final boolean allowOld = allowCustomAnimation;
                allowCustomAnimation = false;
                dismiss();
                allowCustomAnimation = allowOld;
                if (!dismissed) {
                    // refused (a layout kept it, or a prompt asks first): the sheet is back at rest behind the prompt
                    animateSheetBack();
                }
                return;
            }
            animateSheetBack();
        }

        /** Moves the sheet dragged down back to its place. */
        private void animateSheetBack() {
            final float translationY = containerView.getTranslationY();
            final float threshold = AndroidUtilities.getPixelsInCM(0.8f, false);
            cancelCurrentAnimation();
            maybeStartTracking = false;
            currentAnimation = new AnimatorSet();
            final ValueAnimator invalidateContainer = ValueAnimator.ofFloat(0, 1);
            invalidateContainer.addUpdateListener(a -> invalidate());
            currentAnimation.playTogether(
                ObjectAnimator.ofFloat(containerView, View.TRANSLATION_Y, 0),
                invalidateContainer
            );
            currentAnimation.setDuration((int) (250 * Math.min(1f, Math.max(0, translationY) / threshold)));
            currentAnimation.setInterpolator(CubicBezierInterpolator.DEFAULT);
            currentAnimation.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    if (currentAnimation != null && currentAnimation.equals(animation)) {
                        currentAnimation = null;
                    }
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.startAllHeavyOperations, 512);
                }
            });
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.stopAllHeavyOperations, 512);
            currentAnimation.start();
        }

        private void cancelCurrentAnimation() {
            if (currentAnimation != null) {
                currentAnimation.cancel();
                currentAnimation = null;
            }
        }

        /* Touches: the subclass first, then a tap outside of the sheet; nothing after the dismiss */

        private boolean processTouchEvent(MotionEvent ev) {
            if (dismissed) {
                return false;
            }
            if (onContainerTouchEvent(ev)) {
                return true;
            }
            if (canDismissWithTouchOutside() && ev != null && (ev.getAction() == MotionEvent.ACTION_DOWN || ev.getAction() == MotionEvent.ACTION_MOVE) && !maybeStartTracking && ev.getPointerCount() == 1) {
                if (isTouchOutside(ev.getX(), ev.getY())) {
                    onDismissWithTouchOutside();
                    return true;
                }
                startedTrackingPointerId = ev.getPointerId(0);
                maybeStartTracking = true;
                cancelCurrentAnimation();
            } else if (ev == null || ev.getPointerId(0) == startedTrackingPointerId && (ev.getAction() == MotionEvent.ACTION_CANCEL || ev.getAction() == MotionEvent.ACTION_UP || ev.getAction() == MotionEvent.ACTION_POINTER_UP)) {
                maybeStartTracking = false;
                startedTrackingPointerId = -1;
                // the touch's DOWN stopped the sheet's way back (above): with no open or close running, it goes on
                if (!dismissed && currentAnimation == null && currentSheetAnimation == null && containerView.getTranslationY() > 0) {
                    animateSheetBack();
                }
            }
            return true;
        }

        private boolean isTouchOutside(float x, float y) {
            return isTouchOutsideSheet(x, y);
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            return processTouchEvent(ev);
        }

        @Override
        public void requestDisallowInterceptTouchEvent(boolean disallowIntercept) {
            if (maybeStartTracking) {
                processTouchEvent(null);
            }
            super.requestDisallowInterceptTouchEvent(disallowIntercept);
        }

        @Override
        public boolean dispatchKeyEventPreIme(KeyEvent event) {
            if (super.dispatchKeyEventPreIme(event)) {
                return true;
            }
            if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    if (event.getRepeatCount() == 0) {
                        backDownSeen = true;
                    }
                } else if (event.getAction() == KeyEvent.ACTION_UP) {
                    // the keyboard takes this Back and hides itself (see predictImeHidden); only a Back whose press this
                    // window saw (a popup closed on the press leaves the release to it)
                    if (backDownSeen && !event.isCanceled() && predictImeHidden(true)) {
                        post(AttachSheetDialog.this::confirmBackImeHide);
                    }
                    backDownSeen = false;
                }
            }
            return false;
        }

        private boolean backDownSeen;

        @Override
        public void onWindowFocusChanged(boolean hasWindowFocus) {
            super.onWindowFocusChanged(hasWindowFocus);
            if (!hasWindowFocus) {
                // a release after a focus loss belongs to whoever took the focus
                backDownSeen = false;
            }
        }

        /* Measure and layout: the sheet and the other children above the keyboard */

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int width = MeasureSpec.getSize(widthMeasureSpec);
            final int fullHeight = MeasureSpec.getSize(heightMeasureSpec);
            final boolean sizeChanged = windowWidth != 0 && (windowWidth != width || windowHeight != fullHeight);
            windowWidth = width;
            windowHeight = fullHeight;
            if (sizeChanged) {
                onWindowSizeChanged();
            }

            setMeasuredDimension(width, fullHeight);

            // the keyboard is not in the measure: it only moves what sits at the sheet's bottom (see onKeyboardFrame)
            final int height = fullHeight;
            // the sheet keeps off a navigation bar or a cutout at the side (the window spans under them)
            final int availableWidth = width - getSafeInsetLeft() - getSafeInsetRight();
            final boolean isPortrait = availableWidth < height;
            if (containerView != null) {
                int sheetWidth;
                if (isLargeScreen()) {
                    sheetWidth = (int) Math.min(dp(500), Math.min(width, fullHeight) * 0.8f);
                } else {
                    sheetWidth = isPortrait ? availableWidth : (int) Math.max(availableWidth * 0.8f, Math.min(dp(480), availableWidth));
                }
                // over a host narrower than the window (a pane of a large screen) the sheet is no wider than the host
                if (getSheetAnchor(sheetAnchor) && sheetAnchor.width() < width) {
                    sheetWidth = Math.min(sheetWidth, sheetAnchor.width());
                }
                containerView.measure(
                    MeasureSpec.makeMeasureSpec(sheetWidth + backgroundPaddingLeft * 2, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(height, MeasureSpec.AT_MOST)
                );
            }
            final int childCount = getChildCount();
            for (int i = 0; i < childCount; i++) {
                final View child = getChildAt(i);
                if (child.getVisibility() == GONE || child == containerView) {
                    continue;
                }
                if (!onCustomMeasure(child, width, height)) {
                    measureChildWithMargins(child, MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), 0, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY), 0);
                }
            }
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            layoutCount--;
            if (containerView != null) {
                final int t = (bottom - top) - containerView.getMeasuredHeight();
                final int insetLeft = getSafeInsetLeft();
                int l = insetLeft + ((right - left) - insetLeft - getSafeInsetRight() - containerView.getMeasuredWidth()) / 2;
                if (getSheetAnchor(sheetAnchor) && sheetAnchor.width() < right - left) {
                    // centred on the host, inside the window
                    l = MathUtils.clamp(sheetAnchor.centerX() - containerView.getMeasuredWidth() / 2, 0, Math.max(0, (right - left) - containerView.getMeasuredWidth()));
                }
                containerView.layout(l, t, l + containerView.getMeasuredWidth(), t + containerView.getMeasuredHeight());
            }

            final int count = getChildCount();
            for (int i = 0; i < count; i++) {
                final View child = getChildAt(i);
                if (child.getVisibility() == GONE || child == containerView) {
                    continue;
                }
                if (onCustomLayout(child, left, top, right, bottom)) {
                    continue;
                }
                final FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) child.getLayoutParams();
                final int width = child.getMeasuredWidth();
                final int height = child.getMeasuredHeight();

                int gravity = lp.gravity;
                if (gravity == -1) {
                    gravity = Gravity.TOP | Gravity.LEFT;
                }
                final int childLeft;
                switch (gravity & Gravity.HORIZONTAL_GRAVITY_MASK) {
                    case Gravity.CENTER_HORIZONTAL:
                        childLeft = (right - left - width) / 2 + lp.leftMargin - lp.rightMargin;
                        break;
                    case Gravity.RIGHT:
                        childLeft = right - width - lp.rightMargin;
                        break;
                    case Gravity.LEFT:
                    default:
                        childLeft = lp.leftMargin;
                }
                final int childTop;
                switch (gravity & Gravity.VERTICAL_GRAVITY_MASK) {
                    case Gravity.CENTER_VERTICAL:
                        childTop = (bottom - top - height) / 2 + lp.topMargin - lp.bottomMargin;
                        break;
                    case Gravity.BOTTOM:
                        childTop = (bottom - top) - height - lp.bottomMargin;
                        break;
                    default:
                        childTop = lp.topMargin;
                }
                child.layout(childLeft, childTop, childLeft + width, childTop + height);
            }
            // the sheet opens once it was laid out twice (show() waits for it at most 150 ms)
            if (layoutCount == 0 && startAnimationRunnable != null) {
                final Runnable start = startAnimationRunnable;
                AndroidUtilities.cancelRunOnUIThread(start);
                start.run();
            }
        }

        @Override
        protected void onConfigurationChanged(Configuration newConfig) {
            super.onConfigurationChanged(newConfig);
            requestApplyInsets();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            Bulletin.addDelegate(this, new Bulletin.Delegate() {
                @Override
                public int getTopOffset(int tag) {
                    return getSafeInsetTop();
                }
            });
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            Bulletin.removeDelegate(this);
            resetKeyboardState();
            recycleDragVelocity();
        }

        @Override
        public boolean hasOverlappingRendering() {
            return false;
        }

        /* Drawing: the dim at the sides of the sheet's column (the sheet dims its column above its edge itself) */

        @Override
        protected void onDraw(Canvas canvas) {
            if (containerView == null) {
                return;
            }
            final float left = containerView.getLeft() + backgroundPaddingLeft;
            final float right = containerView.getRight() - backgroundPaddingLeft;
            if (left > 0) {
                drawDim(canvas, 0, 0, left, getMeasuredHeight());
            }
            if (right < getMeasuredWidth()) {
                drawDim(canvas, right, 0, getMeasuredWidth(), getMeasuredHeight());
            }
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            if (containerView == null) {
                return;
            }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O && sheetInsets.ime == 0 && getSafeInsetBottom() > 0) {
                // the navigation bar's buttons can't be dark there: the sheet under them gets a dark bar
                backgroundPaint.setColor(0xff000000);
                canvas.drawRect(0, getMeasuredHeight() - getSafeInsetBottom(), getMeasuredWidth(), getMeasuredHeight(), backgroundPaint);
            }
        }

        @Override
        protected boolean drawChild(Canvas canvas, View child, long drawingTime) {
            try {
                return super.drawChild(canvas, child, drawingTime);
            } catch (Exception e) {
                FileLog.e(e);
            }
            return true;
        }
    }

    /** The dim's alpha, animated with the sheet; it draws nothing itself (see {@link #drawDim}). */
    private static final class DimDrawable extends Drawable {
        private final Runnable onAlphaChanged;
        private int alpha = 255;

        DimDrawable(Runnable onAlphaChanged) {
            this.onAlphaChanged = onAlphaChanged;
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
        }

        @Override
        public void setAlpha(int alpha) {
            if (this.alpha != alpha) {
                this.alpha = alpha;
                onAlphaChanged.run();
            }
        }

        @Override
        public int getAlpha() {
            return alpha;
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private final Paint dimPaint = new Paint();

    /** Draws the dim (black with the animated alpha) over {@code l, t, r, b} of {@code canvas}. */
    protected final void drawDim(@NonNull Canvas canvas, float l, float t, float r, float b) {
        final int alpha = backDrawable.getAlpha();
        if (alpha <= 0 || r <= l || b <= t || AndroidUtilities.makingGlobalBlurBitmap) {
            return;
        }
        dimPaint.setColor(0xFF000000);
        dimPaint.setAlpha(alpha);
        canvas.drawRect(l, t, r, b, dimPaint);
    }

    /** The dim's alpha changed: the root redraws the sides, the sheet the part above its edge. */
    protected void onDimAlphaChanged() {
        container.invalidate();
        if (containerView != null) {
            containerView.invalidate();
        }
    }

    /**
     * A touch at {@code x, y} (the root's coordinates) is outside of the sheet: at a side of its column or above its
     * visible edge (see {@link #getSheetVisibleTop}). The one test of a tap outside. Never while the sheet opens: until
     * it rests, the dim is up before the sheet is where it goes, and a touch there is meant for the sheet (Back still
     * closes it).
     */
    protected final boolean isTouchOutsideSheet(float x, float y) {
        if (containerView == null || isOpening()) {
            return false;
        }
        return x < containerView.getLeft() + backgroundPaddingLeft || x > containerView.getRight() - backgroundPaddingLeft
            || y < containerView.getY() + getSheetVisibleTop();
    }

    private final Rect sheetAnchor = new Rect();

    /**
     * The host's place in the root's coordinates (the view the sheet belongs to, e.g. the chat's pane of a large screen):
     * the sheet is centred on it and no wider than it. False: the window.
     */
    protected boolean getSheetAnchor(@NonNull Rect out) {
        return false;
    }

    /** Where the sheet's visible body starts, in its own coordinates: above it a touch is outside of the sheet. */
    protected float getSheetVisibleTop() {
        return 0;
    }

    /* Window */

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        final Window window = getWindow();
        window.setWindowAnimations(R.style.DialogNoAnimation);
        setContentView(container, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (Theme.getColor(Theme.key_actionBarDefault, null, true) == 0xffffffff) {
            container.setSystemUiVisibility(container.getSystemUiVisibility() | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        containerView.setVisibility(View.INVISIBLE);
        container.addView(containerView, 0, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));
        // where a focus let go lands (see clearInputFocus); last, the children above the sheet keep their order
        focusSink.setFocusable(true);
        focusSink.setFocusableInTouchMode(true);
        focusSink.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        container.addView(focusSink, new FrameLayout.LayoutParams(0, 0));

        final WindowManager.LayoutParams params = window.getAttributes();
        params.width = ViewGroup.LayoutParams.MATCH_PARENT;
        params.height = ViewGroup.LayoutParams.MATCH_PARENT;
        params.gravity = Gravity.TOP | Gravity.LEFT;
        params.dimAmount = 0;
        params.flags &= ~WindowManager.LayoutParams.FLAG_DIM_BEHIND;
        // as the activity window: SHORT_EDGES keeps the window out of a cutout on a long edge (e.g. top in landscape)
        AndroidUtilities.applyEdgeToEdgeLayoutParams(params);
        // as the activity window: the screen's top rate, not the rate of a 30 fps camera preview drawn in this window
        params.preferredRefreshRate = AndroidUtilities.screenMaxRefreshRate;
        window.setAttributes(params);
        writeSoftInputParams();
    }

    /**
     * The only writer of the window's keyboard parameters. The keyboard comes in the insets: from API 30 the window is
     * never resized or panned for it (ADJUST_NOTHING); below 30 the IME reaches the insets of an edge to edge window
     * only with ADJUST_RESIZE (which does not resize such a window). Not focusable, the window leaves the keyboard to
     * the window under it.
     */
    private void writeSoftInputParams() {
        final Window window = getWindow();
        if (window == null) {
            return;
        }
        final WindowManager.LayoutParams params = window.getAttributes();
        // not focusable, the keyboard belongs to another window: below 30 ADJUST_RESIZE would bring it into the insets
        int mode = Build.VERSION.SDK_INT >= 30 || !focusable ? WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING : WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        if (focusable && softInputStateVisible) {
            mode |= WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE;
        }
        int flags = params.flags;
        if (focusable) {
            flags &= ~WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM;
        } else {
            flags |= WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM;
        }
        if (params.softInputMode != mode || params.flags != flags) {
            params.softInputMode = mode;
            params.flags = flags;
            window.setAttributes(params);
        }
    }

    public boolean isFocusable() {
        return focusable;
    }

    /** Whether the window takes the keyboard: without it the keyboard stays with the window under the sheet. */
    public void setFocusable(boolean value) {
        setFocusable(value, false);
    }

    /** {@code showKeyboard}: the window asks for the keyboard as it gets the focus (a web view's field). */
    public void setFocusable(boolean value, boolean showKeyboard) {
        if (focusable == value && softInputStateVisible == (value && showKeyboard)) {
            return;
        }
        final boolean focusChanged = focusable != value;
        focusable = value;
        softInputStateVisible = value && showKeyboard;
        writeSoftInputParams();
        if (focusChanged) {
            // the keyboard counts in the insets only while the window takes it
            container.requestApplyInsets();
        }
    }

    public WindowVisibilityManager.Controller obtainWindowVisibilityController() {
        if (windowVisibilityManager == null) {
            windowVisibilityManager = new WindowVisibilityManager(getWindow());
        }
        return windowVisibilityManager.obtainController();
    }

    /* Open */

    @Override
    public void show() {
        if (!AndroidUtilities.isSafeToShow(getContext())) {
            return;
        }
        super.show();
        writeSoftInputParams();
        resetKeyboardState();
        dismissed = false;
        cancelSheetAnimation();
        backDrawable.setAlpha(0);
        // below the window until the open animation starts (it is invisible meanwhile)
        containerView.setTranslationY(Math.max(containerView.getHeight(), container.getHeight()));
        scheduleOpenAnimation();
    }

    /**
     * The sheet opens once it was laid out twice (or after 150 ms), and never before the window gave its insets: without
     * them nothing of its geometry is known.
     */
    private void scheduleOpenAnimation() {
        if (startAnimationRunnable != null) {
            AndroidUtilities.cancelRunOnUIThread(startAnimationRunnable);
        }
        layoutCount = 2;
        AndroidUtilities.runOnUIThread(startAnimationRunnable = new Runnable() {
            @Override
            public void run() {
                if (startAnimationRunnable != this || dismissed) {
                    return;
                }
                startAnimationRunnable = null;
                if (!sheetInsets.valid) {
                    openWaitsForInsets = true;
                    return;
                }
                startOpenAnimation();
            }
        }, 150);
    }

    private void startOpenAnimation() {
        if (dismissed) {
            return;
        }
        containerView.setVisibility(View.VISIBLE);
        if (!onCustomOpenAnimation()) {
            containerView.setTranslationY(0);
            backDrawable.setAlpha(dimBehind ? dimBehindAlpha : 0);
            if (delegate != null) {
                delegate.onOpenAnimationEnd();
            }
        }
    }

    /**
     * Runs the open animation (the sheet is visible, translated below the screen; the dim is transparent), calling the
     * delegate's onOpenAnimationEnd at its end. Without one (false) the sheet is shown in place at once.
     */
    protected boolean onCustomOpenAnimation() {
        return false;
    }

    /* Close */

    /** The sheet slides down and the dim fades out, then the window goes. */
    @Override
    public void dismiss() {
        if (delegate != null && !delegate.canDismiss()) {
            return;
        }
        if (dismissed) {
            return;
        }
        dismissed = true;
        openWaitsForInsets = false;
        if (onHideListener != null) {
            onHideListener.onDismiss(this);
        }
        cancelSheetAnimation();
        long duration = 0;
        onDismissAnimationStart();
        if (!allowCustomAnimation || !onCustomCloseAnimation()) {
            hideSoftInput(container.findFocus() != null ? container.findFocus() : container);
            currentSheetAnimationType = 2;
            currentSheetAnimation = new AnimatorSet();
            final ArrayList<Animator> animators = new ArrayList<>();
            if (containerView != null) {
                animators.add(ObjectAnimator.ofFloat(containerView, View.TRANSLATION_Y, getContainerViewHeight() + dp(10)));
            }
            animators.add(ObjectAnimator.ofInt(backDrawable, AnimationProperties.COLOR_DRAWABLE_ALPHA, 0));
            currentSheetAnimation.playTogether(animators);
            currentSheetAnimation.setDuration(duration = 250);
            currentSheetAnimation.setInterpolator(CubicBezierInterpolator.EASE_OUT);
            currentSheetAnimation.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    if (currentSheetAnimation != null && currentSheetAnimation.equals(animation)) {
                        currentSheetAnimation = null;
                        currentSheetAnimationType = 0;
                        AndroidUtilities.runOnUIThread(() -> {
                            try {
                                dismissInternal();
                            } catch (Exception e) {
                                FileLog.e(e);
                            }
                        });
                    }
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.startAllHeavyOperations, 512);
                }

                @Override
                public void onAnimationCancel(Animator animation) {
                    if (currentSheetAnimation != null && currentSheetAnimation.equals(animation)) {
                        currentSheetAnimation = null;
                        currentSheetAnimationType = 0;
                    }
                }
            });
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.stopAllHeavyOperations, 512);
            currentSheetAnimation.start();
        }

        final Bulletin bulletin = Bulletin.getVisibleBulletin();
        if (bulletin != null && bulletin.isShowing() && bulletin.hideAfterBottomSheet) {
            if (duration > 0) {
                bulletin.hide((long) (duration * 0.6f));
            } else {
                bulletin.hide();
            }
        }
    }

    /** A faster close after a choice: the sheet slides down, then the hide listener, then the window goes. */
    public void dismissWithButtonClick(int item) {
        if (dismissed) {
            return;
        }
        dismissed = true;
        cancelSheetAnimation();
        currentSheetAnimationType = 2;
        currentSheetAnimation = new AnimatorSet();
        currentSheetAnimation.playTogether(
            ObjectAnimator.ofFloat(containerView, View.TRANSLATION_Y, getContainerViewHeight() + dp(10)),
            ObjectAnimator.ofInt(backDrawable, AnimationProperties.COLOR_DRAWABLE_ALPHA, 0)
        );
        currentSheetAnimation.setDuration(180);
        currentSheetAnimation.setInterpolator(CubicBezierInterpolator.EASE_OUT);
        currentSheetAnimation.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (currentSheetAnimation != null && currentSheetAnimation.equals(animation)) {
                    currentSheetAnimation = null;
                    currentSheetAnimationType = 0;
                    AndroidUtilities.runOnUIThread(() -> {
                        if (onHideListener != null) {
                            onHideListener.onDismiss(AttachSheetDialog.this);
                        }
                        try {
                            dismissInternal();
                        } catch (Exception e) {
                            FileLog.e(e);
                        }
                    });
                }
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.startAllHeavyOperations, 512);
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                if (currentSheetAnimation != null && currentSheetAnimation.equals(animation)) {
                    currentSheetAnimation = null;
                    currentSheetAnimationType = 0;
                }
            }
        });
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.stopAllHeavyOperations, 512);
        currentSheetAnimation.start();
    }

    /**
     * The sheet closes for its window's removal right after, without a close animation: what dismiss runs before its
     * animation runs (the hide listener, onDismissAnimationStart), and an open that has not started never starts. A
     * close that runs already is only stopped.
     */
    protected void beginDismissNow() {
        if (startAnimationRunnable != null) {
            AndroidUtilities.cancelRunOnUIThread(startAnimationRunnable);
            startAnimationRunnable = null;
        }
        openWaitsForInsets = false;
        cancelSheetAnimation();
        if (dismissed) {
            return;
        }
        dismissed = true;
        if (onHideListener != null) {
            onHideListener.onDismiss(this);
        }
        onDismissAnimationStart();
    }

    /** From show() until the open animation ended (or the finger took the sheet over). */
    protected boolean isOpening() {
        return !dismissed && (startAnimationRunnable != null || openWaitsForInsets || currentSheetAnimationType == 1);
    }

    /** Removes the window at once, without an animation. */
    public void dismissInternal() {
        try {
            super.dismiss();
        } catch (Exception e) {
            // not attached to the window manager
            FileLog.e(e, false);
        }
    }

    /** Called when the sheet starts to close, before its close animation. */
    public void onDismissAnimationStart() {
    }

    /** Replaces the default close animation; it ends with {@link #dismissInternal()}. */
    protected boolean onCustomCloseAnimation() {
        return false;
    }

    protected void cancelSheetAnimation() {
        if (currentSheetAnimation != null) {
            currentSheetAnimation.cancel();
            currentSheetAnimation = null;
        }
        currentSheetAnimationType = 0;
    }

    public boolean isDismissed() {
        return dismissed;
    }

    @Override
    public boolean dispatchTouchEvent(@NonNull MotionEvent ev) {
        if (dismissed) {
            return false;
        }
        trackDragVelocity(ev);
        final boolean handled = super.dispatchTouchEvent(ev);
        if (predictedIme >= 0 && ev.getActionMasked() == MotionEvent.ACTION_UP && isTap(ev)) {
            // a tap on a text field shows the keyboard with no call of this sheet's (see onImeShowRequested); the end
            // of a scroll does not
            final View focused = container.findFocus();
            if (focused instanceof android.widget.EditText && isTouchInside(focused, ev)) {
                onImeShowRequested();
            }
        }
        return handled;
    }

    private float touchDownX, touchDownY;
    private VelocityTracker dragVelocity;
    /** The pointer the lists scroll by: the last one down, while it stays down. */
    private int dragPointerId = -1;
    /** The last gesture was cancelled (by the system, not lifted): its speed is not a fling. */
    private boolean dragGestureCancelled;

    private void trackDragVelocity(@NonNull MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                touchDownX = ev.getRawX();
                touchDownY = ev.getRawY();
                dragPointerId = ev.getPointerId(0);
                dragGestureCancelled = false;
                if (dragVelocity == null) {
                    dragVelocity = VelocityTracker.obtain();
                } else {
                    dragVelocity.clear();
                }
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                dragPointerId = ev.getPointerId(ev.getActionIndex());
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if (ev.getPointerId(ev.getActionIndex()) == dragPointerId) {
                    dragPointerId = ev.getPointerId(ev.getActionIndex() == 0 ? 1 : 0);
                }
                break;
            case MotionEvent.ACTION_CANCEL:
                dragGestureCancelled = true;
                break;
        }
        if (dragVelocity != null) {
            // the window's coordinates: the sheet's own moves do not count as the finger's
            dragVelocity.addMovement(ev);
        }
    }

    private void recycleDragVelocity() {
        if (dragVelocity != null) {
            dragVelocity.recycle();
            dragVelocity = null;
        }
        dragPointerId = -1;
    }

    /** The finger's vertical speed (px/s, down is positive) of the last gesture, up to its last event. */
    protected float getDragVelocityY() {
        if (dragVelocity == null) {
            return 0;
        }
        dragVelocity.computeCurrentVelocity(1000);
        return dragPointerId >= 0 ? dragVelocity.getYVelocity(dragPointerId) : dragVelocity.getYVelocity();
    }

    /** The gesture that ends with {@code up} stayed within the touch slop of its down. */
    private boolean isTap(@NonNull MotionEvent up) {
        final float slop = android.view.ViewConfiguration.get(container.getContext()).getScaledTouchSlop();
        final float dx = up.getRawX() - touchDownX, dy = up.getRawY() - touchDownY;
        return dx * dx + dy * dy <= slop * slop;
    }

    private final int[] touchLocation = new int[2];

    private boolean isTouchInside(@NonNull View view, @NonNull MotionEvent ev) {
        view.getLocationOnScreen(touchLocation);
        final float x = ev.getRawX(), y = ev.getRawY();
        return x >= touchLocation[0] && x < touchLocation[0] + view.getWidth() && y >= touchLocation[1] && y < touchLocation[1] + view.getHeight();
    }

    /* Hooks of the root */

    /** Takes a touch of the root before the tap outside check. */
    protected boolean onContainerTouchEvent(MotionEvent event) {
        return false;
    }

    protected boolean canDismissWithTouchOutside() {
        return canDismissWithTouchOutside;
    }

    public void setCanDismissWithTouchOutside(boolean value) {
        canDismissWithTouchOutside = value;
    }

    protected void onDismissWithTouchOutside() {
        dismiss();
    }

    /** Measures a child of the root other than the sheet; {@code height} is the window's. */
    protected boolean onCustomMeasure(View view, int width, int height) {
        return false;
    }

    /** Lays a child of the root other than the sheet out; {@code bottom} is the window's. */
    protected boolean onCustomLayout(View view, int left, int top, int right, int bottom) {
        return false;
    }

    /** Called on every theme color update while the sheet is shown (each frame of a theme animation). */
    public void onThemeColorsChanged() {
    }

    public ArrayList<ThemeDescription> getThemeDescriptions() {
        return null;
    }

    /** Whether a list dragged past its top moves the sheet down (and closes it when dragged far enough). */
    public void setAllowNestedScroll(boolean value) {
        allowNestedScroll = value;
        if (!allowNestedScroll) {
            containerView.setTranslationY(0);
        }
    }

    /* Accessors */

    public void setDelegate(BottomSheet.BottomSheetDelegateInterface delegate) {
        this.delegate = delegate;
    }

    /** Called when the sheet starts to close (before the close animation, before {@code onDismissAnimationStart}). */
    public void setOnHideListener(OnDismissListener listener) {
        onHideListener = listener;
    }

    public RootView getContainer() {
        return container;
    }

    public ViewGroup getSheetContainer() {
        return containerView;
    }

    public ViewGroup getContainerView() {
        return containerView;
    }

    public int getContainerViewHeight() {
        return containerView != null ? containerView.getMeasuredHeight() : 0;
    }

    public Drawable getBackDrawable() {
        return backDrawable;
    }

    public int getBackgroundPaddingTop() {
        return backgroundPaddingTop;
    }

    public int getBackgroundPaddingLeft() {
        return backgroundPaddingLeft;
    }

    public int getSheetAnimationType() {
        return currentSheetAnimationType;
    }

    public int getCurrentAccount() {
        return currentAccount;
    }

    public Theme.ResourcesProvider getResourcesProvider() {
        return resourcesProvider;
    }

    protected int getThemedColor(int key) {
        return Theme.getColor(key, resourcesProvider);
    }
}
