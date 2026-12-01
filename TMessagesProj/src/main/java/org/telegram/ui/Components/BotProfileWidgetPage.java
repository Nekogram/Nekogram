package org.telegram.ui.Components;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ScrollView;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.tgnet.tl.TL_bots;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.blur3.capture.IBlur3Capture;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.utils.twidget.WidgetMedia;
import org.telegram.utils.twidget.WidgetProfileDebug;
import org.telegram.utils.twidget.WidgetSandboxMessage;
import org.telegram.utils.twidget.WidgetSandboxTheme;

/**
 * The content of a bot's profile page (BotProfileWidgetActivity; widget-sandbox docs/integration.md, "The bot's profile
 * page"; docs/sdk-v1.md §2.19, §5.15): the bot's widget the width of the screen and at least its height, scrolling as one
 * list, and the Start / Open App / Open Chat button over it on its own backing. The screen's header goes over the top.
 * The widget gets the device's edges (safeArea), the chrome inside them (contentSafeArea: the header, the button) and
 * the whole area edge to edge (viewportHeight). A new bot_profile_widget (Start included) is a new widget.
 */
@SuppressLint("ViewConstructor")
public class BotProfileWidgetPage extends FrameLayout implements WidgetSandboxPlayer.Host, WidgetMedia.PageHost, IBlur3Capture {

    /** What the screen does for the button. */
    public interface Delegate {
        boolean isBlocked();

        /** The user pressed Start already: the bot's chat exists. */
        boolean isStarted();

        boolean hasMainApp();

        void onStart();

        void onOpenApp();

        void onOpenChat();

        /** The widget drew a new frame or scrolled: the glass over it captures again. */
        default void onContentChanged() {}
    }

    public static final int BOTTOM_BUTTON_DP = 48, BOTTOM_PAD_DP = 12;

    private final int account;
    private final long botId;
    private final Theme.ResourcesProvider resourcesProvider;
    private final Delegate delegate;

    private final WidgetSandboxPlayer player;
    private final ScrollView scroll;
    private final WidgetView widgetView;
    private final FrameLayout bottomBar;
    private final ButtonWithCounterView button;
    private final int background;

    private WidgetSandboxMessage message;
    /** The device's edges: the status bar or the cutout, the navigation bar, the sides in landscape. */
    private final Rect device = new Rect();
    /** The header's height inside the device's edges (contentSafeArea.top), px. */
    private int chromeTop;
    private boolean attached, active = true, shown;

    public BotProfileWidgetPage(Context context, int account, long botId, Theme.ResourcesProvider resourcesProvider, Delegate delegate) {
        super(context);
        this.account = account;
        this.botId = botId;
        this.resourcesProvider = resourcesProvider;
        this.delegate = delegate;
        player = new WidgetSandboxPlayer(this, AndroidUtilities.density);
        background = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);

        scroll = new ScrollView(context) {
            @Override
            protected void onScrollChanged(int l, int t, int oldl, int oldt) {
                super.onScrollChanged(l, t, oldl, oldt);
                delegate.onContentChanged();
            }
        };
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        widgetView = new WidgetView(context);
        scroll.addView(widgetView, new ScrollView.LayoutParams(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        bottomBar = new FrameLayout(context);
        button = new ButtonWithCounterView(context, resourcesProvider).setRound();
        button.setOnClickListener(v -> onButton());
        bottomBar.addView(button, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, BOTTOM_BUTTON_DP, Gravity.FILL, 16, BOTTOM_PAD_DP, 16, BOTTOM_PAD_DP));
        addView(bottomBar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM));

