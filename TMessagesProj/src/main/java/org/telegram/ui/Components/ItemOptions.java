package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.lerp;
import static org.telegram.messenger.LocaleController.getString;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.OverScroller;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BotWebViewVibrationEffect;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DocumentObject;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.INavigationLayout;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Cells.SharedPhotoVideoCell2;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.UserCell;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundColorProvider;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundProvider;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.utils.glass.source.GlassSourceBitmap;
import org.telegram.ui.Components.blur3.utils.Blur3Utils;
import org.telegram.ui.Components.chat.ViewPositionWatcher;
import org.telegram.ui.ContactsActivity;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.Gifts.GiftSheet;
import org.telegram.ui.MainTabsActivity;
import org.telegram.ui.ProfileActivity;
import org.telegram.ui.SettingsActivity;
import org.telegram.ui.Stories.StoriesController;
import org.telegram.ui.Stories.recorder.HintView2;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashSet;

public class ItemOptions {

    public static ItemOptions makeOptions(@NonNull BaseFragment fragment, @NonNull View scrimView) {
        return new ItemOptions(fragment, scrimView, false, true, false);
    }
    public static ItemOptions makeOptions(@NonNull BaseFragment fragment, @NonNull View scrimView, boolean swipeback) {
        return new ItemOptions(fragment, scrimView, swipeback, true, false);
    }
    public static ItemOptions makeOptions(@NonNull BaseFragment fragment, @NonNull View scrimView, boolean swipeback, boolean withoutScrollView) {
        return new ItemOptions(fragment, scrimView, swipeback, !withoutScrollView, false);
    }
    public static ItemOptions makeOptions(@NonNull BaseFragment fragment, @NonNull View scrimView, boolean swipeback, boolean withoutScrollView, boolean shownFromBottom) {
        return new ItemOptions(fragment, scrimView, swipeback, !withoutScrollView, shownFromBottom);
    }

    public static ItemOptions makeOptions(@NonNull ViewGroup container, @NonNull View scrimView) {
        return makeOptions(container, null, scrimView);
    }

    public static ItemOptions makeOptions(@NonNull ViewGroup container, @Nullable Theme.ResourcesProvider resourcesProvider, @NonNull View scrimView) {
        return new ItemOptions(container, resourcesProvider, scrimView, false, false);
    }
    public static ItemOptions makeOptions(@NonNull ViewGroup container, @Nullable Theme.ResourcesProvider resourcesProvider, @NonNull View scrimView, boolean swipeback) {
        return new ItemOptions(container, resourcesProvider, scrimView, swipeback, false);
    }
    public static ItemOptions makeOptions(@NonNull ViewGroup container, @Nullable Theme.ResourcesProvider resourcesProvider, @NonNull View scrimView, boolean swipeback, boolean shownFromBottom) {
        return new ItemOptions(container, resourcesProvider, scrimView, swipeback, shownFromBottom);
    }
    public static ItemOptions makeOptions(@NonNull ViewGroup container, @Nullable Theme.ResourcesProvider resourcesProvider, @NonNull View scrimView, boolean swipeback, boolean shownFromBottom, boolean useScrollView) {
        return new ItemOptions(container, resourcesProvider, scrimView, swipeback, shownFromBottom, useScrollView);
    }

    private ViewGroup container;
    private ViewGroup pointContainer;
    private BaseFragment fragment;
    private Theme.ResourcesProvider resourcesProvider;

    private Context context;
    private View scrimView;
    private Drawable scrimViewBackground;
    private int scrimViewBackgroundShadowColor;
    private int gravity = Gravity.RIGHT;
    private boolean ignoreX;

    private int scrimViewPadding;
    private int scrimViewRoundRadius;

    public ItemOptions setRoundRadius(int r) {
        return setRoundRadius(r, 0);
    }

    public ItemOptions setRoundRadius(int r, int p) {
        scrimViewRoundRadius = r;
        scrimViewPadding = p;
        return this;
    }

    public ActionBarPopupWindow actionBarPopupWindow;
    private GlassSourceBitmap scrimBlur3SourceBitmap;
    private final float[] point = new float[2];

    private Runnable dismissListener;

    private float translateX, translateY;
    private int dimAlpha;
    private boolean drawScrim = true;

    private boolean blur;
    private boolean blurForMenu;
    private boolean longPressSelectionEnabled = true;

    public ItemOptions setLongPressSelectionEnabled(boolean enabled) {
        longPressSelectionEnabled = enabled;
        return this;
    }

    private BlurredBackgroundColorProvider menuGlassColors;

    private static void addMenuGlassPadding(ActionBarPopupWindow.ActionBarPopupWindowLayout layout) {
        layout.setEdgeRowsInset(dp(5));
    }

    /**
     * The look of the glass header's menus (SimpleActionBarMenuOverlay): their colours and radius and the light dim, on
     * the glass of what is under the menu.
     */
    public ItemOptions setMenuGlassLook(BlurredBackgroundColorProvider colors) {
        menuGlassColors = colors;
        blurForMenu = colors != null;
        if (colors != null) {
            dimAlpha = 0x1A;
        }
        return this;
    }

    // [NEWS-ADS] The menu appears from under the lifted card as the card settles (35%..80% of its move): it no longer
    // stands at the card's final edge while the card travels across it. (The popup window ignores moves while it shows.)
    private boolean menuFollowsMovingScrim;
    public ItemOptions menuFollowsMovingScrim() {
        this.menuFollowsMovingScrim = true;
        return this;
    }

    private void followMovingScrim(float t, RectF scrimViewBounds) {
        if (!menuFollowsMovingScrim || !allowMoveScrim || actionBarPopupWindow == null) return;
        final View content = actionBarPopupWindow.getContentView();
        if (content == null) return;
        final float appear = Math.max(0f, Math.min(1f, (t - .35f) / .45f));
        content.setPivotX(0);
        content.setPivotY(menuAboveScrim ? content.getHeight() : 0);
        content.setAlpha(appear);
        final float s = lerp(.94f, 1f, appear);
        content.setScaleX(s);
        content.setScaleY(s);
    }

    private boolean moveScrimNearPlace, menuAboveScrim;
    public ItemOptions moveScrimNearPlace() {
        this.moveScrimNearPlace = true;
        return this;
    }

    // [NEWS-ADS] Closing after the lifted item went away (an ad hidden): the card fades out where it is instead of
    // flying back to a row that is leaving the list, quickly, with the blur.
    private boolean leaveScrimInPlace;
    public ItemOptions leaveScrimInPlace() {
        this.leaveScrimInPlace = true;
        return this;
    }

    // [NEWS-ADS] The blurred menu's corner radius (12dp by default); News uses the header menu's 22dp.
    private int menuGlassRadius;
    public ItemOptions setMenuGlassRadius(int radius) {
        this.menuGlassRadius = radius;
        return this;
    }

    // [NEWS-ADS] A softer shadow under the blurred menu (a share of the glass's own); -1 keeps it.
    private float menuGlassShadowAlpha = -1;
    public ItemOptions setMenuGlassShadowAlpha(float alpha) {
        this.menuGlassShadowAlpha = alpha;
        return this;
    }

    public ItemOptions setBlur(boolean blur, boolean blurForMenu) {
        this.blur = blur;
        this.blurForMenu = blurForMenu;
        return this;
    }

    public ItemOptions setBlur(boolean b) {
        this.blur = b;
        this.blurForMenu = b;
        return this;
    }

    public Context getContext() {
        return context;
    }

    private DimView dimView;
    private ViewTreeObserver.OnPreDrawListener preDrawListener;

    private android.graphics.Rect viewAdditionalOffsets = new android.graphics.Rect();
    private ViewGroup layout;
    private LinearLayout linearLayout;
    private int foregroundIndex;
    private ActionBarPopupWindow.ActionBarPopupWindowLayout lastLayout;

    public boolean swipeback, shownFromBottom, useScrollView;

    private static BaseFragment downFragment(BaseFragment fragment) {
        if (
            fragment instanceof ProfileActivity && ((ProfileActivity) fragment).hasMainTabs ||
            fragment instanceof DialogsActivity && ((DialogsActivity) fragment).hasMainTabs ||
            fragment instanceof ContactsActivity && ((ContactsActivity) fragment).hasMainTabs ||
            fragment instanceof SettingsActivity && ((SettingsActivity) fragment).hasMainTabs
        ) {
            final INavigationLayout layout = fragment.getParentLayout();
            if (layout != null) {
                final BaseFragment lastFragment = layout.getSafeLastFragment();
                if (lastFragment instanceof MainTabsActivity) {
                    return lastFragment;
                }
            }
        }
        return fragment;
    }

    private ItemOptions(BaseFragment fragment, View scrimView, boolean swipeback, boolean useScrollView, boolean shownFromBottom) {
        if (fragment.getContext() == null) {
            return;
        }
        // the screen the menu is of decides on its glass, not the one it is shown over
        final BlurredBackgroundColorProvider menuGlassColors = fragment.getItemOptionsGlassColors();
        fragment = downFragment(fragment);

        this.fragment = fragment;
        this.resourcesProvider = fragment.getResourceProvider();
        this.context = fragment.getContext();
        this.scrimView = scrimView;
        this.dimAlpha = AndroidUtilities.computePerceivedBrightness(Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)) > .705 ? 0x66 : 0x33;
        this.swipeback = swipeback;
        this.useScrollView = useScrollView;
        this.shownFromBottom = shownFromBottom;

