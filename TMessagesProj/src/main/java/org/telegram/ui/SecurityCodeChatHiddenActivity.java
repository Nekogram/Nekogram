package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.FlagSecureReason;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.voip.VoIPService;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.EdgeToEdgeSupportMode;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

/**
 * Shown instead of a chat that receives login codes while a call is going on: the caller may be talking the user into
 * reading the code out. The background imitates a blurred chat without drawing the chat itself.
 */
public class SecurityCodeChatHiddenActivity extends BaseFragment {

    private static final long SERVICE_NOTIFICATIONS_USER_ID = 777000L;

    // distances between baselines, dp
    private static final float SHIELD_TO_TITLE_BASELINE = 41.8f;
    private static final float TITLE_TO_TEXT_BASELINES = 36;
    private static final float PARAGRAPH_BASELINES = 35;
    private static final int LINE_BASELINES = 19;

    public static boolean isSecurityCodeChat(long dialogId) {
        return dialogId == SERVICE_NOTIFICATIONS_USER_ID || dialogId == UserObject.VERIFY;
    }

    public static boolean isCallActive() {
        // same rule as the call bar of FragmentContextView: an incoming call not answered yet is no call
        final VoIPService service = VoIPService.getSharedInstance();
        return service != null && !service.isHangingUp() && service.getCallState() != VoIPService.STATE_WAITING_INCOMING;
    }

    /**
     * The fragment to open in place of {@code fragment}: this screen for a security code chat during a call.
     */
    public static BaseFragment redirect(BaseFragment fragment) {
        if (!(fragment instanceof ChatActivity)) {
            return fragment;
        }
        final Bundle args = fragment.getArguments();
        if (args == null || !isSecurityCodeChat(args.getLong("user_id", 0)) || !isCallActive()) {
            return fragment;
        }
        return new SecurityCodeChatHiddenActivity();
    }

    private FlagSecureReason flagSecure;

    @Override
    public View createView(Context context) {
        // the screen stands in for the chat with the code: keep it out of screenshots, recordings and screen sharing too
        flagSecure = new FlagSecureReason(getParentActivity().getWindow(), () -> true);

        actionBar.setAddToContainer(false);
        hasOwnBackground = true;

        final FrameLayout root = new BackgroundView(context);

        final LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);

        content.addView(new ShieldView(context), LayoutHelper.createLinear(72, 80, Gravity.CENTER_HORIZONTAL));

        final TextView title = createText(context, 20, true);
        title.setText(LocaleController.getString(R.string.SecurityCodeChatHiddenTitle));
        addText(content, null, title, SHIELD_TO_TITLE_BASELINE);

        final TextView hidden = createText(context, 14, false);
        hidden.setText(LocaleController.getString(R.string.SecurityCodeChatHiddenText));
        addText(content, title, hidden, TITLE_TO_TEXT_BASELINES);

        final TextView code = createText(context, 14, false);
        code.setText(LocaleController.getString(R.string.SecurityCodeChatHiddenCode));
        addText(content, hidden, code, PARAGRAPH_BASELINES);

        final TextView warning = createText(context, 14, false);
        warning.setText(LocaleController.getString(R.string.SecurityCodeChatHiddenWarning));
        addText(content, code, warning, PARAGRAPH_BASELINES);

        final TextView never = createText(context, 14, true);
        never.setText(LocaleController.getString(R.string.SecurityCodeChatHiddenNever));
        addText(content, warning, never, PARAGRAPH_BASELINES);