        updateState();
    }

    public View getWidgetView() {
        return widgetView;
    }

    public View getBottomBar() {
        return bottomBar;
    }

    // ── the widget ──

    /** UI: the server's widget for this bot (bot_profile_widget); a new one makes the host anew. */
    public void setWidget(@NonNull TL_bots.TL_botProfileWidget widget) {
        WidgetSandboxMessage next = WidgetMedia.profileWidget(account, botId, widget);
        if (next == message) return;
        release();
        message = next;
        startIfReady();
    }

    /** UI: the page shows (true) or not (another screen is over it). */
    public void setActive(boolean active) {
        if (this.active == active) return;
        this.active = active;
        if (active) startIfReady();
        else stop();
    }

    /** UI: the page is gone for good: its widget stops and is released. */
    public void release() {
        stop();
        if (message != null) {
            WidgetMedia.setPage(message, null);
            WidgetMedia.releasePage(message);
            message = null;
        }
        player.unbind();
    }

    /** The widget has drawn what it builds on load (or there is none to wait for): the opening may reveal it. */
    public boolean hasLoadedFrame() {
        return message == null || message.hasLoadedFrame() || message.failure() != null;
    }

    private void startIfReady() {
        if (shown || message == null || !attached || !active || getWidth() <= 0 || getHeight() <= 0) return;
        shown = true;
        message.setWidthPx(getWidth());
        updateGeometry();
        message.setTheme(WidgetSandboxTheme.page(resourcesProvider));
        player.bind(message);
        player.setVisible(true);
        WidgetMedia.setPage(message, this);
        WidgetMedia.onShown(message);
        WidgetProfileDebug.watch(message);
        widgetView.requestLayout();
        widgetView.invalidate();
    }

    private void stop() {
        if (!shown) return;
        shown = false;
        player.setVisible(false);
        player.unbind();
        if (message != null) WidgetMedia.onHidden(message);
    }

    /** The device's edges and the chrome inside them, and the whole area: before the first render, then on a layout change. */
    private void updateGeometry() {
        if (message == null || getHeight() <= 0) return;
        float d = AndroidUtilities.density;
        float chromeBottom = AndroidUtilities.dp(BOTTOM_PAD_DP + BOTTOM_BUTTON_DP + BOTTOM_PAD_DP);
        message.setPageGeometry(device.top / d, device.bottom / d, device.left / d, device.right / d, chromeTop / d, chromeBottom / d, getHeight() / d);
    }

    /** The header's height under the device's top edge, px: what the widget leaves free at its top. */
    public void setChromeTop(int px) {
        if (chromeTop == px) return;
        chromeTop = px;
        updateGeometry();
    }

    /** The screen's insets (the system bars and the cutout): the device's edges the widget lays itself out around. */
    public void setInsets(int left, int top, int right, int bottom) {
        if (device.left == left && device.top == top && device.right == right && device.bottom == bottom) return;
        device.set(left, top, right, bottom);
        LayoutParams lp = (LayoutParams) bottomBar.getLayoutParams();
        lp.bottomMargin = device.bottom;
        lp.leftMargin = device.left;
        lp.rightMargin = device.right;
        requestLayout();
        updateGeometry();
    }

    public int deviceTop() {
        return device.top;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (message != null && shown) {
            message.setWidthPx(w);
            updateGeometry();
        }
        AndroidUtilities.runOnUIThread(this::startIfReady);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        startIfReady();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        attached = false;
        stop();
    }

    // ── the button ──

    /** UI: what the button does now: Start, Open App or Open Chat. */
    public void updateState() {
        CharSequence label;
        if (!delegate.isStarted() || delegate.isBlocked()) {
            label = LocaleController.getString(R.string.Start);
        } else if (delegate.hasMainApp()) {
            label = LocaleController.getString(R.string.ProfileBotOpenApp);
        } else {
            label = LocaleController.getString(R.string.BotProfileOpenChat);
        }
        button.setText(label, false);
    }

    private void onButton() {
        if (!delegate.isStarted() || delegate.isBlocked()) {
            delegate.onStart();
        } else if (delegate.hasMainApp()) {
            delegate.onOpenApp();
        } else {
            delegate.onOpenChat();
        }
    }

    // ── the glass over the page ──

    /** The page's background and the widget where it is now, in the page's coordinates. */
    @Override
    public void capture(Canvas canvas, RectF position) {
        canvas.drawColor(background);
        if (!canvas.isHardwareAccelerated()) return;
        canvas.save();
        canvas.translate(widgetView.getLeft() - scroll.getScrollX(), widgetView.getTop() - scroll.getScrollY());
        player.draw(canvas, widgetView.getWidth());
        canvas.restore();
    }

    // ── WidgetSandboxPlayer.Host, WidgetMedia.PageHost ──

    @Override
    public void onWidgetResized() {
        WidgetProfileDebug.watch(message);
        widgetView.requestLayout();
    }

    @Override
    public void invalidateWidget() {
        widgetView.invalidate();
        delegate.onContentChanged();
    }

    @Override
    public void disallowParentIntercept(boolean disallow) {
        scroll.requestDisallowInterceptTouchEvent(disallow);
    }

    @Override
    public void setCursor(String cursor) {
    }

    @Override
    public View hostView() {
        return widgetView;
    }

    @Override
    public void restartWidget() {
        if (!shown) return;
        stop();
        startIfReady();
    }

    /** The widget itself: as tall as its page (at least the viewport, at most the page ceiling), scrolled with the page. */
    private class WidgetView extends View {
        WidgetView(Context context) {
            super(context);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            int viewport = BotProfileWidgetPage.this.getHeight();
            setMeasuredDimension(width, Math.max(viewport, player.heightPx()));
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            canvas.drawColor(background);
            if (player.draw(canvas, getWidth())) invalidate();
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            return shown && player.onTouchEvent(event);
        }

        @Override
        public boolean onHoverEvent(MotionEvent event) {
            if (shown) player.onHoverEvent(event, true);
            return shown;
        }
    }
}