        init();
        if (menuGlassColors != null) {
            setMenuGlassLook(menuGlassColors);
        }
    }

    private ItemOptions(ViewGroup container, Theme.ResourcesProvider resourcesProvider, View scrimView, boolean swipeback, boolean shownFromBottom) {
        this(container, resourcesProvider, scrimView, swipeback, shownFromBottom, false);
    }

    private ItemOptions(ViewGroup container, Theme.ResourcesProvider resourcesProvider, View scrimView, boolean swipeback, boolean shownFromBottom, boolean useScrollView) {
        if (container == null || container.getContext() == null) {
            return;
        }

        this.container = container;
        this.resourcesProvider = resourcesProvider;
        this.context = container.getContext();
        this.scrimView = scrimView;
        this.dimAlpha = AndroidUtilities.computePerceivedBrightness(Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)) > .705 ? 0x66 : 0x33;
        this.swipeback = swipeback;
        this.shownFromBottom = shownFromBottom;
        this.useScrollView = useScrollView;

        init();
    }

    // for swipeback

    public static ItemOptions swipeback(ActionBarPopupWindow.ActionBarPopupWindowLayout parentLayout, Theme.ResourcesProvider resourcesProvider) {
        return new ItemOptions(parentLayout, resourcesProvider);
    }

    private ItemOptions(ActionBarPopupWindow.ActionBarPopupWindowLayout parentLayout, Theme.ResourcesProvider resourcesProvider) {
        this.context = parentLayout.getContext();
        this.linearLayout = new LinearLayout(context);
        this.linearLayout.setOrientation(LinearLayout.VERTICAL);
        this.resourcesProvider = resourcesProvider;
    }

    private void init() {
        lastLayout = new ActionBarPopupWindow.ActionBarPopupWindowLayout(context, R.drawable.popup_fixed_alert4, resourcesProvider, (swipeback ? ActionBarPopupWindow.ActionBarPopupWindowLayout.FLAG_USE_SWIPEBACK : 0) | (shownFromBottom ? ActionBarPopupWindow.ActionBarPopupWindowLayout.FLAG_SHOWN_FROM_BOTTOM : 0) | (!useScrollView ? ActionBarPopupWindow.ActionBarPopupWindowLayout.FLAG_DONT_USE_SCROLLVIEW : 0)) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                if (this == layout && maxHeight > 0) {
                    heightMeasureSpec = MeasureSpec.makeMeasureSpec(Math.min(maxHeight, MeasureSpec.getSize(heightMeasureSpec)), MeasureSpec.getMode(heightMeasureSpec));
                }
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            }
        };
        lastLayout.setDispatchKeyEventListener(keyEvent -> {
            if (keyEvent.getKeyCode() == KeyEvent.KEYCODE_BACK && keyEvent.getRepeatCount() == 0 && actionBarPopupWindow != null && actionBarPopupWindow.isShowing()) {
                dismiss();
            }
        });
        layout = lastLayout;
    }

    public ItemOptions makeSwipeback() {
        ItemOptions options = new ItemOptions(lastLayout, resourcesProvider);
        options.foregroundIndex = lastLayout.addViewToSwipeBack(options.linearLayout);
        return options;
    }

    public LinearLayout getLinearLayout() {
        return linearLayout;
    }

    public void openSwipeback(ItemOptions options) {
        dontDismiss();
        lastLayout.getSwipeBack().openForeground(options.foregroundIndex);
    }

    public void closeSwipeback() {
        dontDismiss();
        lastLayout.getSwipeBack().closeForeground();
    }

    private boolean overridenSwipebackGravity;
    public ItemOptions setSwipebackGravity(boolean right, boolean bottom) {
        overridenSwipebackGravity = true;
        lastLayout.swipeBackGravityRight = right;
        lastLayout.swipeBackGravityBottom = bottom;
        return this;
    }

    private boolean scaleOut;
    public ItemOptions setScaleOut(boolean scaleOut) {
        this.scaleOut = scaleOut;
        return this;
    }

    public ItemOptions ignoreX() {
        ignoreX = true;
        return this;
    }

    public ItemOptions addIf(boolean condition, int iconResId, CharSequence text, boolean isRed, Runnable onClickListener) {
        if (!condition) {
            return this;
        }
        return add(iconResId, text, isRed, onClickListener);
    }

    public ItemOptions addIf(boolean condition, int iconResId, CharSequence text, Runnable onClickListener) {
        if (!condition) {
            return this;
        }
        return add(iconResId, text, Theme.key_actionBarDefaultSubmenuItemIcon, Theme.key_actionBarDefaultSubmenuItem, onClickListener);
    }

    public ItemOptions addIf(boolean condition, int iconResId, Drawable iconDrawable, CharSequence text, Runnable onClickListener) {
        if (!condition) {
            return this;
        }
        return add(iconResId, iconDrawable, text, Theme.key_actionBarDefaultSubmenuItemIcon, Theme.key_actionBarDefaultSubmenuItem, onClickListener);
    }

    public ItemOptions add(CharSequence text, Runnable onClickListener) {
        return add(0, text, false, onClickListener);
    }

    public ItemOptions add(int iconResId, CharSequence text, Runnable onClickListener) {
        return add(iconResId, text, false, onClickListener);
    }

    public ItemOptions add(int iconResId, CharSequence text, CharSequence subtext, Runnable onClickListener) {
        return add(iconResId, null, text, subtext, Theme.key_actionBarDefaultSubmenuItemIcon, Theme.key_actionBarDefaultSubmenuItem, onClickListener);
    }

    public ItemOptions add(Drawable icon, CharSequence text, Runnable onClickListener) {
        return add(0, icon, text, Theme.key_actionBarDefaultSubmenuItemIcon, Theme.key_actionBarDefaultSubmenuItem, onClickListener);
    }

    public ItemOptions add(int iconResId, CharSequence text, boolean isRed, Runnable onClickListener) {
        return add(iconResId, text, isRed ? Theme.key_text_RedRegular : Theme.key_actionBarDefaultSubmenuItemIcon, isRed ? Theme.key_text_RedRegular : Theme.key_actionBarDefaultSubmenuItem, onClickListener);
    }

    public ItemOptions add(int iconResId, CharSequence text, int color, Runnable onClickListener) {
        return add(iconResId, text, color, color, onClickListener);
    }

    public ItemOptions add(int iconResId, CharSequence text, int iconColorKey, int textColorKey, Runnable onClickListener) {
        return add(iconResId, null, text, iconColorKey, textColorKey, onClickListener);
    }

    public ItemOptions add(int iconResId, Drawable iconDrawable, CharSequence text, int iconColorKey, int textColorKey, Runnable onClickListener) {
        return add(iconResId, iconDrawable, text, null, iconColorKey, textColorKey, onClickListener);
    }

    public ItemOptions add(int iconResId, Drawable iconDrawable, CharSequence text, CharSequence subtext, int iconColorKey, int textColorKey, Runnable onClickListener) {
        if (context == null) {
            return this;
        }

        ActionBarMenuSubItem subItem = new ActionBarMenuSubItem(context, false, false, resourcesProvider);
        subItem.setPadding(dp(18), 0, dp(18), 0);
        if (true || iconResId != 0 || iconDrawable != null) {
            subItem.setTextAndIcon(text, iconResId, iconDrawable);
        } else {
            subItem.setText(text);
        }
        if (!TextUtils.isEmpty(subtext)) {
            subItem.setSubtext(subtext);
        }

        if (textColor == null && iconColor == null) {

            subItem.setColorKeys(textColorKey, iconColorKey);

        } else {

            subItem.setColors(textColor != null ? textColor : Theme.getColor(textColorKey, resourcesProvider), iconColor != null ? iconColor : Theme.getColor(iconColorKey, resourcesProvider));

        }
        if (selectorColor != null) {
            subItem.setSelectorColor(selectorColor);
        } else {
            subItem.setSelectorColorKey(textColorKey, .12f);
        }

        subItem.setOnClickListener(view1 -> {
            if (onClickListener != null) {
                onClickListener.run();
            }
            if (dismissWithButtons) dismiss();
        });
        if (minWidthDp > 0) {
            subItem.setMinimumWidth(dp(minWidthDp));
            addView(subItem, LayoutHelper.createLinear(minWidthDp, LayoutHelper.WRAP_CONTENT));
        } else {
            addView(subItem, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        return this;
    }

    public ActionBarMenuSubItem add() {
        ActionBarMenuSubItem subItem = new ActionBarMenuSubItem(context, false, false, resourcesProvider);
        add(subItem);
        return subItem;
    }

    public void add(ActionBarMenuSubItem subItem) {
        AndroidUtilities.removeFromParent(subItem);
        subItem.setPadding(dp(18), 0, dp(18), 0);

        if (textColor == null && iconColor == null) {

            subItem.setColorKeys(Theme.key_actionBarDefaultSubmenuItem, Theme.key_actionBarDefaultSubmenuItemIcon);

        } else {

            subItem.setColors(textColor != null ? textColor : Theme.getColor(Theme.key_actionBarDefaultSubmenuItem, resourcesProvider), iconColor != null ? iconColor : Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon, resourcesProvider));

        }
        if (selectorColor != null) {
            subItem.setSelectorColor(selectorColor);
        } else {
            subItem.setSelectorColorKey(Theme.key_actionBarDefaultSubmenuItem, .12f);
        }

        if (minWidthDp > 0) {
            subItem.setMinimumWidth(dp(minWidthDp));
            addView(subItem, LayoutHelper.createLinear(minWidthDp, LayoutHelper.WRAP_CONTENT));
        } else {
            addView(subItem, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }
    }

    public ItemOptions addCheckedIf(boolean condition, boolean checked, CharSequence text, Runnable onClickListener) {
        if (!condition) return this;
        return addChecked(checked, text, onClickListener);
    }

    public ItemOptions addChecked(boolean checked, CharSequence text, Runnable onClickListener) {
        return addChecked(checked, text, onClickListener, null);
    }

    public ItemOptions addChecked(boolean checked, int iconResId, CharSequence text, Runnable onClickListener) {
        return addChecked(checked, iconResId, text, onClickListener, null);
    }
    public ItemOptions addChecked(boolean checked, Drawable icon, CharSequence text, Runnable onClickListener) {
        return addChecked(checked, 0, icon, text, onClickListener, null);
    }


    public ItemOptions addCheckedIf(boolean condition, boolean checked, CharSequence text, Runnable onClickListener, Runnable onLongClickRunnable) {
        if (!condition) return this;
        return addChecked(checked, text, onClickListener, onLongClickRunnable);
    }

    public ItemOptions addChecked(boolean checked, CharSequence text, Runnable onClickListener, Runnable onLongClickRunnable) {
        return addChecked(checked, 0, text, onClickListener, onLongClickRunnable);
    }

    public ItemOptions addChecked(boolean checked, int iconResId, CharSequence text, Runnable onClickListener, Runnable onLongClickRunnable) {
        return addChecked(checked, iconResId, null, text, onClickListener, onLongClickRunnable);
    }
    public ItemOptions addChecked(boolean checked, int iconResId, Drawable icon, CharSequence text, Runnable onClickListener, Runnable onLongClickRunnable) {
        if (context == null) {
            return this;
        }

        final int textColorKey = Theme.key_actionBarDefaultSubmenuItem;
        final int iconColorKey = Theme.key_actionBarDefaultSubmenuItemIcon;

        ActionBarMenuSubItem subItem = new ActionBarMenuSubItem(context, iconResId != 0 || icon != null ? 2 : 1, false, false, resourcesProvider);
        subItem.setPadding(dp(18), 0, dp(18), 0);
        if (icon != null) {
            subItem.setTextAndIcon(text, 0, icon);
        } else if (iconResId != 0) {
            subItem.setTextAndIcon(text, iconResId);
        } else {
            subItem.setText(text);
        }
        subItem.setChecked(checked);

        if (textColor == null && iconColor == null) {

            subItem.setColorKeys(textColorKey, iconColorKey);

        } else {

            subItem.setColors(textColor != null ? textColor : Theme.getColor(textColorKey, resourcesProvider), iconColor != null ? iconColor : Theme.getColor(iconColorKey, resourcesProvider));

        }
        if (selectorColor != null) {
            subItem.setSelectorColor(selectorColor);
        } else {
            subItem.setSelectorColorKey(textColorKey, .12f);
        }

        subItem.setOnClickListener(view1 -> {
            if (onClickListener != null) {
                onClickListener.run();
            }
            if (dismissWithButtons) dismiss();
        });
        if (onLongClickRunnable != null) {
            subItem.setOnLongClickListener(view1 -> {
                if (onLongClickRunnable != null) {
                    onLongClickRunnable.run();
                }
                if (dismissWithButtons) dismiss();
                return true;
            });
        }
        if (minWidthDp > 0) {
            subItem.setMinimumWidth(dp(minWidthDp));
            addView(subItem, LayoutHelper.createLinear(minWidthDp, LayoutHelper.WRAP_CONTENT));
        } else {
            addView(subItem, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        return this;
    }

    public ActionBarMenuSubItem addChecked() {

        final int textColorKey = Theme.key_actionBarDefaultSubmenuItem;
        final int iconColorKey = Theme.key_actionBarDefaultSubmenuItemIcon;

        ActionBarMenuSubItem subItem = new ActionBarMenuSubItem(context, true, false, false, resourcesProvider);
        subItem.setPadding(dp(18), 0, dp(18), 0);

        if (textColor == null && iconColor == null) {

            subItem.setColorKeys(textColorKey, iconColorKey);

        } else {

            subItem.setColors(textColor != null ? textColor : Theme.getColor(textColorKey, resourcesProvider), iconColor != null ? iconColor : Theme.getColor(iconColorKey, resourcesProvider));

        }
        if (selectorColor != null) {
            subItem.setSelectorColor(selectorColor);
        } else {
            subItem.setSelectorColorKey(textColorKey, .12f);
        }

        if (minWidthDp > 0) {
            subItem.setMinimumWidth(dp(minWidthDp));
            addView(subItem, LayoutHelper.createLinear(minWidthDp, LayoutHelper.WRAP_CONTENT));
        } else {
            addView(subItem, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        return subItem;
    }

    public boolean dismissWithButtons = true;
    public ItemOptions setDismissWithButtons(boolean enable) {
        this.dismissWithButtons = enable;
        return this;
    }

    public ItemOptions addBot(TLGen_AttachMenuBot bot, Runnable onClickListener, Runnable onLongClickRunnable) {
        if (context == null) {
            return this;
        }

        final int iconColorKey = Theme.key_actionBarDefaultSubmenuItemIcon;
        final int textColorKey = Theme.key_actionBarDefaultSubmenuItem;

        ActionBarMenuSubItem subItem = new ActionBarMenuSubItem(context, false, false, resourcesProvider);
        subItem.setPadding(dp(18), 0, dp(18), 0);

        CharSequence text;
        if (bot.side_menu_disclaimer_needed) {
            text = TextCell.applyNewSpan(bot.short_name);
        } else {
            text = bot.short_name;
        }

        TLGen_AttachMenuBotIcon botIcon = MediaDataController.getSideAttachMenuBotIcon(bot);
        if (botIcon != null) {
            Drawable svgThumb = DocumentObject.getSvgThumb(botIcon.icon,  Theme.key_emptyListPlaceholder, 1);
            if (svgThumb != null) {
                svgThumb.setColorFilter(new PorterDuffColorFilter(iconColor != null ? iconColor : Theme.getColor(iconColorKey, resourcesProvider), PorterDuff.Mode.SRC_IN));
            }
            subItem.setTextAndIcon(text, ImageLocation.getForDocument(botIcon.icon), "24_24", svgThumb, bot);
            subItem.setImageSize(24, 24);
        } else {
            subItem.setTextAndIcon(text, R.drawable.msg_bot);
        }

        if (textColor == null && iconColor == null) {

            subItem.setColorKeys(textColorKey, iconColorKey);

        } else {

            subItem.setColors(textColor != null ? textColor : Theme.getColor(textColorKey, resourcesProvider), iconColor != null ? iconColor : Theme.getColor(iconColorKey, resourcesProvider));

        }
        subItem.setIconColorImage(iconColor != null ? iconColor : Theme.getColor(iconColorKey, resourcesProvider));
        if (selectorColor != null) {
            subItem.setSelectorColor(selectorColor);
        } else {
            subItem.setSelectorColorKey(textColorKey, .12f);
        }

        subItem.setOnClickListener(view1 -> {
            if (onClickListener != null) {
                onClickListener.run();
            }
            if (dismissWithButtons) dismiss();
        });
        subItem.setOnLongClickListener(view1 -> {
            if (onLongClickRunnable != null) {
                onLongClickRunnable.run();
            }
            if (dismissWithButtons) dismiss();
            return true;
        });

        if (minWidthDp > 0) {
            subItem.setMinimumWidth(dp(minWidthDp));
            addView(subItem, LayoutHelper.createLinear(minWidthDp, LayoutHelper.WRAP_CONTENT));
        } else {
            addView(subItem, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        return this;
    }

    public ItemOptions addChat(TLObject obj, boolean checked, Runnable onClickListener) {
        if (context == null) {
            return this;
        }

        final int textColorKey = Theme.key_actionBarDefaultSubmenuItem;
        final int iconColorKey = Theme.key_actionBarDefaultSubmenuItemIcon;

        ActionBarMenuSubItem subItem = new ActionBarMenuSubItem(context, false, false, resourcesProvider);
        subItem.setPadding(dp(18), 0, dp(18), 0);
        if (obj instanceof TLGen_Chat) {
            TLGen_Chat chat = (TLGen_Chat) obj;
            subItem.setText(chat == null ? "" : chat.title);
            subItem.setSubtext(ChatObject.isChannelAndNotMegaGroup(chat) ? getString(R.string.DiscussChannel) : getString(R.string.AccDescrGroup).toLowerCase());
        } else if (obj instanceof TLGen_User) {
            TLGen_User user = (TLGen_User) obj;
            subItem.setText(UserObject.getUserName(user));
            if (user.id == UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId()) {
                subItem.setSubtext(getString(R.string.VoipGroupPersonalAccount));
            } else if (UserObject.isBot(user)) {
                subItem.setSubtext(getString(R.string.Bot));
            }
        }

        subItem.setClipToPadding(false);
        subItem.textView.setPadding(subItem.checkViewLeft ? (subItem.checkView != null ? dp(43) : 0) : dp(43), 0, subItem.checkViewLeft ? dp(43) : (subItem.checkView != null ? dp(43) : 0), 0);
        BackupImageView imageView = new BackupImageView(context);
        AvatarDrawable avatarDrawable = new AvatarDrawable();
        avatarDrawable.setInfo(obj);
        imageView.setRoundRadius(dp(34));
        imageView.setForUserOrChat(obj, avatarDrawable);
        imageView.setScaleX(checked ? 0.84f : 1.0f);
        imageView.setScaleY(checked ? 0.84f : 1.0f);
        subItem.addView(imageView, LayoutHelper.createFrame(34, 34, Gravity.CENTER_VERTICAL | (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT), -5, 0, -5, 0));

        if (checked) {
            final float strokeWidth = 2;
            View checkView = new View(context);
            final Drawable checkDrawable = Theme.createOutlineCircleDrawable(dp(34), Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider), dp(strokeWidth));
            checkView.setBackground(checkDrawable);
            ThemeBind.drawableColorFilter(checkView, checkDrawable, Theme.key_featuredStickers_addButton, resourcesProvider, PorterDuff.Mode.SRC_IN);
            subItem.addView(checkView, LayoutHelper.createFrame(34 + strokeWidth, 34 + strokeWidth, Gravity.CENTER_VERTICAL | (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT), -5 - strokeWidth / 2.0f, 0, -5, 0));
        }

        if (textColor == null && iconColor == null) {

            subItem.setColorKeys(textColorKey, iconColorKey);

        } else {

            subItem.setColors(textColor != null ? textColor : Theme.getColor(textColorKey, resourcesProvider), iconColor != null ? iconColor : Theme.getColor(iconColorKey, resourcesProvider));

        }
        if (selectorColor != null) {
            subItem.setSelectorColor(selectorColor);
        } else {
            subItem.setSelectorColorKey(textColorKey, .12f);
        }

        subItem.setOnClickListener(view1 -> {
            if (onClickListener != null) {
                onClickListener.run();
            }
            if (dismissWithButtons) dismiss();
        });
        if (minWidthDp > 0) {
            subItem.setMinimumWidth(dp(minWidthDp));
            addView(subItem, LayoutHelper.createLinear(minWidthDp, LayoutHelper.WRAP_CONTENT));
        } else {
            addView(subItem, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        return this;
    }

    public ItemOptions addAccount(int account, boolean checked, Runnable onClickListener) {
        if (context == null) {
            return this;
        }

        final int textColorKey = Theme.key_actionBarDefaultSubmenuItem;
        final int iconColorKey = Theme.key_actionBarDefaultSubmenuItemIcon;

        final TLGen_User user = UserConfig.getInstance(account).getCurrentUser();

        ActionBarMenuSubItem subItem = new ActionBarMenuSubItem(context, false, false, resourcesProvider);
        subItem.setPadding(dp(18), 0, dp(18), 0);
        subItem.setText(UserObject.getUserName(user));

        subItem.setClipToPadding(false);
        subItem.textView.setPadding(subItem.checkViewLeft ? (subItem.checkView != null ? dp(43) : 0) : dp(43), 0, subItem.checkViewLeft ? dp(43) : (subItem.checkView != null ? dp(43) : 0), 0);
        BackupImageView imageView = new BackupImageView(context);
        imageView.getImageReceiver().setCurrentAccount(account);
        AvatarDrawable avatarDrawable = new AvatarDrawable();
        avatarDrawable.setInfo(user);
        imageView.setRoundRadius(dp(34));
        imageView.setForUserOrChat(user, avatarDrawable);
        imageView.setScaleX(checked ? 0.84f : 1.0f);
        imageView.setScaleY(checked ? 0.84f : 1.0f);
        subItem.addView(imageView, LayoutHelper.createFrame(34, 34, Gravity.CENTER_VERTICAL | (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT), -5, 0, -5, 0));

        if (checked) {
            final float strokeWidth = 2;
            View checkView = new View(context);
            final Drawable checkDrawable = Theme.createOutlineCircleDrawable(dp(34), Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider), dp(strokeWidth));
            checkView.setBackground(checkDrawable);
            ThemeBind.drawableColorFilter(checkView, checkDrawable, Theme.key_featuredStickers_addButton, resourcesProvider, PorterDuff.Mode.SRC_IN);
            subItem.addView(checkView, LayoutHelper.createFrame(34 + strokeWidth, 34 + strokeWidth, Gravity.CENTER_VERTICAL | (LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT), -5 - strokeWidth / 2.0f, 0, -5, 0));
        }

        if (textColor == null && iconColor == null) {

            subItem.setColorKeys(textColorKey, iconColorKey);

        } else {

            subItem.setColors(textColor != null ? textColor : Theme.getColor(textColorKey, resourcesProvider), iconColor != null ? iconColor : Theme.getColor(iconColorKey, resourcesProvider));

        }
        if (selectorColor != null) {
            subItem.setSelectorColor(selectorColor);
        } else {
            subItem.setSelectorColorKey(textColorKey, .12f);
        }

        subItem.setOnClickListener(view1 -> {
            if (onClickListener != null) {
                onClickListener.run();
            }
            if (dismissWithButtons) dismiss();
        });
        if (minWidthDp > 0) {
            subItem.setMinimumWidth(dp(minWidthDp));
            addView(subItem, LayoutHelper.createLinear(minWidthDp, LayoutHelper.WRAP_CONTENT));
        } else {
            addView(subItem, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        return this;
    }

    public ItemOptions add(CharSequence text, CharSequence subtext, Runnable onClickListener) {
        if (context == null) {
            return this;
        }

        ActionBarMenuSubItem subItem = new ActionBarMenuSubItem(context, false, false, resourcesProvider);
        subItem.setPadding(dp(18), 0, dp(18), 0);
        subItem.setText(text);
        subItem.setSubtext(subtext);

        if (textColor == null && iconColor == null) {

            subItem.setColorKeys(Theme.key_actionBarDefaultSubmenuItem, Theme.key_actionBarDefaultSubmenuItemIcon);

        } else {

            subItem.setColors(textColor != null ? textColor : Theme.getColor(Theme.key_actionBarDefaultSubmenuItem, resourcesProvider), iconColor != null ? iconColor : Theme.getColor(Theme.key_actionBarDefaultSubmenuItemIcon, resourcesProvider));

        }
        if (selectorColor != null) {
            subItem.setSelectorColor(selectorColor);
        } else {
            subItem.setSelectorColorKey(Theme.key_actionBarDefaultSubmenuItem, .12f);
        }

        subItem.setOnClickListener(view1 -> {
            if (onClickListener != null) {
                onClickListener.run();
            }
            if (dismissWithButtons) dismiss();
        });
        if (minWidthDp > 0) {
            subItem.setMinimumWidth(dp(minWidthDp));
            addView(subItem, LayoutHelper.createLinear(minWidthDp, LayoutHelper.WRAP_CONTENT));
        } else {
            addView(subItem, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        return this;
    }

    public ItemOptions makeMultiline(boolean changeSize) {
        if (context == null || lastLayout.getItemsCount() <= 0) {
            return this;
        }

        View lastChild = lastLayout.getItemAt(lastLayout.getItemsCount() - 1);
        if (lastChild instanceof ActionBarMenuSubItem) {
            ((ActionBarMenuSubItem) lastChild).setMultiline(changeSize);
        }
        return this;
    }

    public ItemOptions cutTextInFancyHalf() {
        if (context == null || lastLayout.getItemsCount() <= 0) {
            return this;
        }

        View lastChild = lastLayout.getItemAt(lastLayout.getItemsCount() - 1);
        if (lastChild instanceof ActionBarMenuSubItem) {
            TextView textView = ((ActionBarMenuSubItem) lastChild).getTextView();
            textView.setMaxWidth(
                HintView2.cutInFancyHalf(textView.getText(), textView.getPaint()) + textView.getPaddingLeft() + textView.getPaddingRight()
            );
        }

        return this;
    }

    private int shiftDp = -4;
    public ItemOptions putPremiumLock(Runnable onLockClick) {
        if (onLockClick == null || context == null || lastLayout.getItemsCount() <= 0) {
            return this;
        }
        View lastChild = lastLayout.getItemAt(lastLayout.getItemsCount() - 1);
        if (!(lastChild instanceof ActionBarMenuSubItem)) {
            return this;
        }
        ActionBarMenuSubItem lastSubItem = (ActionBarMenuSubItem) lastChild;
        lastSubItem.setRightIcon(R.drawable.msg_mini_lock3);
        lastSubItem.getRightIcon().setAlpha(.4f);
        lastSubItem.setOnClickListener(view1 -> {
            if (onLockClick != null) {
                AndroidUtilities.shakeViewSpring(view1, shiftDp = -shiftDp);
                BotWebViewVibrationEffect.APP_ERROR.vibrate();
                onLockClick.run();
            }
        });
        return this;
    }

    public ItemOptions putCheck() {
        if (context == null || lastLayout.getItemsCount() <= 0) {
            return this;
        }
        View lastChild = lastLayout.getItemAt(lastLayout.getItemsCount() - 1);
        if (!(lastChild instanceof ActionBarMenuSubItem)) {
            return this;
        }
        ActionBarMenuSubItem lastSubItem = (ActionBarMenuSubItem) lastChild;
        lastSubItem.setRightIcon(R.drawable.msg_text_check);
        lastSubItem.getRightIcon().setColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteBlueIcon, resourcesProvider), PorterDuff.Mode.MULTIPLY);
        lastSubItem.getRightIcon().setScaleX(.85f);
        lastSubItem.getRightIcon().setScaleY(.85f);
        return this;
    }

    public ItemOptions addGapIf(boolean condition) {
        if (!condition) return this;
        return addGap();
    }

    public ItemOptions addGap() {
        ActionBarPopupWindow.GapView gap = new ActionBarPopupWindow.GapView(context, resourcesProvider);
        gap.setTag(R.id.fit_width_tag, 1);
        if (gapBackgroundColor != null) {
            gap.setColor(gapBackgroundColor);
        }
        addView(gap, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 8));
        return this;
    }

    public ItemOptions addSpaceGap() {
        return addSpaceGap(true);
    }
    public ItemOptions addSpaceGap(boolean vertical) {
        if (!(layout instanceof LinearLayout)) {
            layout = new LinearLayout(context);
            ((LinearLayout) layout).setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
            layout.addView(lastLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, maxHeight > 0 ? maxHeight / AndroidUtilities.density : LayoutHelper.WRAP_CONTENT, Gravity.TOP));
        }
        lastLayout = new ActionBarPopupWindow.ActionBarPopupWindowLayout(context, R.drawable.popup_fixed_alert4, resourcesProvider, !vertical ? ActionBarPopupWindow.ActionBarPopupWindowLayout.FLAG_DONT_USE_SCROLLVIEW : 0);
        lastLayout.setDispatchKeyEventListener(keyEvent -> {
            if (keyEvent.getKeyCode() == KeyEvent.KEYCODE_BACK && keyEvent.getRepeatCount() == 0 && actionBarPopupWindow != null && actionBarPopupWindow.isShowing()) {
                dismiss();
            }
        });
        layout.addView(lastLayout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, !vertical ? -8 : 0, vertical ? -8 : 0, 0, 0));
        return this;
    }

    public ItemOptions addView(View view) {
        if (view == null) {
            return this;
        }
        view.setTag(R.id.fit_width_tag, 1);
        addView(view, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return this;
    }

    public ItemOptions addFrom(ActionBarPopupWindow.ActionBarPopupWindowLayout popupLayout, ActionBar.ActionBarMenuOnItemClick clickListener) {
        for (int i = 0; i < popupLayout.getItemsCount(); ++i) {
            View child = popupLayout.getItemAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            if (child instanceof ActionBarMenuSubItem) {
                ActionBarMenuSubItem item = (ActionBarMenuSubItem) child;
                final int id = (Integer) item.getTag();
                add(item.getIconResId(), item.getTextView().getText(), () -> {
                    if (clickListener != null) {
                        clickListener.onItemClick(id);
                    }
                });
            }
        }
        return this;
    }

    /** Detaches the rows built so far, for a host that lays them out itself instead of showing the popup. */
    public java.util.ArrayList<View> takeItems() {
        final java.util.ArrayList<View> items = new java.util.ArrayList<>();
        if (linearLayout != null) {
            for (int i = 0; i < linearLayout.getChildCount(); ++i) {
                items.add(linearLayout.getChildAt(i));
            }
            linearLayout.removeAllViews();
        } else {
            for (int i = 0; i < lastLayout.getItemsCount(); ++i) {
                items.add(lastLayout.getItemAt(i));
            }
            lastLayout.removeInnerViews();
        }
        return items;
    }

    public ItemOptions addView(View view, LinearLayout.LayoutParams lp) {
        if (view == null) {
            return this;
        }
        if (linearLayout != null) {
            linearLayout.addView(view, lp);
        } else {
            lastLayout.addView(view, lp);
        }
        return this;
    }

    public ItemOptions addDialog(int currentAccount, long dialogId, Runnable onClickListener) {
        final TLObject object = MessagesController.getInstance(currentAccount).getUserOrChat(dialogId);
        final boolean isUser = object instanceof TLGen_User;
        final boolean isChannel = object instanceof TLGen_Chat && ChatObject.isChannelAndNotMegaGroup((TLGen_Chat) object);
        return addProfile(object, getString(isUser ? R.string.ViewProfile : (isChannel ? R.string.ViewChannelProfile : R.string.ViewGroupProfile)), onClickListener);
    }

    public ItemOptions addProfile(TLObject obj, CharSequence subtitle, Runnable onClickListener) {
        final FrameLayout userButton = new FrameLayout(context);
        ThemeBind.selectorBackground(userButton, Theme.createRadSelectorDrawable(Theme.getColor(Theme.key_listSelector, resourcesProvider), 0, 12), null, ThemeBind.of(Theme.key_listSelector), resourcesProvider);

        final BackupImageView imageView = new BackupImageView(context);
        imageView.setRoundRadius(dp(17));
        AvatarDrawable avatarDrawable = new AvatarDrawable();
        avatarDrawable.setInfo(obj);
        imageView.setForUserOrChat(obj, avatarDrawable);
        userButton.addView(imageView, LayoutHelper.createFrame(34, 34, Gravity.LEFT | Gravity.CENTER_VERTICAL, 13, 0, 0, 0));

        final TextView titleText = new TextView(context);
        ThemeBind.textColor(titleText, Theme.key_dialogTextBlack, resourcesProvider);
        titleText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        titleText.setEllipsize(TextUtils.TruncateAt.END);
        titleText.setSingleLine(true);
        if (obj instanceof TLGen_User) {
            titleText.setText(UserObject.getUserName((TLGen_User) obj));
        } else if (obj instanceof TLGen_Chat) {
            TLGen_Chat chat = (TLGen_Chat) obj;
            titleText.setText(chat.title);
        }
        userButton.addView(titleText, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.FILL_HORIZONTAL | Gravity.TOP, 59, 6, 16, 0));

        final TextView subtitleText = new TextView(context);
        ThemeBind.textColor(subtitleText, Theme.key_dialogTextGray2, resourcesProvider);
        subtitleText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        subtitleText.setText(AndroidUtilities.replaceArrows(subtitle, false, dp(1), dp(.66f)));
        userButton.addView(subtitleText, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.FILL_HORIZONTAL | Gravity.TOP, 59, 27, 16, 0));

        userButton.setOnClickListener(v -> {
            dismiss();
            if (onClickListener != null) {
                onClickListener.run();
            }
        });
        addView(userButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 52));

        return this;
    }

    public ItemOptions addProfileCustom(TLObject obj, CharSequence text, Runnable onClickListener) {
        final FrameLayout userButton = new FrameLayout(context);
        ThemeBind.selectorBackground(userButton, Theme.createRadSelectorDrawable(Theme.getColor(Theme.key_listSelector, resourcesProvider), 0, 12), null, ThemeBind.of(Theme.key_listSelector), resourcesProvider);

        final BackupImageView imageView = new BackupImageView(context);
        imageView.setRoundRadius(dp(17));
        AvatarDrawable avatarDrawable = new AvatarDrawable();
        avatarDrawable.setInfo(obj);
        imageView.setForUserOrChat(obj, avatarDrawable);
        userButton.addView(imageView, LayoutHelper.createFrame(34, 34, Gravity.LEFT | Gravity.TOP, 13, 11, 0, 11));

        final TextView titleText = new TextView(context);
        ThemeBind.textColor(titleText, Theme.key_dialogTextBlack, resourcesProvider);
        titleText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        titleText.setText(text);
        titleText.setMaxWidth(dp(150));
        titleText.setLineSpacing(dp(3), 1);
        userButton.addView(titleText, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.FILL_HORIZONTAL | Gravity.TOP, 59, 8, 16, 0));
        userButton.setOnClickListener(v -> {
            dismiss();
            if (onClickListener != null) {
                onClickListener.run();
            }
        });
        addView(userButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        return this;
    }

    public ItemOptions addText(CharSequence text, int textSizeDp) {
        return addText(text, textSizeDp, -1);
    }

    public ItemOptions addText(CharSequence text, int textSizeDp, int maxWidth) {
        return addText(text, textSizeDp, null, maxWidth);
    }

    public ItemOptions addText(CharSequence text, int textSizeDp, Typeface typeface, int maxWidth) {
        final TextView textView = new TextView(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            }
        };
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, textSizeDp);
        ThemeBind.textColor(textView, Theme.key_dialogTextBlack, resourcesProvider);
        textView.setPadding(dp(13), dp(8), dp(13), dp(8));
        textView.setText(Emoji.replaceEmoji(text, textView.getPaint().getFontMetricsInt(), false));
        textView.setTag(R.id.fit_width_tag, 1);
        textView.setTypeface(typeface);
        NotificationCenter.listenEmojiLoading(textView);
        if (maxWidth > 0) {
            textView.setMaxWidth(maxWidth);
        }
        addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return this;
    }

    public ItemOptions setScrimViewBackground(Drawable drawable) {
        this.scrimViewBackground = drawable;
        this.scrimViewBackgroundShadowColor = 0;
        if (drawable instanceof ShapeDrawable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            scrimViewBackgroundShadowColor = ((ShapeDrawable) drawable).getPaint().getShadowLayerColor();
        }
        return this;
    }

    private boolean allowMoveScrim;
    public ItemOptions allowMoveScrim() {
        this.allowMoveScrim = true;
        return this;
    }

    private int allowMoveScrimGravity;
    public ItemOptions allowMoveScrimGravity(int gravity) {
        this.allowMoveScrimGravity = gravity;
        return this;
    }

    private int animateToWidth;
    private int animateToHeight;
    public ItemOptions animateToSize(int w, int h) {
        this.animateToWidth = w;
        this.animateToHeight = h;
        return this;
    }

    private int moveScrimTop, moveScrimBottom;
    /** With {@link #allowMoveScrim()}: the moved scrim and its menu are centred between these insets of the container. */
    public ItemOptions setMoveScrimInsets(int top, int bottom) {
        moveScrimTop = top;
        moveScrimBottom = bottom;
        return this;
    }

    /** The views over the fragment's content that declare their shapes; the moving scrim passes under them. */
    private ArrayList<View> occluders;
    /** The fades over the fragment's content; they are drawn over the moving scrim while the menu opens and closes. */
    private ArrayList<View> overlays;

    private static void collectOccluders(View view, ArrayList<View> occluders, ArrayList<View> overlays) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view instanceof ScrimOccluder) occluders.add(view);
        if (view instanceof ScrimOverlay) overlays.add(view);
        if (view instanceof ViewGroup) {
            final ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collectOccluders(group.getChildAt(i), occluders, overlays);
        }
    }

    private boolean moveScrimOpaque;
    /** With {@link #allowMoveScrim()}: the moved scrim travels at full opacity instead of fading with the dim. */
    public ItemOptions setMoveScrimOpaque() {
        this.moveScrimOpaque = true;
        return this;
    }

    private float moveScrimScale = 1f;
    /** With {@link #allowMoveScrim()}: the moved scrim also scales to this about its top centre, the menu under it. */
    public ItemOptions setMoveScrimScale(float scale) {
        this.moveScrimScale = scale;
        return this;
    }

    // [NEWS-PREVIEW] The menu always under the card. A lifted card too tall to stand over it is not shrunk: it lifts whole
    // with its top at the top inset, the menu at the bottom one, and a drag moves it up and down; where it goes under the
    // menu or up past the top inset it fades out.
    private boolean moveScrimScrollable;
    /** On screen: how far the card can be moved up and how far it is; the line where it goes under the menu. */
    private float moveScrimMaxScroll, moveScrimScroll, moveScrimClipY;
    /** With {@link #allowMoveScrim()}: the menu always under the moved scrim; one too tall for both lifts whole and moves with a drag. */
    public ItemOptions setMoveScrimScrollable() {
        this.moveScrimScrollable = true;
        return this;
    }

    private void setScrimHidden(boolean hidden) {
        if (scrimView instanceof ScrimView) {
            ((ScrimView) scrimView).setScrimHidden(hidden);
        } else {
            scrimView.setVisibility(hidden ? View.INVISIBLE : View.VISIBLE);
        }
    }

    private boolean hideScrimUnder;
    public ItemOptions hideScrimUnder() {
        hideScrimUnder = true;
        return this;
    }

    public ItemOptions setGravity(int gravity) {
        this.gravity = gravity;
        if (gravity == Gravity.RIGHT && swipeback && layout instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout) {
            ((ActionBarPopupWindow.ActionBarPopupWindowLayout) layout).swipeBackGravityRight = true;
        }
        return this;
    }

    public ItemOptions translate(float x, float y) {
        this.translateX += x;
        this.translateY += y;
        return this;
    }

    private boolean dontFocus;
    public ItemOptions dontFocus() {
        this.dontFocus = true;
        return this;
    }

    public boolean needsFocus;
    public ItemOptions needsFocus() {
        this.needsFocus = true;
        return this;
    }

    private int minWidthDp;
    private int fixedWidthDp;

    public ItemOptions setMinWidth(int minWidthDp) {
        this.minWidthDp = minWidthDp;
        return this;
    }

    public ItemOptions setFixedWidth(int fixedWidthDp) {
        this.fixedWidthDp = fixedWidthDp;
        return this;
    }


    public ItemOptions setDimAlpha(int dimAlpha) {
        this.dimAlpha = dimAlpha;
        return this;
    }

    public ItemOptions setDrawScrim(boolean draw) {
        this.drawScrim = draw;
        return this;
    }

    private boolean forceTop;
    public ItemOptions forceTop(boolean force) {
        forceTop = force;
        return this;
    }

    private boolean allowCenter;
    public ItemOptions allowCenter(boolean allow) {
        allowCenter = allow;
        return this;
    }

    // [NEWS-SETTINGS] keep the menu under its anchor instead of flipping it above
    private boolean forceBelow;
    public ItemOptions forceBelow(boolean force) {
        forceBelow = force;
        return this;
    }

    private boolean forceBottom;
    public ItemOptions forceBottom(boolean force) {
        forceBottom = force;
        return this;
    }

    private int maxHeight;
    public ItemOptions setMaxHeight(int px) {
        this.maxHeight = px;
        return this;
    }

    public boolean onTopOfScrim;
    public ItemOptions setOnTopOfScrim() {
        this.onTopOfScrim = true;
        return this;
    }

    public ActionBarMenuSubItem getLast() {
        if (linearLayout != null) {
            if (linearLayout.getChildCount() <= 0) return null;
            View lastChild = linearLayout.getChildAt(linearLayout.getChildCount() - 1);
            if (!(lastChild instanceof ActionBarMenuSubItem)) return null;
            return (ActionBarMenuSubItem) lastChild;
        } else if (lastLayout != null) {
            if (lastLayout.getItemsCount() <= 0) return null;
            View lastChild = lastLayout.getItemAt(lastLayout.getItemsCount() - 1);
            if (!(lastChild instanceof ActionBarMenuSubItem)) return null;
            return (ActionBarMenuSubItem) lastChild;
        }
        return null;
    }

    public View getLastView() {
        if (linearLayout != null) {
            if (linearLayout.getChildCount() <= 0) return null;
            return linearLayout.getChildAt(linearLayout.getChildCount() - 1);
        } else if (lastLayout != null) {
            if (lastLayout.getItemsCount() <= 0) return null;
            return lastLayout.getItemAt(lastLayout.getItemsCount() - 1);
        }
        return null;
    }

    public ViewGroup getLayout() {
        return layout;
    }

    public ItemOptions setBlurBackgroundForSwipeback(BlurredBackgroundDrawableViewFactory factory, BlurredBackgroundProvider colorProvider, boolean multiwindow) {
        if (linearLayout != null) {
            linearLayout.setBackground(factory.create(linearLayout, multiwindow)
                .setColorProvider(colorProvider));
        }
        return this;
    }

    public ItemOptions setBlurBackground(BlurredBackgroundDrawableViewFactory factory, BlurredBackgroundProvider colorProvider, boolean multiwindow) {
        if (layout instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout) {
            layout.setBackground(factory.create(layout, multiwindow)
                .setColorProvider(colorProvider)
                .setPadding(dp(8))
                .setHasPadding(true)
                .setRadius(dp(12)));
        }
        return this;
    }

    public ItemOptions setBlurBackground(BlurringShader.BlurManager blurManager, float ox, float oy) {
        Drawable baseDrawable = context.getResources().getDrawable(R.drawable.popup_fixed_alert4).mutate();
        if (layout instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout) {
            layout.setBackground(
                new BlurringShader.StoryBlurDrawer(blurManager, layout, BlurringShader.StoryBlurDrawer.BLUR_TYPE_MENU_BACKGROUND)
                    .makeDrawable(offsetX + ox + layout.getX(), offsetY + oy + layout.getY(), baseDrawable, dp(12))
            );
        } else {
            for (int i = 0; i < layout.getChildCount(); ++i) {
                View child = layout.getChildAt(i);
                if (child instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout) {
                    child.setBackground(
                        new BlurringShader.StoryBlurDrawer(blurManager, child, BlurringShader.StoryBlurDrawer.BLUR_TYPE_MENU_BACKGROUND)
                            .makeDrawable(offsetX + ox + layout.getX() + child.getX(), offsetY + oy + layout.getY() + child.getY(), baseDrawable, dp(12))
                    );
                }
            }
        }
        return this;
    }

    public int getItemsCount() {
        if (lastLayout == null && layout == null)
            return 0;
        if (lastLayout == layout) {
            return lastLayout.getItemsCount();
        } else {
            int itemsCount = 0;
            for (int j = 0; j < layout.getChildCount() - 1; ++j) {
                View child = j == layout.getChildCount() - 1 ? lastLayout : layout.getChildAt(j);
                if (child instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout) {
                    ActionBarPopupWindow.ActionBarPopupWindowLayout popupLayout = (ActionBarPopupWindow.ActionBarPopupWindowLayout) child;
                    itemsCount += popupLayout.getItemsCount();
                }
            }
            return itemsCount;
        }
    }

    public View getItemAt(int index) {
        if (lastLayout == null && layout == null)
            return null;
        if (lastLayout == layout) {
            return lastLayout.getItemAt(index);
        } else {
            for (int j = 0; j < layout.getChildCount() - 1; ++j) {
                View child = j == layout.getChildCount() - 1 ? lastLayout : layout.getChildAt(j);
                if (child instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout) {
                    ActionBarPopupWindow.ActionBarPopupWindowLayout popupLayout = (ActionBarPopupWindow.ActionBarPopupWindowLayout) child;
                    View item = popupLayout.getItemAt(index);
                    if (item != null) return item;
                    index -= popupLayout.getItemsCount();
                }
            }
            return null;
        }
    }

    private boolean allowShowingOnTopOfKeyboard;
    public ItemOptions allowShowingOnTopOfKeyboard() {
        this.allowShowingOnTopOfKeyboard = true;
        return this;
    }

    private float offsetX, offsetY;

    public void setupSelectors() {
        if (layout == null) return;
        // [NEWS-ADS] The first and last items' ripples round as the menu does (its glass radius when one is set).
        final int r = menuGlassRadius > 0 ? Math.round(menuGlassRadius / AndroidUtilities.density) : 12;

        for (int j = 0; j < layout.getChildCount(); ++j) {
            View child = j == layout.getChildCount() - 1 ? lastLayout : layout.getChildAt(j);
            if (child instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout) {
                ActionBarPopupWindow.ActionBarPopupWindowLayout popupLayout = (ActionBarPopupWindow.ActionBarPopupWindowLayout) child;
                if (popupLayout.getItemsCount() <= 0)
                    continue;
                final View first = popupLayout.getItemAt(0);
                final View last = popupLayout.getItemAt(popupLayout.getItemsCount() - 1);
                if (first instanceof ActionBarMenuSubItem) {
                    ((ActionBarMenuSubItem) first).updateSelectorBackground(true, first == last, r);
                } else if (first instanceof MessagePreviewView.ToggleButton || first instanceof FrameLayout) {
                    ThemeBind.selectorBackground(first, Theme.createRadSelectorDrawable(Theme.getColor(Theme.key_dialogButtonSelector, resourcesProvider), r, first == last ? r : 0), null, ThemeBind.of(Theme.key_dialogButtonSelector), resourcesProvider);
                } else if (first != null && first.getBackground() instanceof RippleDrawable) {
                    ThemeBind.selectorBackground(first, Theme.createRadSelectorDrawable(Theme.getColor(Theme.key_dialogButtonSelector, resourcesProvider), r, first == last ? r : 0), null, ThemeBind.of(Theme.key_dialogButtonSelector), resourcesProvider);
                }
                if (last instanceof ActionBarMenuSubItem) {
                    ((ActionBarMenuSubItem) last).updateSelectorBackground(last == first, true, r);
                } else if (last instanceof MessagePreviewView.ToggleButton || last instanceof FrameLayout) {
                    ThemeBind.selectorBackground(last, Theme.createRadSelectorDrawable(Theme.getColor(Theme.key_dialogButtonSelector, resourcesProvider), first == last ? r : 0, r), null, ThemeBind.of(Theme.key_dialogButtonSelector), resourcesProvider);
                } else if (last != null && last.getBackground() instanceof RippleDrawable) {
                    ThemeBind.selectorBackground(last, Theme.createRadSelectorDrawable(Theme.getColor(Theme.key_dialogButtonSelector, resourcesProvider), first == last ? r : 0, r), null, ThemeBind.of(Theme.key_dialogButtonSelector), resourcesProvider);
                }
            }
        }
    }
    private boolean offsetByContainer;
    public ItemOptions offsetByContainer() {
        this.offsetByContainer = true;
        return this;
    }
    public ItemOptions show() {
        if (actionBarPopupWindow != null || linearLayout != null || menuOverlayShown) {
            return this;
        }

        if (getItemsCount() <= 0) {
            return this;
        }

        setupSelectors();

        if (menuGlassColors != null) {
            // the rows in the glass as in the header's menus: 5dp above the first and below the last
            if (layout instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout) {
                addMenuGlassPadding((ActionBarPopupWindow.ActionBarPopupWindowLayout) layout);
            } else if (layout != null) {
                for (int i = 0; i < layout.getChildCount(); i++) {
                    if (layout.getChildAt(i) instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout) {
                        addMenuGlassPadding((ActionBarPopupWindow.ActionBarPopupWindowLayout) layout.getChildAt(i));
                    }
                }
            }
        }

        if (fixedWidthDp > 0) {
            for (int j = 0; j < layout.getChildCount() - 1; ++j) {
                View child = j == layout.getChildCount() - 1 ? lastLayout : layout.getChildAt(j);
                if (child instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout) {
                    ActionBarPopupWindow.ActionBarPopupWindowLayout popupLayout = (ActionBarPopupWindow.ActionBarPopupWindowLayout) child;
                    for (int i = 0; i < popupLayout.getItemsCount(); ++i) {
                        ViewGroup.LayoutParams lp = popupLayout.getItemAt(i).getLayoutParams();
                        lp.width = dp(fixedWidthDp);
                    }
                }
            }
        } else if (minWidthDp > 0) {
            for (int j = 0; j < layout.getChildCount() - 1; ++j) {
                View child = j == layout.getChildCount() - 1 ? lastLayout : layout.getChildAt(j);
                if (child instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout) {
                    ActionBarPopupWindow.ActionBarPopupWindowLayout popupLayout = (ActionBarPopupWindow.ActionBarPopupWindowLayout) child;
                    for (int i = 0; i < popupLayout.getItemsCount(); ++i) {
                        popupLayout.getItemAt(i).setMinimumWidth(dp(minWidthDp));
                    }
                }
            }
        }

        if (showInMenuOverlay()) {
            return this;
        }

        if ((blur || blurForMenu) && scrimBlur3SourceBitmap == null) {
            scrimBlur3SourceBitmap = new GlassSourceBitmap();
        }

        ViewGroup container = pointContainer = this.container == null ? fragment.getParentLayout().getOverlayContainerView() : this.container;

        if (context == null || container == null) {
            return this;
        }

        float x = 0;
        float y = AndroidUtilities.displaySize.y / 2f;
        if (scrimView != null) {
            getPointOnScreen(scrimView, container, point);
            y = point[1];
            x = point[0];
            if (offsetByContainer) {
                int[] p = new int[2];
                container.getLocationOnScreen(p);
                x += p[0];
                y += p[1];
            }
        }
        RectF scrimViewBounds = new RectF();
        if (scrimView instanceof ScrimView) {
            ((ScrimView) scrimView).getBounds(scrimViewBounds);
        } else if (animateToWidth != 0 && animateToHeight != 0) {
            scrimViewBounds.set(0, 0, animateToWidth, animateToHeight);
        } else {
            scrimViewBounds.set(0, 0, scrimView.getMeasuredWidth(), scrimView.getMeasuredHeight());
        }
        x += scrimViewBounds.left;
        y += scrimViewBounds.top;
        if (ignoreX) {
            x = point[0] = 0;
        }

        occluders = null;
        overlays = null;
        if (fragment != null && fragment.clipsScrimUnderOccluders() && container.getRootView() != null) {
            occluders = new ArrayList<>();
            overlays = new ArrayList<>();
            collectOccluders(container.getRootView(), occluders, overlays);
        }
        if (dimAlpha > 0 || blur || blurForMenu) {
            DimView dimViewLocal = dimView = new DimView(context);
            preDrawListener = () -> {
                dimViewLocal.invalidate();
                return true;
            };
            container.getViewTreeObserver().addOnPreDrawListener(preDrawListener);
            container.addView(dimView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
            dimView.setProgress(0);
            if (hideScrimUnder) {
                setScrimHidden(true);
            }
            if (dimAnimator != null) {
                dimAnimator.cancel();
                dimAnimator = null;
            }
            dimAnimator = ValueAnimator.ofFloat(0, 1);
            dimAnimator.addUpdateListener((anm) -> {
                final float t = (float) anm.getAnimatedValue();
                if (dimView != null) {
                    dimView.setProgress(t);
                }
                followMovingScrim(t, scrimViewBounds);
            });
            dimAnimator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    if (dimView != null) {
                        dimView.setProgress(1);
                        dimView.invalidate();
                    }
                    followMovingScrim(1f, scrimViewBounds);
                    dimAnimator = null;
                }
            });
            if (allowMoveScrim) {
                dimAnimator.setDuration(380);
                dimAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            } else {
                dimAnimator.setDuration(150);
            }
            dimAnimator.start();
        }
        if (allowMoveScrim && dimView != null) {
            if (animateToWidth != 0) {
                dimView.moveToX = (container.getWidth() - animateToWidth) / 2f;
                if (allowMoveScrimGravity == Gravity.LEFT) {
                    dimView.moveToX = dp(36);
                }
                x += -point[0] + dimView.moveToX;
            }
        }
        layout.measure(View.MeasureSpec.makeMeasureSpec(container.getMeasuredWidth(), View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(container.getMeasuredHeight(), View.MeasureSpec.AT_MOST));
        final RectF layoutBounds = new RectF();
        final android.graphics.Rect layoutPadding = lastLayout.getPadding();
        layoutBounds.set(layoutPadding.left, layoutPadding.top, layout.getMeasuredWidth() - layoutPadding.right, layout.getMeasuredHeight() - layoutPadding.bottom);

        actionBarPopupWindow = new ActionBarPopupWindow(layout, LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT) {
            @Override
            public void dismiss() {
                super.dismiss();
                ItemOptions.this.dismissDim(container);

                if (dismissListener != null) {
                    dismissListener.run();
                    dismissListener = null;
                }
            }
        };
        actionBarPopupWindow.setOnDismissListener(new PopupWindow.OnDismissListener() {
            @Override
            public void onDismiss() {
                actionBarPopupWindow = null;
                dismissDim(container);
                clearHoverListener();
                removeFollowListeners();

                if (dismissListener != null) {
                    dismissListener.run();
                    dismissListener = null;
                }
            }
        });
        actionBarPopupWindow.setOutsideTouchable(true);
        actionBarPopupWindow.setFocusable(!dontFocus);
        actionBarPopupWindow.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        actionBarPopupWindow.setAnimationStyle(R.style.PopupContextAnimation);
        if (menuFollowsMovingScrim && allowMoveScrim) {
            // [NEWS-ADS] One motion with the card: no window animation and no unfolding of the menu (it bounced while the
            // card glided); followMovingScrim fades it in. Its close stays animated (re-enabled once shown).
            actionBarPopupWindow.setAnimationStyle(0);
            actionBarPopupWindow.setAnimationEnabled(false);
        }
        if (allowShowingOnTopOfKeyboard) {
            actionBarPopupWindow.setInputMethodMode(ActionBarPopupWindow.INPUT_METHOD_NOT_NEEDED);
            actionBarPopupWindow.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED);
        } else if (dontFocus) {
            actionBarPopupWindow.setInputMethodMode(ActionBarPopupWindow.INPUT_METHOD_NEEDED);
            actionBarPopupWindow.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN);
        } else if (needsFocus) {
            actionBarPopupWindow.setInputMethodMode(ActionBarPopupWindow.INPUT_METHOD_NEEDED);
            actionBarPopupWindow.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN);
        } else {
            actionBarPopupWindow.setInputMethodMode(ActionBarPopupWindow.INPUT_METHOD_NOT_NEEDED);
            actionBarPopupWindow.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED);
        }

        if (AndroidUtilities.isTablet()) {
            y += container.getPaddingTop();
            x -= container.getPaddingLeft();
        }
        int X;
        if (scrimView != null) {
            if (gravity == Gravity.LEFT) {
                X = (int) (container.getX() + x);
            } else if (gravity == Gravity.RIGHT) {
                X = (int) (container.getX() + x + scrimViewBounds.width() - layoutBounds.right);
            } else if (gravity == Gravity.CENTER_HORIZONTAL) {
                X = (int) (container.getX() + x + scrimViewBounds.width() / 2.0f - layout.getMeasuredWidth() / 2.0f);
            } else {
                if (x + layoutBounds.width() > container.getWidth()) {
                    X = (int) (container.getX() + x + scrimViewBounds.width() - layoutBounds.right);
                } else {
                    X = (int) (container.getX() + x - layoutBounds.left);
                }
            }
        } else {
            X = (container.getWidth() - layout.getMeasuredWidth()) / 2; // at the center
        }
        int keyboardHeight = 0;
        if (container != null && !allowShowingOnTopOfKeyboard) {
            final android.graphics.Rect visible = new android.graphics.Rect();
            final View rootView = container.getRootView();
            container.getWindowVisibleDisplayFrame(visible);
            final int usableViewHeight = rootView.getHeight() - (visible.top != 0 ? AndroidUtilities.statusBarHeight : 0) - AndroidUtilities.getViewInset(rootView);
            keyboardHeight = Math.max(0, usableViewHeight - (visible.bottom - visible.top));
        }
        final int bottomLimit = AndroidUtilities.displaySize.y - AndroidUtilities.navigationBarHeight - keyboardHeight;
        int Y;
        float scrimHeight = onTopOfScrim ? 0 : scrimViewBounds.height();
        boolean above = false;
        if (forceBottom) {
            if (allowMoveScrim) {
                Y = (int) (y + scrimHeight);
            } else {
                Y = (int) (Math.min(y + scrimHeight, bottomLimit) - layout.getMeasuredHeight() + container.getY());
            }
        } else if (scrimView != null) {
            if (forceTop || !forceBelow && y + scrimHeight + layout.getMeasuredHeight() + dp(16) > bottomLimit) {
                above = true;
                // put above scrimView
                y -= scrimHeight;
                y -= layout.getMeasuredHeight();
                if (allowCenter && Math.max(0, y + scrimHeight) + layout.getMeasuredHeight() > point[1] + scrimViewBounds.top && scrimViewBounds.height() == scrimView.getHeight()) {
                    above = false;
                    y = (container.getHeight() - layout.getMeasuredHeight()) / 2f - scrimHeight - container.getY();
                }
            }
            Y = (int) (y + scrimHeight + container.getY()); // under scrimView
        } else {
            Y = (container.getHeight() - layout.getMeasuredHeight()) / 2; // at the center
        }
        if (swipeback && above && !overridenSwipebackGravity && lastLayout != null) {
            lastLayout.swipeBackGravityBottom = true;
        }

        if (allowMoveScrim && dimView != null) {
//            float layoutTop = Utilities.clamp(Y + this.translateY, container.getHeight() - layout.getMeasuredHeight(), 0);
//            float layoutBottom = layoutTop + layout.getMeasuredHeight();
//            if (AndroidUtilities.intersect1d(layoutTop, layoutBottom, point[1], point[1] + scrimViewBounds.bottom)) {
//                if (forceBottom || layoutTop < point[1] + scrimViewBounds.bottom) {
//                    dimView.moveToY = layoutTop - scrimViewBounds.bottom;
//                } else if (layoutBottom > point[1]) {
//                    dimView.moveToY = layoutBottom;
//                } else {
//                    dimView.moveToY = point[1];
//                }
//            } else {
//                dimView.moveToY = point[1];
//            }
            final float scrimBottom = scrimViewBounds.bottom * moveScrimScale;
            moveScrimMaxScroll = moveScrimScroll = 0;
            final float scrimRight = scrimViewBounds.right * (1f + moveScrimScale) / 2f;
            dimView.moveToY = moveScrimTop + (container.getHeight() - moveScrimTop - moveScrimBottom - (layout.getMeasuredHeight() + scrimBottom)) / 2f;
            menuAboveScrim = false;
            if (moveScrimNearPlace) {
                // [NEWS-ADS] The card stays where it is when its menu fits under it, or over it (a card low on the screen);
                // otherwise it moves only as much as the menu under it needs; centred only when nothing fits.
                final float menuHeight = layout.getMeasuredHeight();
                final float limitTop = moveScrimTop, limitBottom = container.getHeight() - moveScrimBottom;
                final float cardTop = point[1], cardBottom = cardTop + scrimBottom;
                final boolean cardFits = cardTop >= limitTop && cardBottom <= limitBottom;
                if (cardFits && cardBottom + menuHeight <= limitBottom) {
                    dimView.moveToY = cardTop;
                } else if (cardFits && cardTop - menuHeight >= limitTop) {
                    dimView.moveToY = cardTop;
                    menuAboveScrim = true;
                } else {
                    final float maxTop = limitBottom - (menuHeight + scrimBottom);
                    if (maxTop >= limitTop) dimView.moveToY = Math.max(limitTop, Math.min(maxTop, cardTop));
                }
            }
            if (moveScrimScrollable) {
                // [NEWS-PREVIEW] The menu always under the card. The card stays where it is if the menu fits under it, or
                // moves up only as much as the menu needs. Too tall for both: its top at the top inset, the menu at the
                // bottom one, and the rest of it reached by a drag.
                final float menuHeight = layout.getMeasuredHeight();
                final float limitTop = moveScrimTop, limitBottom = container.getHeight() - moveScrimBottom;
                menuAboveScrim = false;
                if (scrimBottom + menuHeight > limitBottom - limitTop) {
                    dimView.moveToY = limitTop;
                    moveScrimClipY = limitBottom - menuHeight;
                    moveScrimMaxScroll = limitTop + scrimBottom - moveScrimClipY;
                } else {
                    dimView.moveToY = Math.max(limitTop, Math.min(limitBottom - menuHeight - scrimBottom, point[1]));
                    moveScrimClipY = dimView.moveToY + scrimBottom;
                }
            }
            // [NEWS-ADS] A menu over the card keeps its bottom at the card: a shorter swipeback page shrinks toward it.
            if (menuAboveScrim && swipeback && !overridenSwipebackGravity && lastLayout != null) lastLayout.swipeBackGravityBottom = true;
            Y = (int) (moveScrimScrollable ? moveScrimClipY : menuAboveScrim ? dimView.moveToY - layout.getMeasuredHeight() : dimView.moveToY + scrimBottom);
            X = (int) (dimView.moveToX + scrimRight - layout.getMeasuredWidth() + dp(4));
            if (allowMoveScrimGravity == Gravity.LEFT) {
                X = (int) (dimView.moveToX - dp(8));
            }
        }

        if (!longPressSelectionEnabled) {
            // End the gesture that opened the menu so its source view cannot keep scrolling.
            if (fragment != null && fragment.getFragmentView() != null) {
                fragment.getFragmentView().getRootView().dispatchTouchEvent(AndroidUtilities.emptyMotionEvent());
            } else if (this.container != null) {
                container.dispatchTouchEvent(AndroidUtilities.emptyMotionEvent());
            }
        }

        if (blurForMenu && scrimBlur3SourceBitmap != null) {
            setGapBackgroundColor(Theme.multAlpha(Theme.getColor(Theme.key_actionBarDefaultSubmenuItem, resourcesProvider), 0.06f));
            bindGapBackgroundColor(ThemeBind.multAlpha(Theme.key_actionBarDefaultSubmenuItem, 0.06f));
            final BlurredBackgroundColorProvider glassColors = menuGlassColors != null ? menuGlassColors : BlurredBackgroundProviderImpl.scrimMenuBackground(resourcesProvider);
            final int glassRadius = menuGlassRadius > 0 ? menuGlassRadius : dp(menuGlassColors != null ? 22 : 12);
            BlurredBackgroundDrawableViewFactory factory = new BlurredBackgroundDrawableViewFactory(scrimBlur3SourceBitmap);
            factory.setSourceRootView(new ViewPositionWatcher(container), container);
            BlurredBackgroundDrawable bg = factory
                .create(layout, true)
                .setColorProvider(glassColors)
                .setPadding(dp(8))
                .setHasPadding(true)
                .setRadius(glassRadius);
            if (menuGlassShadowAlpha >= 0) bg.setShadowAlpha(menuGlassShadowAlpha);
            menuGlassBg = bg;

            bg.setSourceOffset(X + this.translateX, Y + this.translateY);
            if (layout != lastLayout && layout instanceof LinearLayout && ((LinearLayout) layout).getChildCount() > 1) {
                // [SHEET-POPUP-BLUR] islands (addSpaceGap): each island gets its own blurred glass at its own offset (one
                // plate behind both would sit under the islands' opaque backgrounds and fill the gap)
                final float ox = X + this.translateX, oy = Y + this.translateY;
                for (int i = 0; i < layout.getChildCount(); i++) {
                    final View island = layout.getChildAt(i);
                    if (!(island instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout)) continue;
                    final BlurredBackgroundDrawable ib = new BlurredBackgroundDrawableViewFactory(scrimBlur3SourceBitmap)
                        .create(island, true)
                        .setColorProvider(glassColors)
                        .setPadding(dp(8))
                        .setHasPadding(true)
                        .setRadius(glassRadius);
                    if (menuGlassShadowAlpha >= 0) ib.setShadowAlpha(menuGlassShadowAlpha);
                    ib.setSourceOffset(ox + island.getLeft(), oy + island.getTop());
                    island.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, obm) -> ib.setSourceOffset(ox + l, oy + t));
                    island.setBackground(ib);
                }
            } else {
                layout.setBackground(bg);
            }
        }

        actionBarPopupWindow.setScaleOut(scaleOut);
        actionBarPopupWindow.showAtLocation(
            container,
            0,
            (int) (offsetX = (X + this.translateX)),
            (int) (offsetY = (Y + this.translateY))
        );
        // [NEWS-ADS] Hidden from its first frame until the card settles.
        followMovingScrim(dimAnimator != null ? (float) dimAnimator.getAnimatedValue() : 1f, null);
        if (menuFollowsMovingScrim && allowMoveScrim) {
            actionBarPopupWindow.setAnimationEnabled(true);
            actionBarPopupWindow.setDismissAnimationDuration(120);
        }

        if (longPressSelectionEnabled) {
            installHoverReleaseListener();
        }

        if (allowMoveScrim && moveScrimMaxScroll > 0 && dimView != null) {
            installScrimScroll();
        }

        if (followScrim) {
            installFollowListeners();
        }

        return this;
    }

    // [NEWS-SETTINGS] the blurred glass follows setTranslationY
    private BlurredBackgroundDrawable menuGlassBg;

    public void setTranslationY(float ty) {
        if (actionBarPopupWindow != null) {
            actionBarPopupWindow.update((int) offsetX, (int) (offsetY + ty), -1, -1);
            if (menuGlassBg != null) {
                menuGlassBg.setSourceOffset(offsetX, offsetY + ty);
                menuGlassBg.invalidateSelf();
            }
        }
    }

    public ItemOptions setScrimView(View view) {
        this.scrimView = view;
        if (followScrim && isShown()) {
            installFollowListeners();
        }
        return this;
    }

    private boolean followScrim;
    private View followingView;
    private android.view.ViewTreeObserver.OnScrollChangedListener followScrollListener;
    private View.OnLayoutChangeListener followLayoutListener;
    private final int[] followLoc = new int[2];

    public ItemOptions followScrimView() {
        followScrim = true;
        if (isShown()) {
            installFollowListeners();
        }
        return this;
    }

    private void installFollowListeners() {
        removeFollowListeners();
        if (scrimView == null) return;
        followingView = scrimView;
        followingView.getLocationOnScreen(followLoc);
        followScrollListener = () -> {
            if (followingView == null || actionBarPopupWindow == null || !actionBarPopupWindow.isShowing()) return;
            final int[] loc = new int[2];
            followingView.getLocationOnScreen(loc);
            if (loc[0] != followLoc[0] || loc[1] != followLoc[1]) {
                followLoc[0] = loc[0];
                followLoc[1] = loc[1];
                reposition();
            }
        };
        followingView.getViewTreeObserver().addOnScrollChangedListener(followScrollListener);
        followLayoutListener = (v, l, t, r, b, ol, ot, or, ob) -> {
            if (isShown()) reposition();
        };
        followingView.addOnLayoutChangeListener(followLayoutListener);
    }

    private void removeFollowListeners() {
        if (followingView != null) {
            if (followScrollListener != null) {
                final android.view.ViewTreeObserver vto = followingView.getViewTreeObserver();
                if (vto.isAlive()) vto.removeOnScrollChangedListener(followScrollListener);
            }
            if (followLayoutListener != null) {
                followingView.removeOnLayoutChangeListener(followLayoutListener);
            }
        }
        followScrollListener = null;
        followLayoutListener = null;
        followingView = null;
    }

    public void reposition() {
        if (actionBarPopupWindow == null || !actionBarPopupWindow.isShowing()) return;
        if (scrimView == null || pointContainer == null || layout == null || lastLayout == null) return;
        final ViewGroup container = pointContainer;

        float x;
        float y;
        getPointOnScreen(scrimView, container, point);
        y = point[1];
        x = point[0];
        if (offsetByContainer) {
            int[] p = new int[2];
            container.getLocationOnScreen(p);
            x += p[0];
            y += p[1];
        }
        RectF scrimViewBounds = new RectF();
        if (scrimView instanceof ScrimView) {
            ((ScrimView) scrimView).getBounds(scrimViewBounds);
        } else if (animateToWidth != 0 && animateToHeight != 0) {
            scrimViewBounds.set(0, 0, animateToWidth, animateToHeight);
        } else {
            scrimViewBounds.set(0, 0, scrimView.getMeasuredWidth(), scrimView.getMeasuredHeight());
        }
        x += scrimViewBounds.left;
        y += scrimViewBounds.top;
        if (ignoreX) {
            x = point[0] = 0;
        }

        layout.measure(
            View.MeasureSpec.makeMeasureSpec(container.getMeasuredWidth(), View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(container.getMeasuredHeight(), View.MeasureSpec.AT_MOST)
        );
        final RectF layoutBounds = new RectF();
        final android.graphics.Rect layoutPadding = lastLayout.getPadding();
        layoutBounds.set(layoutPadding.left, layoutPadding.top, layout.getMeasuredWidth() - layoutPadding.right, layout.getMeasuredHeight() - layoutPadding.bottom);

        if (AndroidUtilities.isTablet()) {
            y += container.getPaddingTop();
            x -= container.getPaddingLeft();
        }
        int X;
        if (gravity == Gravity.LEFT) {
            X = (int) (container.getX() + x);
        } else if (gravity == Gravity.RIGHT) {
            X = (int) (container.getX() + x + scrimViewBounds.width() - layoutBounds.right);
        } else if (gravity == Gravity.CENTER_HORIZONTAL) {
            X = (int) (container.getX() + x + scrimViewBounds.width() / 2.0f - layout.getMeasuredWidth() / 2.0f);
        } else {
            if (x + layoutBounds.width() > container.getWidth()) {
                X = (int) (container.getX() + x + scrimViewBounds.width() - layoutBounds.right);
            } else {
                X = (int) (container.getX() + x - layoutBounds.left);
            }
        }
        int Y;
        float scrimHeight = onTopOfScrim ? 0 : scrimViewBounds.height();
        if (forceBottom) {
            Y = (int) (Math.min(y + scrimHeight, AndroidUtilities.displaySize.y) - layout.getMeasuredHeight() + container.getY());
        } else {
            if (forceTop || y + scrimHeight + layout.getMeasuredHeight() + dp(16) > AndroidUtilities.displaySize.y - AndroidUtilities.navigationBarHeight) {
                y -= scrimHeight;
                y -= layout.getMeasuredHeight();
                if (allowCenter && Math.max(0, y + scrimHeight) + layout.getMeasuredHeight() > point[1] + scrimViewBounds.top && scrimViewBounds.height() == scrimView.getHeight()) {
                    y = (container.getHeight() - layout.getMeasuredHeight()) / 2f - scrimHeight - container.getY();
                }
            }
            Y = (int) (y + scrimHeight + container.getY());
        }

        offsetX = X + translateX;
        offsetY = Y + translateY;
        actionBarPopupWindow.update((int) offsetX, (int) offsetY, -1, -1);
    }

    public ItemOptions setBackgroundColor(int color) {
        for (int j = 0; j < layout.getChildCount(); ++j) {
            View child = j == layout.getChildCount() - 1 ? lastLayout : layout.getChildAt(j);
            if (child instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout) {
                child.setBackgroundColor(color);
            }
        }
        return this;
    }

    public static void setGapBackgroundColor(ViewGroup viewGroup, int color) {
        if (viewGroup == null) {
            return;
        }

        for (int j = 0; j < viewGroup.getChildCount(); ++j) {
            final View child = viewGroup.getChildAt(j);
            if (child instanceof ActionBarPopupWindow.GapView) {
                ((ActionBarPopupWindow.GapView) child).setColor(color);
            } else if (child instanceof ViewGroup) {
                setGapBackgroundColor((ViewGroup) child, color);
            }
        }
    }
    
    private Integer gapBackgroundColor;
    public ItemOptions setGapBackgroundColor(int color) {
        gapBackgroundColor = color;
        if (layout != null) {
            for (int j = 0; j < layout.getChildCount(); ++j) {
                View child = j == layout.getChildCount() - 1 ? lastLayout : layout.getChildAt(j);
                if (child instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout) {
                    ActionBarPopupWindow.ActionBarPopupWindowLayout l = (ActionBarPopupWindow.ActionBarPopupWindowLayout) child;
                    for (int i = 0; i < l.getItemsCount(); ++i) {
                        View child2 = l.getItemAt(i);
                        if (child2 instanceof ActionBarPopupWindow.GapView) {
                            ((ActionBarPopupWindow.GapView) child2).setColor(color);
                        }
                    }
                } else if (child instanceof ActionBarPopupWindow.GapView) {
                    ((ActionBarPopupWindow.GapView) child).setColor(color);
                }
            }
        }
        return this;
    }

    private void bindGapBackgroundColor(ThemeBind.Spec spec) {
        if (layout == null) {
            return;
        }
        for (int j = 0; j < layout.getChildCount(); ++j) {
            View child = j == layout.getChildCount() - 1 ? lastLayout : layout.getChildAt(j);
            if (child instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout) {
                ActionBarPopupWindow.ActionBarPopupWindowLayout l = (ActionBarPopupWindow.ActionBarPopupWindowLayout) child;
                for (int i = 0; i < l.getItemsCount(); ++i) {
                    View child2 = l.getItemAt(i);
                    if (child2 instanceof ActionBarPopupWindow.GapView) {
                        ThemeBind.backgroundColor(child2, spec, resourcesProvider);
                    }
                }
            } else if (child instanceof ActionBarPopupWindow.GapView) {
                ThemeBind.backgroundColor(child, spec, resourcesProvider);
            }
        }
    }

    private Integer textColor, iconColor;
    public ItemOptions setColors(int textColor, int iconColor) {
        this.textColor = textColor;
        this.iconColor = iconColor;
        for (int j = 0; j < layout.getChildCount(); ++j) {
            View child = j == layout.getChildCount() - 1 ? lastLayout : layout.getChildAt(j);
            if (child instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout) {
                ActionBarPopupWindow.ActionBarPopupWindowLayout l = (ActionBarPopupWindow.ActionBarPopupWindowLayout) child;
                for (int i = 0; i < l.getItemsCount(); ++i) {
                    View child2 = l.getItemAt(i);
                    if (child2 instanceof ActionBarMenuSubItem) {
                        ((ActionBarMenuSubItem) child2).setColors(textColor, iconColor);
                    }
                }
            } else if (child instanceof ActionBarMenuSubItem) {
                ((ActionBarMenuSubItem) child).setColors(textColor, iconColor);
            }
        }
        return this;
    }

    private Integer selectorColor;
    public ItemOptions setSelectorColor(int selectorColor) {
        this.selectorColor = selectorColor;
        for (int j = 0; j < layout.getChildCount(); ++j) {
            View child = j == layout.getChildCount() - 1 ? lastLayout : layout.getChildAt(j);
            if (child instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout) {
                ActionBarPopupWindow.ActionBarPopupWindowLayout l = (ActionBarPopupWindow.ActionBarPopupWindowLayout) child;
                for (int i = 0; i < l.getItemsCount(); ++i) {
                    View child2 = l.getItemAt(i);
                    if (child2 instanceof ActionBarMenuSubItem) {
                        ((ActionBarMenuSubItem) child2).setSelectorColor(selectorColor);
                    }
                }
            } else if (child instanceof ActionBarMenuSubItem) {
                ((ActionBarMenuSubItem) child).setSelectorColor(selectorColor);
            }
        }
        return this;
    }

    public float getOffsetX() {
        return offsetX;
    }

    public float getOffsetY() {
        return offsetY;
    }

    private ValueAnimator dimAnimator;
    private void dismissDim(ViewGroup container) {
        if (dimView == null) {
            return;
        }
        DimView dimViewFinal = dimView;
        dimView = null;
        dimViewFinal.leaving = leaveScrimInPlace && allowMoveScrim;
        if (dimAnimator != null) {
            dimAnimator.cancel();
        }
        dimAnimator = ValueAnimator.ofFloat(dimViewFinal.dimProgress, 0);
        dimAnimator.addUpdateListener((anm) -> {
            final float t = (float) anm.getAnimatedValue();
            dimViewFinal.setProgress(t);
        });
        dimAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                dimViewFinal.setProgress(0);
                dimViewFinal.invalidate();

                AndroidUtilities.removeFromParent(dimViewFinal);
                container.getViewTreeObserver().removeOnPreDrawListener(preDrawListener);
                // [NEWS-FEED] a row that left the list stays hidden to the end of its removal (its rebind shows it again)
                if (hideScrimUnder && !dimViewFinal.leaving) {
                    setScrimHidden(false);
                    if (scrimView instanceof GiftSheet.GiftCell) {
                        ((GiftSheet.GiftCell) scrimView).invalidateCustom();
                    }
                }
            }
        });
        if (dimViewFinal.leaving) {
            dimAnimator.setDuration(220);
            dimAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT);
        } else if (allowMoveScrim && menuFollowsMovingScrim) {
            // [NEWS-ADS] A brisk close: the card flies back and the blur clears in 250ms (the quint's long tail kept the
            // blur lingering after the card had landed).
            dimAnimator.setDuration(250);
            dimAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT);
        } else if (allowMoveScrim) {
            dimAnimator.setDuration(380);
            dimAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        } else {
            dimAnimator.setDuration(150);
        }
        dimAnimator.start();
    }

    public void updateColors() {
        // TODO
    }

    public boolean isShown() {
        return actionBarPopupWindow != null && actionBarPopupWindow.isShowing() || menuOverlayShown;
    }

    private org.telegram.ui.ActionBar.SimpleActionBarMenuOverlay menuOverlay;
    private org.telegram.ui.ActionBar.MenuOverlayHost menuOverlayHost;
    private boolean menuOverlayShown;

    /**
     * Shows the options in the screen's menu overlay instead of a popup window: the menu grows out of the host
     * (a header button, a pill). Only for options without swipe back pages.
     */
    public ItemOptions setMenuOverlay(org.telegram.ui.ActionBar.SimpleActionBarMenuOverlay overlay, org.telegram.ui.ActionBar.MenuOverlayHost host) {
        this.menuOverlay = overlay;
        this.menuOverlayHost = host;
        return this;
    }

    private boolean showInMenuOverlay() {
        if (menuOverlay == null || menuOverlayHost == null || layout != lastLayout || swipeback) {
            return false;
        }
        menuOverlay.setOnClosed(() -> {
            menuOverlayShown = false;
            if (dismissListener != null) {
                final Runnable listener = dismissListener;
                dismissListener = null;
                listener.run();
            }
        });
        menuOverlayShown = true;
        menuOverlay.open(menuOverlayHost, lastLayout);
        return true;
    }

    public ItemOptions setOnDismiss(Runnable dismissListener) {
        this.dismissListener = dismissListener;
        return this;
    }

    public void dismiss() {
        dismiss(true);
    }

    public void dismiss(boolean animated) {
        if (dontDismiss) {
            dontDismiss = false;
            return;
        }
        if (menuOverlayShown && menuOverlay != null) {
            menuOverlay.close(animated);
        } else if (actionBarPopupWindow != null) {
            actionBarPopupWindow.dismiss(animated);
        } else if (dismissListener != null) {
            dismissListener.run();
        }
    }

    private boolean dontDismiss;
    public void dontDismiss() {
        dontDismiss = true;
    }

    /**
     * [NEWS-PREVIEW] The menu's window takes every touch while it shows (a touch outside it closes it): a tall card is
     * moved from there. A drag outside the menu moves the card up and down and a fling carries on; a tap closes the
     * menu as before.
     */
    private void installScrimScroll() {
        final View.OnTouchListener previous = actionBarPopupWindow.getTouchInterceptor();
        final int touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        final OverScroller scroller = new OverScroller(context);
        final Runnable[] fling = new Runnable[1];
        fling[0] = () -> {
            if (dimView == null || !scroller.computeScrollOffset()) return;
            moveScrimScroll = Math.max(0, Math.min(moveScrimMaxScroll, scroller.getCurrY()));
            dimView.invalidate();
            dimView.postOnAnimation(fling[0]);
        };
        actionBarPopupWindow.setTouchInterceptor(new View.OnTouchListener() {
            private boolean tracking, dragging;
            private float startY, lastY;
            private VelocityTracker velocity;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                final DimView dim = dimView;
                final int action = e.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    final boolean inMenu = e.getX() >= 0 && e.getX() < v.getWidth() && e.getY() >= 0 && e.getY() < v.getHeight();
                    tracking = dim != null && !inMenu;
                    if (tracking) {
                        scroller.forceFinished(true);
                        dragging = false;
                        startY = lastY = e.getRawY();
                        if (velocity != null) velocity.recycle();
                        velocity = VelocityTracker.obtain();
                        velocity.addMovement(e);
                        return true;
                    }
                } else if (tracking) {
                    if (velocity != null) velocity.addMovement(e);
                    final float y = e.getRawY();
                    if (action == MotionEvent.ACTION_MOVE) {
                        if (!dragging && Math.abs(y - startY) > touchSlop) {
                            dragging = true;
                            lastY = y;
                        }
                        if (dragging && dim != null) {
                            moveScrimScroll = Math.max(0, Math.min(moveScrimMaxScroll, moveScrimScroll + lastY - y));
                            lastY = y;
                            dim.invalidate();
                        }
                    } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                        tracking = false;
                        if (dragging && velocity != null && dim != null) {
                            velocity.computeCurrentVelocity(1000);
                            scroller.fling(0, (int) moveScrimScroll, 0, (int) -velocity.getYVelocity(), 0, 0, 0, (int) moveScrimMaxScroll);
                            dim.postOnAnimation(fling[0]);
                        } else if (action == MotionEvent.ACTION_UP && !dragging) {
                            dismiss();
                        }
                        if (velocity != null) {
                            velocity.recycle();
                            velocity = null;
                        }
                    }
                    return true;
                }
                return previous != null && previous.onTouch(v, e);
            }
        });
    }

    private View.OnTouchListener hoverReleaseListener;
    private View hoveredItem;
    private final int[] hoverLoc = new int[2];

    private void installHoverReleaseListener() {
        if (scrimView == null) return;
        if (scrimView.getParent() != null) {
            scrimView.getParent().requestDisallowInterceptTouchEvent(true);
        }
        final WeakReference<ItemOptions> weakSelf = new WeakReference<>(this);
        scrimView.setOnTouchListener(hoverReleaseListener = (v, event) -> {
            final ItemOptions self = weakSelf.get();
            if (self == null || self.actionBarPopupWindow == null || !self.actionBarPopupWindow.isShowing()) {
                v.setOnTouchListener(null);
                return false;
            }
            if (v.getParent() != null) {
                v.getParent().requestDisallowInterceptTouchEvent(true);
            }
            final int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_MOVE) {
                self.updateHover((int) event.getRawX(), (int) event.getRawY());
            } else if (action == MotionEvent.ACTION_UP) {
                self.releaseHover((int) event.getRawX(), (int) event.getRawY());
                v.setOnTouchListener(null);
                self.hoverReleaseListener = null;
            } else if (action == MotionEvent.ACTION_CANCEL) {
                self.cancelHover();
                v.setOnTouchListener(null);
                self.hoverReleaseListener = null;
            }
            return true;
        });
    }

    private void clearHoverListener() {
        cancelHover();
        if (hoverReleaseListener != null && scrimView != null) {
            scrimView.setOnTouchListener(null);
        }
        hoverReleaseListener = null;
    }

    /**
     * The rest of the long press that opened the menu in an overlay, handed over by the screen: the item under the finger
     * is highlighted and chosen on release.
     */
    public void onLongPressTouchEvent(MotionEvent event) {
        final int action = event.getActionMasked();
        if (!isShown() || action == MotionEvent.ACTION_CANCEL) {
            cancelHover();
        } else if (action == MotionEvent.ACTION_MOVE) {
            updateHover((int) event.getRawX(), (int) event.getRawY());
        } else if (action == MotionEvent.ACTION_UP) {
            releaseHover((int) event.getRawX(), (int) event.getRawY());
        }
    }

    private void updateHover(int rawX, int rawY) {
        View hit = findItemAt(layout, rawX, rawY);
        if (hit != hoveredItem) {
            if (hoveredItem != null) {
                hoveredItem.setPressed(false);
            }
            hoveredItem = hit;
            if (hoveredItem != null) {
                hoveredItem.setPressed(true);
            }
        }
        if (hoveredItem != null) {
            hoveredItem.getLocationOnScreen(hoverLoc);
            hoveredItem.drawableHotspotChanged(rawX - hoverLoc[0], rawY - hoverLoc[1]);
        }
    }

    private void releaseHover(int rawX, int rawY) {
        updateHover(rawX, rawY);
        if (hoveredItem != null) {
            View target = hoveredItem;
            hoveredItem = null;
            target.setPressed(false);
            target.performClick();
        }
    }

    private void cancelHover() {
        if (hoveredItem != null) {
            hoveredItem.setPressed(false);
            hoveredItem = null;
        }
    }

    private static View findItemAt(View root, int rawX, int rawY) {
        if (root == null || root.getVisibility() != View.VISIBLE) return null;
        int[] loc = new int[2];
        root.getLocationOnScreen(loc);
        int l = loc[0], t = loc[1];
        int r = l + root.getWidth(), b = t + root.getHeight();
        if (rawX < l || rawX >= r || rawY < t || rawY >= b) return null;
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = vg.getChildCount() - 1; i >= 0; i--) {
                View deeper = findItemAt(vg.getChildAt(i), rawX, rawY);
                if (deeper != null) return deeper;
            }
        }
        if (root.isClickable() && root.isEnabled() && !(root instanceof ActionBarPopupWindow.GapView)) {
            return root;
        }
        return null;
    }

    public static void getPointOnScreen(View v, ViewGroup finalContainer, float[] point) {
        if (v == null || finalContainer == null) return;
        float x = 0;
        float y = 0;
        while (v != finalContainer) {
            y += v.getY();
            x += v.getX();
            if (v instanceof ScrollView || v instanceof HorizontalScrollView) {
                x -= v.getScrollX();
                y -= v.getScrollY();
            }
            if (!(v.getParent() instanceof View)) {
                break;
            }
            v = (View) v.getParent();
            if (!(v instanceof ViewGroup)) {
                return;
            }
        }
        x -= finalContainer.getPaddingLeft();
        y -= finalContainer.getPaddingTop();
        point[0] = x;
        point[1] = y;
    }

    public ItemOptions setViewAdditionalOffsets(int left, int top, int right, int bottom) {
        viewAdditionalOffsets.set(left, top, right, bottom);
        return this;
    }

    public class DimView extends View {
        /** [NEWS-ADS] Closing with the card fading out in place (see leaveScrimInPlace). */
        boolean leaving;

        private final Bitmap cachedBitmap;
        private final Paint cachedBitmapPaint;

        private Bitmap blurBitmap;
        private Paint blurPaint;

        public final float clipTop;
        public final float clipBottom;
        private final int dim;

        private final Path clipPath = new Path();
        private final RectF bounds = new RectF();

        private float moveToX, moveToY;

        public float dimProgress;
        public void setProgress(float progress) {
            if (dimProgress == progress) return;
            dimProgress = progress;
            invalidate();
        }

        public DimView(Context context) {
            super(context);

            if (scrimView != null && scrimView.getParent() instanceof View) {
                clipTop = ((View) scrimView.getParent()).getY() + scrimView.getY();
                clipBottom = allowMoveScrim ? Math.min(dp(10+48+10), Math.max(0, ((View) scrimView.getParent()).getY() + scrimView.getY() + scrimView.getHeight())) : 0; // TODO
            } else {
                clipTop = 0;
                clipBottom = 0;
            }
            dim = ColorUtils.setAlphaComponent(0x00000000, dimAlpha);

            if (drawScrim && scrimView instanceof UserCell && fragment instanceof ProfileActivity) {
                cachedBitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                cachedBitmap = Bitmap.createBitmap(scrimView.getWidth() + viewAdditionalOffsets.width(), scrimView.getHeight() + viewAdditionalOffsets.height(), Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(cachedBitmap);
                canvas.translate(viewAdditionalOffsets.left, viewAdditionalOffsets.top);
                scrimView.draw(canvas);
            } else {
                cachedBitmapPaint = null;
                cachedBitmap = null;
            }

            if (blur || blurForMenu) {
                blurPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                scrimView.setAlpha(0.0f);
                ScrimOptions.makeGlobalBlurBitmaps(pointContainer, (bitmapBg, bitmapOptions) -> {
                    scrimView.setAlpha(1.0f);
                    if (blur) blurBitmap = bitmapBg;
                    if (scrimBlur3SourceBitmap != null) {
                        scrimBlur3SourceBitmap.setBitmap(bitmapOptions);
                        Blur3Utils.checkBitmapSourceMatrixScale(scrimBlur3SourceBitmap, DimView.this);
                        if (layout != null) {
                            layout.invalidate();
                        }
                    }
                });
            }
        }

        private final Path occlusionPath = new Path();
        private final int[] occluderLocation = new int[2], dimLocation = new int[2];

        /**
         * The fades over the content are drawn again over the scrim, inside its bounds: it is under them where the
         * list's row was, and they leave it as the menu opens and come back over it as it closes. The canvas is in
         * the scrim's coordinates, placed at ({@code x}, {@code y}) and scaled about its top centre.
         */
        private void drawOverlays(Canvas canvas, float x, float y, float scale) {
            final float alpha = 1f - dimProgress;
            if (overlays == null || overlays.isEmpty() || alpha <= 0) return;
            getLocationInWindow(dimLocation);
            canvas.save();
            canvas.clipRect(0, 0, scrimView.getWidth(), scrimView.getHeight());
            canvas.scale(1f / scale, 1f / scale, scrimView.getWidth() / 2f, 0);
            canvas.translate(-x, -y);
            for (View overlay : overlays) {
                if (!overlay.isShown() || overlay.getAlpha() <= 0) continue;
                overlay.getLocationInWindow(occluderLocation);
                canvas.save();
                canvas.translate(occluderLocation[0] - dimLocation[0], occluderLocation[1] - dimLocation[1]);
                canvas.saveLayerAlpha(0, 0, overlay.getWidth(), overlay.getHeight(), (int) (0xFF * alpha * overlay.getAlpha()));
                overlay.draw(canvas);
                canvas.restore();
                canvas.restore();
            }
            canvas.restore();
        }

        /** The shapes the occluders draw over the content, in this view's coordinates; false when there are none. */
        private boolean buildOcclusionPath() {
            occlusionPath.rewind();
            getLocationInWindow(dimLocation);
            for (View occluder : occluders) {
                if (!occluder.isShown() || occluder.getAlpha() <= 0) continue;
                occluder.getLocationInWindow(occluderLocation);
                final float dx = occluderLocation[0] - dimLocation[0], dy = occluderLocation[1] - dimLocation[1];
                ((ScrimOccluder) occluder).getScrimOcclusions(shape -> occlusionPath.addPath(shape, dx, dy));
            }
            return !occlusionPath.isEmpty();
        }

        private Paint occlusionPaint;

        /**
         * [NEWS-PREVIEW] Erases the occluders' shapes from the scrim drawn since {@code layer} by {@code amount}: a moving
         * scrim comes out from under them and goes back under them gradually instead of at one frame.
         */
        private void eraseOccluders(Canvas canvas, int layer, float amount) {
            if (occlusionPaint == null) {
                occlusionPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                occlusionPaint.setColor(0xFF000000);
                occlusionPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
            }
            occlusionPaint.setAlpha((int) (0xFF * amount));
            canvas.drawPath(occlusionPath, occlusionPaint);
            canvas.restoreToCount(layer);
        }

        /** Cuts the shapes the occluders draw over the content out of the scrim: it passes under them, visible around them. */
        private void clipOutOccluders(Canvas canvas) {
            if (!buildOcclusionPath()) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                canvas.clipOutPath(occlusionPath);
            } else {
                canvas.clipPath(occlusionPath, android.graphics.Region.Op.DIFFERENCE);
            }
        }

        private Paint cutFadePaint;
        private LinearGradient cutFadeGradient;
        private final Matrix cutFadeMatrix = new Matrix();

        /**
         * [NEWS-PREVIEW] Erases the card under the menu ({@code bottom}, in the card's px) and fades it out over the menu's
         * top: shorter as less of the card is left under it, none once its bottom is over the menu. The same over the top
         * inset ({@code top}) once it is moved up past it.
         */
        private void drawCutFade(Canvas canvas, float top, float bottom, float scale, float progress) {
            if (progress <= 0) return;
            final float overflowBottom = scrimView.getHeight() - bottom, overflowTop = top;
            if (overflowBottom <= 0 && overflowTop <= 0) return;
            if (cutFadePaint == null) {
                cutFadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                cutFadeGradient = new LinearGradient(0, 0, 0, 1, 0x00000000, 0xFF000000, Shader.TileMode.CLAMP);
                cutFadePaint.setShader(cutFadeGradient);
                cutFadePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
            }
            cutFadePaint.setAlpha((int) (0xFF * progress));
            final float margin = dp(16) / scale, maxFade = dp(56) / scale;
            if (overflowBottom > 0) {
                final float fade = Math.min(maxFade, overflowBottom);
                cutFadeMatrix.reset();
                cutFadeMatrix.postScale(1f, Math.max(1f, fade));
                cutFadeMatrix.postTranslate(0, bottom - fade);
                cutFadeGradient.setLocalMatrix(cutFadeMatrix);
                canvas.drawRect(-margin, bottom - fade, scrimView.getWidth() + margin, scrimView.getHeight() + margin, cutFadePaint);
            }
            if (overflowTop > 0) {
                final float fade = Math.min(maxFade, overflowTop);
                cutFadeMatrix.reset();
                cutFadeMatrix.postScale(1f, -Math.max(1f, fade));
                cutFadeMatrix.postTranslate(0, top + fade);
                cutFadeGradient.setLocalMatrix(cutFadeMatrix);
                canvas.drawRect(-margin, -margin, scrimView.getWidth() + margin, top + fade, cutFadePaint);
            }
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            Blur3Utils.checkBitmapSourceMatrixScale(scrimBlur3SourceBitmap, DimView.this);
            if (layout != null) {
                layout.invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);

            if (blurBitmap != null) {
                canvas.save();
                final float scale = Math.max((float) getWidth() / blurBitmap.getWidth(), (float) getHeight() / blurBitmap.getHeight());
                canvas.scale(scale, scale);
                blurPaint.setAlpha((int) (0xFF * dimProgress));
                canvas.drawBitmap(blurBitmap, 0, 0, blurPaint);
                canvas.restore();
            } else {
                canvas.drawColor(Theme.multAlpha(dim, dimProgress));
            }

            if (!drawScrim) {
            } else if (cachedBitmap != null && scrimView.getParent() instanceof View) {
                canvas.save();
                if (clipTop < 1) {
                    canvas.clipRect(-viewAdditionalOffsets.left, -viewAdditionalOffsets.top + point[1] - clipTop * (blur ? 1.0f - dimProgress : 1.0f) + 1, getMeasuredWidth() + viewAdditionalOffsets.right, getMeasuredHeight() + viewAdditionalOffsets.bottom);
                }
                if (allowMoveScrim) {
                    getPointOnScreen(scrimView, pointContainer, point);
                    canvas.translate(lerp(point[0], moveToX, dimProgress), lerp(point[1], moveToY, dimProgress));
                } else {
                    canvas.translate(point[0], point[1]);
                }

                if (scrimViewBackground != null) {
                    if (scrimViewBackground.getIntrinsicWidth() > 0 && scrimViewBackground.getIntrinsicHeight() > 0) {
                        scrimViewBackground.setBounds(
                            -viewAdditionalOffsets.left + (scrimView.getWidth() + viewAdditionalOffsets.right - scrimViewBackground.getIntrinsicWidth()) / 2,
                            -viewAdditionalOffsets.top + (scrimView.getHeight() + viewAdditionalOffsets.bottom - scrimViewBackground.getIntrinsicHeight()) / 2,
                            -viewAdditionalOffsets.left + (scrimView.getWidth() + viewAdditionalOffsets.right + scrimViewBackground.getIntrinsicWidth()) / 2,
                            -viewAdditionalOffsets.top + (scrimView.getHeight() + viewAdditionalOffsets.bottom + scrimViewBackground.getIntrinsicHeight()) / 2
                        );
                    } else {
                        scrimViewBackground.setBounds(
                            -viewAdditionalOffsets.left,
                            -viewAdditionalOffsets.top,
                            scrimView.getWidth() + viewAdditionalOffsets.right,
                            scrimView.getHeight() + viewAdditionalOffsets.bottom
                        );
                    }
                    scrimViewBackground.draw(canvas);
                }
                if (scrimViewPadding > 0 || scrimViewRoundRadius > 0) {
                    clipPath.rewind();
                    AndroidUtilities.rectTmp.set(-viewAdditionalOffsets.left + scrimViewPadding * dimProgress, -viewAdditionalOffsets.top + scrimViewPadding * getAlpha(), -viewAdditionalOffsets.left + cachedBitmap.getWidth() - scrimViewPadding * getAlpha(), -viewAdditionalOffsets.top + cachedBitmap.getHeight() - scrimViewPadding * getAlpha());
                    clipPath.addRoundRect(AndroidUtilities.rectTmp, scrimViewRoundRadius * dimProgress, scrimViewRoundRadius * dimProgress, Path.Direction.CW);
                    canvas.clipPath(clipPath);
                }
                cachedBitmapPaint.setAlpha(0xFF);
                canvas.drawBitmap(cachedBitmap, -viewAdditionalOffsets.left, -viewAdditionalOffsets.top, cachedBitmapPaint);
                canvas.restore();
            } else if (scrimView != null && scrimView.getParent() instanceof View) {
                // [NEWS-PREVIEW] A moving scrim is under the occluders only where it is in the content: in its place, and
                // less as it lifts (more as it lands). Lifted, it is over everything, as the blur is.
                final float occlusion = occluders == null ? 0f : allowMoveScrim ? 1f - (leaving ? 1f : dimProgress) : 1f;
                int occlusionLayer = -1;
                if (occlusion > 0f && occlusion < 1f && buildOcclusionPath()) {
                    occlusionLayer = canvas.saveLayer(0, 0, getWidth(), getHeight(), null);
                }
                canvas.save();
                if (occluders != null) {
                    if (occlusion >= 1f) clipOutOccluders(canvas);
                } else if (clipTop < 1 || clipBottom != 0) {
                    if (allowMoveScrim) {
                        canvas.clipRect(-viewAdditionalOffsets.left, lerp(-viewAdditionalOffsets.top + point[1] - clipTop * (blur ? 1.0f - dimProgress : 1.0f) + 1, 0, dimProgress), getMeasuredWidth() + viewAdditionalOffsets.right, getMeasuredHeight() + viewAdditionalOffsets.bottom - clipBottom * (1f - dimProgress));
                    } else {
                        canvas.clipRect(-viewAdditionalOffsets.left, -viewAdditionalOffsets.top + point[1] - clipTop * (blur ? 1.0f - dimProgress : 1.0f) + 1, getMeasuredWidth() + viewAdditionalOffsets.right, getMeasuredHeight() + viewAdditionalOffsets.bottom);
                    }
                }
                final float moveProgress = leaving ? 1f : dimProgress;
                if (leaving) {
                    canvas.saveLayerAlpha(-viewAdditionalOffsets.left, -viewAdditionalOffsets.top, getWidth() + viewAdditionalOffsets.right, getHeight() + viewAdditionalOffsets.bottom, (int) (0xFF * dimProgress));
                }
                final float scrimX, scrimY, scrimScale;
                if (allowMoveScrim) {
                    getPointOnScreen(scrimView, pointContainer, point);
                    scrimX = lerp(point[0], moveToX, moveProgress);
                    scrimY = lerp(point[1], moveToY - moveScrimScroll, moveProgress);
                    scrimScale = lerp(1f, moveScrimScale, moveProgress);
                    canvas.translate(scrimX, scrimY);
                    if (scrimScale != 1f) {
                        canvas.scale(scrimScale, scrimScale, scrimView.getWidth() / 2f, 0);
                    }
                } else {
                    scrimX = point[0];
                    scrimY = point[1];
                    scrimScale = 1f;
                    canvas.translate(point[0], point[1]);
                }

                final float w, h;
                if (animateToWidth != 0 && animateToHeight != 0) {
                    w = lerp(scrimView.getWidth(), animateToWidth, moveProgress);
                    h = lerp(scrimView.getHeight(), animateToHeight, moveProgress);
                } else {
                    w = scrimView.getWidth();
                    h = scrimView.getHeight();
                }

                // [NEWS-PREVIEW] A card taller than the space over its menu fades out where it goes under the menu.
                final boolean cut = allowMoveScrim && moveScrimMaxScroll > 0;
                int cutLayer = -1;
                if (cut) {
                    final float margin = dp(16) / scrimScale; // the card's shadow
                    cutLayer = canvas.saveLayer(-margin, -margin, scrimView.getWidth() + margin, scrimView.getHeight() + margin, null);
                }

                if (scrimViewBackground != null) {
                    if (scrimViewBackground.getIntrinsicWidth() > 0 && scrimViewBackground.getIntrinsicHeight() > 0) {
                        scrimViewBackground.setBounds(
                            -viewAdditionalOffsets.left + (scrimView.getWidth() + viewAdditionalOffsets.right - scrimViewBackground.getIntrinsicWidth()) / 2,
                            -viewAdditionalOffsets.top + (scrimView.getHeight() + viewAdditionalOffsets.bottom - scrimViewBackground.getIntrinsicHeight()) / 2,
                            -viewAdditionalOffsets.left + (scrimView.getWidth() + viewAdditionalOffsets.right + scrimViewBackground.getIntrinsicWidth()) / 2,
                            -viewAdditionalOffsets.top + (scrimView.getHeight() + viewAdditionalOffsets.bottom + scrimViewBackground.getIntrinsicHeight()) / 2
                        );
                    } else {
                        scrimViewBackground.setBounds(
                            -viewAdditionalOffsets.left,
                            -viewAdditionalOffsets.top,
                            scrimView.getWidth() + viewAdditionalOffsets.right,
                            scrimView.getHeight() + viewAdditionalOffsets.bottom
                        );
                    }
                    scrimViewBackground.setAlpha((int) (0xFF * (leaving ? 1f : dimProgress)));
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && scrimViewBackground instanceof ShapeDrawable) {
                        final Paint paint = ((ShapeDrawable) scrimViewBackground).getPaint();
                        paint.setShadowLayer(
                            paint.getShadowLayerRadius(),
                            paint.getShadowLayerDx(),
                            paint.getShadowLayerDy(),
                            Theme.multAlpha(scrimViewBackgroundShadowColor, dimProgress)
                        );
                    }
                    scrimViewBackground.draw(canvas);
                }
                final int contentSave = canvas.save();
                if (scrimViewPadding > 0 || scrimViewRoundRadius > 0) {
                    clipPath.rewind();
                    if (scrimView instanceof ScrimView) {
                        ((ScrimView) scrimView).getBounds(bounds);
                    } else {
                        bounds.set(0, 0, getWidth(), getHeight());
                    }
                    AndroidUtilities.rectTmp.set(
                        -viewAdditionalOffsets.left + bounds.left + scrimViewPadding * dimProgress,
                        -viewAdditionalOffsets.top + bounds.top + scrimViewPadding * dimProgress,
                        -viewAdditionalOffsets.left + bounds.right - scrimViewPadding * dimProgress,
                        -viewAdditionalOffsets.top + bounds.bottom - scrimViewPadding * dimProgress
                    );
                    clipPath.addRoundRect(AndroidUtilities.rectTmp, scrimViewRoundRadius * (leaving ? 1f : dimProgress), scrimViewRoundRadius * (leaving ? 1f : dimProgress), Path.Direction.CW);
                    canvas.clipPath(clipPath);
                }
                if (scrimView instanceof SharedPhotoVideoCell2) {
                    if (scrimView.getAlpha() >= 1) {
                        ((SharedPhotoVideoCell2) scrimView).customDraw(this, canvas, w, h, dimProgress);
                    } else {
                        canvas.saveLayerAlpha(0, 0, w, h, (int) (0xFF * dimProgress), Canvas.ALL_SAVE_FLAG);
                        final float s = lerp(1.0f, 0.9f, dimProgress);
                        canvas.scale(s, s, w / 2.0f, h / 2.0f);
                        ((SharedPhotoVideoCell2) scrimView).customDraw(this, canvas, w, h, dimProgress);
                        canvas.restore();
                    }
                } else if (scrimView instanceof GiftSheet.GiftCell && animateToWidth != 0 && animateToHeight != 0) {
                    ((GiftSheet.GiftCell) scrimView).setLiftedOnGlass(drawScrimGlass(canvas, scrimX, scrimY, w, h, dimProgress));
                    if (scrimView.getAlpha() >= 1) {
                        ((GiftSheet.GiftCell) scrimView).customDraw(this, canvas, w, h, dimProgress);
                    } else {
                        canvas.saveLayerAlpha(0, 0, w, h, (int) (0xFF * dimProgress), Canvas.ALL_SAVE_FLAG);
                        final float s = lerp(1.0f, 0.9f, dimProgress);
                        canvas.scale(s, s, w / 2.0f, h / 2.0f);
                        ((GiftSheet.GiftCell) scrimView).customDraw(this, canvas, w, h, dimProgress);
                        canvas.restore();
                    }
                } else {
                    if (allowMoveScrim && !moveScrimOpaque) {
                        canvas.saveLayerAlpha(0, 0, scrimView.getWidth(), scrimView.getHeight(), (int) (0xFF * dimProgress), Canvas.ALL_SAVE_FLAG);
                    } else {
                        canvas.save();
                    }
                    if (scrimView instanceof ScrimView) {
                        ((ScrimView) scrimView).drawScrim(canvas, dimProgress);
                    } else {
                        canvas.translate(-scrimView.getScrollX(), -scrimView.getScrollY());
                        scrimView.draw(canvas);
                    }
                    canvas.restore();
                }
                drawOverlays(canvas, scrimX, scrimY, scrimScale);
                canvas.restoreToCount(contentSave);
                if (cut) {
                    drawCutFade(canvas, (moveScrimTop - scrimY) / scrimScale, (moveScrimClipY - scrimY) / scrimScale, scrimScale, moveProgress);
                    canvas.restoreToCount(cutLayer);
                }
                if (leaving) canvas.restore();
                canvas.restore();
                if (occlusionLayer >= 0) eraseOccluders(canvas, occlusionLayer, occlusion);
            }
        }
    }

    private BlurredBackgroundDrawable scrimGlass;
    private final RectF scrimGlassRect = new RectF();

    /**
     * Under a lifted gift, the menu's glass: the same source and colours, the card's shape, in by the dim's progress.
     * False where the menu has no glass.
     */
    private boolean drawScrimGlass(Canvas canvas, float scrimX, float scrimY, float w, float h, float progress) {
        if (!blurForMenu || scrimBlur3SourceBitmap == null) {
            return false;
        }
        final int padding = dp(8);
        if (scrimGlass == null) {
            scrimGlass = new BlurredBackgroundDrawableViewFactory(scrimBlur3SourceBitmap)
                .create(null, true)
                .setColorProvider(menuGlassColors != null ? menuGlassColors : BlurredBackgroundProviderImpl.scrimMenuBackground(resourcesProvider))
                .setPadding(padding)
                .setHasPadding(true)
                .setRadius(dp(11));
        }
        GiftSheet.GiftCell.getCardRect(scrimGlassRect, w, h);
        scrimGlass.setBounds(
            (int) scrimGlassRect.left - padding, (int) scrimGlassRect.top - padding,
            (int) Math.ceil(scrimGlassRect.right) + padding, (int) Math.ceil(scrimGlassRect.bottom) + padding
        );
        scrimGlass.setSourceOffset(scrimX, scrimY);
        scrimGlass.setAlpha((int) (0xFF * progress));
        scrimGlass.draw(canvas);
        return true;
    }

    /**
     * A view drawn over its fragment's content, such as a glass pill of the header or the tab bar. A scrim moving out
     * of the content and back passes under the shapes it hands over, in its own coordinates, instead of being clipped
     * to the content's rect; see {@link BaseFragment#clipsScrimUnderOccluders()}.
     */
    public interface ScrimOccluder {
        void getScrimOcclusions(Utilities.Callback<Path> shapes);
    }

    /**
     * A view drawing a fade over its fragment's content (under the header, over the tab bar). While a menu opens out of
     * the content and closes back into it, the lifted item is under it as the rest of the content is: it is drawn
     * again over the item, fading out as the menu opens and in as it closes; see {@link BaseFragment#clipsScrimUnderOccluders()}.
     */
    public interface ScrimOverlay {
    }

    public static interface ScrimView {
        /**
         * With {@link #hideScrimUnder()}: hides the view in its place while the menu draws it. A view in a list under
         * glass may hide itself from the screen only, so the glass, which captures the list, keeps it.
         */
        default void setScrimHidden(boolean hidden) {
            if (this instanceof View) {
                ((View) this).setVisibility(hidden ? View.INVISIBLE : View.VISIBLE);
            }
        }

        default void drawScrim(Canvas canvas, float progress) {
            if (this instanceof View) {
                ((View) this).draw(canvas);
            }
        }
        default void getBounds(RectF bounds) {
            if (this instanceof View) {
                View view = (View) this;
                bounds.set(0, 0, view.getWidth(), view.getHeight());
            }
        }
    }


    public static void addAlbumsItemOptions(ItemOptions options, StoriesController.StoriesCollections collections, HashSet<Integer> checkedSet, boolean canAddNewAlbum, Runnable onAlbumAdd, Utilities.Callback<StoriesController.StoryAlbum> onChange) {
        final ScrollView collectionsScrollView = new ScrollView(options.getContext()) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(
                        widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(Math.min(dp(260), MeasureSpec.getSize(heightMeasureSpec)), MeasureSpec.getMode(heightMeasureSpec))
                );
            }
        };
        final LinearLayout collectionsLayout = new LinearLayout(options.getContext());
        collectionsScrollView.addView(collectionsLayout);
        collectionsLayout.setOrientation(LinearLayout.VERTICAL);
        options.addView(collectionsScrollView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        if (canAddNewAlbum && onAlbumAdd != null) {
            final ActionBarMenuSubItem subitem = new ActionBarMenuSubItem(options.getContext(), 2, false, false, options.resourcesProvider);
            subitem.setPadding(dp(18), 0, dp(18), 0);
            subitem.setColorKeys(Theme.key_actionBarDefaultSubmenuItem, Theme.key_actionBarDefaultSubmenuItemIcon);
            subitem.setSelectorColorKey(Theme.key_actionBarDefaultSubmenuItem, .12f);
            subitem.setTextAndIcon(getString(R.string.StoriesAlbumNewAlbum), R.drawable.menu_album_add);
            subitem.setOnClickListener(v -> {
                onAlbumAdd.run();
            });
            collectionsLayout.addView(subitem, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        for (StoriesController.StoryAlbum album: collections.collections) {
            final int albumId = album.album_id;
            final boolean checked = checkedSet.contains(albumId);

            final ActionBarMenuSubItem subitem = new ActionBarMenuSubItem(options.getContext(), 2, false, false, options.resourcesProvider);
            subitem.setChecked(checked);
            subitem.setPadding(dp(18), 0, dp(18), 0);
            subitem.setColorKeys(Theme.key_actionBarDefaultSubmenuItem, Theme.key_actionBarDefaultSubmenuItemIcon);
            subitem.setSelectorColorKey(Theme.key_actionBarDefaultSubmenuItem, .12f);
            if (album.icon_photo != null && album.icon_photo.sizes != null) {
                TLRPC.PhotoSize currentPhotoObjectThumb = FileLoader.getClosestPhotoSizeWithSize(album.icon_photo.sizes, 50);
                TLRPC.PhotoSize currentPhotoObject = FileLoader.getClosestPhotoSizeWithSize(album.icon_photo.sizes, dp(24), false, currentPhotoObjectThumb, true);
                if (currentPhotoObject == currentPhotoObjectThumb) {
                    currentPhotoObjectThumb = null;
                }
                /*if (messageObject.strippedThumb != null) {
                    imageReceiver.setImage(ImageLocation.getForObject(currentPhotoObject, messageObject.photoThumbsObject), imageFilter, null, null, messageObject.strippedThumb, currentPhotoObject != null ? currentPhotoObject.size : 0, null, parentObject, messageObject.shouldEncryptPhotoOrVideo() ? 2 : 1);
                } else {
                    imageReceiver.setImage(ImageLocation.getForObject(currentPhotoObject, messageObject.photoThumbsObject), imageFilter, fullSize ? null : ImageLocation.getForObject(currentPhotoObjectThumb, messageObject.photoThumbsObject), imageFilter + "_b", currentPhotoObject != null ? currentPhotoObject.size : 0, null, parentObject, messageObject.shouldEncryptPhotoOrVideo() ? 2 : 1);
                }*/

                subitem.setTextAndIcon(album.title, ImageLocation.getForObject(currentPhotoObject, album.icon_photo), "50_50", null, null);
            } else {
                subitem.setTextAndIcon(album.title, R.drawable.msg_folders);
            }

            subitem.setOnClickListener(v -> {
                if (checked) {
                    checkedSet.remove(albumId);
                } else {
                    checkedSet.add(albumId);
                }
                onChange.run(album);
            });
            collectionsLayout.addView(subitem, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }
    }

    public void bringDimViewToFront() {
        if (dimView != null) {
            dimView.bringToFront();
        }
    }
}