        final FrameLayout contentContainer = new FrameLayout(context);
        contentContainer.addView(content, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 24, 0, 24, 0));
        root.addView(contentContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP, 0, 0, 0, 48 + 16));

        final ButtonWithCounterView button = new ButtonWithCounterView(context, getResourceProvider());
        button.setRound();
        button.setText(LocaleController.getString(R.string.SecurityCodeChatHiddenBack), false);
        button.setOnClickListener(v -> finishFragment());
        root.addView(button, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.BOTTOM, 22, 0, 22, 16));

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insetsCompat) -> {
            final Insets insets = AndroidUtilities.getDefaultWindowInsets(insetsCompat, false);
            root.setPadding(insets.left, insets.top, insets.right, insets.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        return fragmentView = root;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (flagSecure != null) {
            flagSecure.attach();
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (flagSecure != null) {
            flagSecure.detach();
        }
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        if (flagSecure != null) {
            flagSecure.detach();
        }
    }

    private TextView createText(Context context, int sizeSp, boolean bold) {
        final TextView textView = new TextView(context);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizeSp);
        textView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        if (bold) {
            textView.setTypeface(AndroidUtilities.bold());
        }
        textView.setGravity(Gravity.CENTER_HORIZONTAL);
        // without font padding a view starts at the ascent of its first line and ends at the descent of its last one,
        // so the margins below set the distances between baselines exactly
        textView.setIncludeFontPadding(false);
        final Paint.FontMetricsInt metrics = textView.getPaint().getFontMetricsInt();
        textView.setLineSpacing(dp(LINE_BASELINES) - (metrics.descent - metrics.ascent), 1f);
        return textView;
    }

    /**
     * Adds {@code text} with its first baseline {@code baselineGapDp} below the last baseline of {@code previous}, or
     * below the bottom of the view above when there is no previous text.
     */
    private static void addText(LinearLayout content, TextView previous, TextView text, float baselineGapDp) {
        final int previousDescent = previous != null ? previous.getPaint().getFontMetricsInt().descent : 0;
        final int ascent = -text.getPaint().getFontMetricsInt().ascent;
        final LinearLayout.LayoutParams params = LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL);
        params.topMargin = Math.round(AndroidUtilities.dpf2(baselineGapDp)) - previousDescent - ascent;
        content.addView(text, params);
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public EdgeToEdgeSupportMode getEdgeToEdgeSupportMode() {
        return EdgeToEdgeSupportMode.FULL;
    }

    @Override
    public boolean drawEdgeNavigationBar() {
        return false;
    }

    @Override
    public boolean isLightStatusBar() {
        return !Theme.isCurrentThemeDark();
    }

    /**
     * Wallpaper and plain bubble shapes drawn at 1/15 of the screen and blurred there, with the colour correction of
     * {@link org.telegram.ui.Components.ScrimOptions#makeGlobalBlurBitmaps}.
     */
    private static class BackgroundView extends FrameLayout {

        private static final float DOWNSCALE = 15;
        private static final int BLUR_RADIUS = 11;

        // heights (dp) and widths (part of the screen) of the incoming bubbles, from the bottom up
        private static final int[] BUBBLE_HEIGHTS = { 120, 76, 168, 96, 140, 76, 190, 110 };
        private static final float[] BUBBLE_WIDTHS = { .74f, .58f, .8f, .66f, .78f, .52f, .8f, .7f };

        private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private Bitmap bitmap;

        BackgroundView(Context context) {
            super(context);
            setWillNotDraw(false);

            final boolean dark = Theme.isCurrentThemeDark();
            final ColorMatrix colorMatrix = new ColorMatrix();
            AndroidUtilities.adjustSaturationColorMatrix(colorMatrix, dark ? .04f : +.25f);
            AndroidUtilities.adjustBrightnessColorMatrix(colorMatrix, dark ? -.04f : -.07f);
            bitmapPaint.setColorFilter(new ColorMatrixColorFilter(colorMatrix));
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (bitmap != null) {
                bitmap.recycle();
                bitmap = null;
            }
            if (w > 0 && h > 0) {
                bitmap = render(w, h);
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (bitmap != null) {
                bitmap.recycle();
                bitmap = null;
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (bitmap == null && getWidth() > 0 && getHeight() > 0) {
                bitmap = render(getWidth(), getHeight());
            }
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            if (bitmap == null) {
                canvas.drawColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                return;
            }
            canvas.save();
            canvas.scale((float) getWidth() / bitmap.getWidth(), (float) getHeight() / bitmap.getHeight());
            canvas.drawBitmap(bitmap, 0, 0, bitmapPaint);
            canvas.restore();
        }

        private static Bitmap render(int width, int height) {
            final int w = Math.max(1, Math.round(width / DOWNSCALE));
            final int h = Math.max(1, Math.round(height / DOWNSCALE));
            final Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            final Canvas canvas = new Canvas(bitmap);
            canvas.scale((float) w / width, (float) h / height);

            drawWallpaper(canvas, width, height);
            drawBubbles(canvas, width, height);

            Utilities.stackBlurBitmap(bitmap, BLUR_RADIUS);
            bitmap.setHasAlpha(false);
            return bitmap;
        }

        private static void drawWallpaper(Canvas canvas, int width, int height) {
            canvas.drawColor(Theme.getColor(Theme.key_chat_wallpaper));
            final Drawable wallpaper = Theme.getCachedWallpaperNonBlocking();
            if (wallpaper == null) {
                return;
            }
            try {
                if (wallpaper instanceof BitmapDrawable && ((BitmapDrawable) wallpaper).getTileModeX() != Shader.TileMode.REPEAT && wallpaper.getIntrinsicWidth() > 0 && wallpaper.getIntrinsicHeight() > 0) {
                    final float scale = Math.max((float) width / wallpaper.getIntrinsicWidth(), (float) height / wallpaper.getIntrinsicHeight());
                    final int dw = (int) Math.ceil(wallpaper.getIntrinsicWidth() * scale);
                    final int dh = (int) Math.ceil(wallpaper.getIntrinsicHeight() * scale);
                    final int x = (width - dw) / 2;
                    final int y = (height - dh) / 2;
                    wallpaper.setBounds(x, y, x + dw, y + dh);
                } else {
                    wallpaper.setBounds(0, 0, width, height);
                }
                wallpaper.draw(canvas);
            } catch (Exception e) {
                FileLog.e(e);
            }
        }

        private static void drawBubbles(Canvas canvas, int width, int height) {
            final Paint paint = new Paint();
            paint.setColor(Theme.getColor(Theme.key_chat_inBubble));
            final RectF rect = new RectF();
            final float radius = dp(16);
            float bottom = height - AndroidUtilities.navigationBarHeight - dp(56 + 8);
            final float top = AndroidUtilities.statusBarHeight + dp(56);
            for (int i = 0; i < BUBBLE_HEIGHTS.length && bottom > top; ++i) {
                final float bubbleHeight = dp(BUBBLE_HEIGHTS[i]);
                rect.set(dp(8), Math.max(top, bottom - bubbleHeight), dp(8) + width * BUBBLE_WIDTHS[i], bottom);
                canvas.drawRoundRect(rect, radius, radius, paint);
                bottom -= bubbleHeight + dp(10);
            }
        }
    }

    private static class ShieldView extends View {

        private static final float WIDTH = 100;
        private static final float HEIGHT = 112.6f;

        private final Path shield = new Path();
        private final Paint shieldPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint markPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        ShieldView(Context context) {
            super(context);
            shield.moveTo(41, 2.15f);
            shield.quadTo(50, -1.3f, 59, 2.15f);
            shield.lineTo(93.7f, 15.5f);
            shield.quadTo(100, 17.9f, 100, 25);
            shield.lineTo(100, 60);
            shield.cubicTo(100, 82, 66, 112.3f, 50, 112.3f);
            shield.cubicTo(34, 112.3f, 0, 82, 0, 60);
            shield.lineTo(0, 25);
            shield.quadTo(0, 17.9f, 6.3f, 15.5f);
            shield.close();
            shieldPaint.setShader(new LinearGradient(0, 0, 0, HEIGHT, 0xFFFD993A, 0xFFFE6A3D, Shader.TileMode.CLAMP));
            markPaint.setColor(0xFFFFFFFF);
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            canvas.save();
            canvas.scale(getWidth() / WIDTH, getHeight() / HEIGHT);
            canvas.drawPath(shield, shieldPaint);
            rect.set(43.9f, 22.8f, 56.1f, 65.3f);
            canvas.drawRoundRect(rect, 6.1f, 6.1f, markPaint);
            canvas.drawCircle(50, 79.1f, 5.8f, markPaint);
            canvas.restore();
        }
    }
}
