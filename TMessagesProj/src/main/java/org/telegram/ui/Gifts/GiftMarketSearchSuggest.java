package org.telegram.ui.Gifts;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DocumentObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.ui.Components.ScaleStateListAnimator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.LayerDrawable;
import android.text.Layout;
import android.text.TextPaint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ViewGroup;
import org.telegram.ui.Components.CubicBezierInterpolator;

/**
 * The market search's empty, focused state: one "Recent" island of chips, the user's top 3
 * collections (searched or opened most, with their sticker) and then the last free-form queries. Local only, per account.
 */
class GiftMarketSearchSuggest {
    /** Recent queries + collection counts, in the account's main settings ("market_search_" keys). */
    static class History {
        static final int MAX_RECENT = 10;
        private static final String KEY_RECENT = "market_search_recent", KEY_COLLECTIONS = "market_search_collections";
        private final SharedPreferences prefs;

        History(int account) {
            prefs = MessagesController.getMainSettings(account);
        }

        List<String> recent() {
            final ArrayList<String> res = new ArrayList<>();
            final String raw = prefs.getString(KEY_RECENT, "");
            if (TextUtils.isEmpty(raw)) return res;
            for (String s : raw.split("\n")) if (!TextUtils.isEmpty(s)) res.add(s);
            return res;
        }

        private void saveRecent(List<String> list) {
            prefs.edit().putString(KEY_RECENT, TextUtils.join("\n", list)).apply();
        }

        /** Newest first, no duplicates (case-insensitive), at most {@link #MAX_RECENT}. */
        void addRecent(String query) {
            if (query == null) return;
            final String q = query.trim().replace('\n', ' ');
            if (q.isEmpty()) return;
            final List<String> list = recent();
            for (int i = list.size() - 1; i >= 0; --i) if (list.get(i).equalsIgnoreCase(q)) list.remove(i);
            list.add(0, q);
            while (list.size() > MAX_RECENT) list.remove(list.size() - 1);
            saveRecent(list);
        }

        void removeRecent(String query) {
            final List<String> list = recent();
            boolean changed = false;
            for (int i = list.size() - 1; i >= 0; --i) if (list.get(i).equalsIgnoreCase(query)) { list.remove(i); changed = true; }
            if (changed) saveRecent(list);
        }

        private Map<Long, Integer> counts() {
            final HashMap<Long, Integer> map = new HashMap<>();
            final String raw = prefs.getString(KEY_COLLECTIONS, "");
            if (TextUtils.isEmpty(raw)) return map;
            for (String part : raw.split(",")) {
                final int c = part.indexOf(':');
                if (c <= 0) continue;
                try {
                    map.put(Long.parseLong(part.substring(0, c)), Integer.parseInt(part.substring(c + 1)));
                } catch (NumberFormatException ignore) {}
            }
            return map;
        }

        void removeCollection(long giftId) {
            final Map<Long, Integer> map = counts();
            if (map.remove(giftId) != null) saveCounts(map);
        }

        private void saveCounts(Map<Long, Integer> map) {
            final StringBuilder sb = new StringBuilder();
            for (Map.Entry<Long, Integer> e : map.entrySet()) {
                if (sb.length() > 0) sb.append(',');
                sb.append(e.getKey()).append(':').append(e.getValue());
            }
            prefs.edit().putString(KEY_COLLECTIONS, sb.toString()).apply();
        }

        void bumpCollection(long giftId) {
            final Map<Long, Integer> map = counts();
            final Integer n = map.get(giftId);
            map.put(giftId, n == null ? 1 : n + 1);
            saveCounts(map);
        }

        /** Most searched / opened first (ties: the larger count wins, then the newer collection). */
        List<Long> topCollections() {
            final ArrayList<Map.Entry<Long, Integer>> entries = new ArrayList<>(counts().entrySet());
            Collections.sort(entries, (a, b) -> {
                final int c = Integer.compare(b.getValue(), a.getValue());
                return c != 0 ? c : Long.compare(b.getKey(), a.getKey());
            });
            final ArrayList<Long> res = new ArrayList<>();
            for (Map.Entry<Long, Integer> e : entries) res.add(e.getKey());
            return res;
        }
    }

    /** A collection the panel can show: id, name, a sticker for its icon. */
    static class Collection {
        long id;
        String title;
        TLRPC.Document document;
    }

    interface Delegate {
        void onRecentPicked(String query);
        void onRecentRemoved(String query);
        void onCollectionPicked(long giftId);
        void onCollectionRemoved(long giftId);
    }

    /** The touch is on the view's glass, not in the room for its shadow around it. */
    static boolean insideGlass(View v, MotionEvent e, int shadowPadding) {
        return e.getX() >= shadowPadding && e.getY() >= shadowPadding && e.getX() <= v.getWidth() - shadowPadding && e.getY() <= v.getHeight() - shadowPadding;
    }

    /** Case-insensitive prefix match on any word of {@code text} ("go" → "gold", "Golden Star"; "plush p" → "Plush Pepe"). */
    static boolean matchesPrefix(String text, String typed) {
        if (TextUtils.isEmpty(typed)) return true;
        if (text == null) return false;
        final String t = lower(text), q = lower(typed).trim();
        if (q.isEmpty()) return true;
        for (int i = 0; i < t.length(); ++i) {
            if ((i == 0 || Character.isWhitespace(t.charAt(i - 1))) && t.startsWith(q, i)) return true;
        }
        return false;
    }

    static final int MAX_CHIPS = 10, MAX_LINES = 3;

    /** One island: "Recent", then one flow of chips (top collections with their sticker first, then the
     *  free-form queries, newest first), wrapping to at most 3 lines. Long-press removes a chip. */
    static class Panel extends LinearLayout {
        private final Delegate delegate;
        private final BlurredBackgroundDrawable glass;
        private final int shadowPadding;
        private final Theme.ResourcesProvider resourcesProvider;
        private int textColor, grayColor;
        private final TextView title;
        private final FlowLayout flow;
        private boolean hasContent;

        /** {@code shadowPadding}: room around the glass for its shadow, inside the panel's bounds. */
        Panel(Context context, Theme.ResourcesProvider resourcesProvider, Delegate delegate, BlurredBackgroundDrawableViewFactory glassFactory, int shadowPadding) {
            super(context);
            this.delegate = delegate;
            this.shadowPadding = shadowPadding;
            glass = glassFactory.create(this, BlurredBackgroundProviderImpl.simpleActionBar(resourcesProvider)).setRadius(dp(18)).setPadding(shadowPadding);
            setOrientation(VERTICAL);
            setWillNotDraw(false);
            setPadding(dp(7) + shadowPadding, dp(2) + shadowPadding, dp(7) + shadowPadding, dp(7) + shadowPadding);
            setClickable(true);
            this.resourcesProvider = resourcesProvider;
            textColor = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
            grayColor = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);

            final FrameLayout header = new FrameLayout(context);
            final TextView title = this.title = new TextView(context);
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            title.setTypeface(AndroidUtilities.bold());
            title.setTextColor(grayColor);
            title.setText(LocaleController.getString(R.string.Recent));
            header.addView(title, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 5, 0, 0, 0));
            addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 30));

            flow = new FlowLayout(context);
            addView(flow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        boolean hasContent() {
            return hasContent;
        }

        /** The title and the chips in the current theme's colors. */
        void updateColors() {
            textColor = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
            grayColor = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);
            title.setTextColor(grayColor);
            for (int i = 0; i < flow.getChildCount(); i++) {
                final View child = flow.getChildAt(i);
                if (!(child instanceof ViewGroup)) continue;
                child.setBackground(chipBackground());
                final ViewGroup chip = (ViewGroup) child;
                for (int j = 0; j < chip.getChildCount(); j++) {
                    if (chip.getChildAt(j) instanceof TextView) ((TextView) chip.getChildAt(j)).setTextColor(textColor);
                }
            }
        }

        private Drawable chipBackground() {
            return new LayerDrawable(new Drawable[] {
                Theme.createRoundRectDrawable(dp(14), Theme.multAlpha(textColor, .06f)),
                Theme.createRadSelectorDrawable(Theme.multAlpha(textColor, .10f), dp(14), dp(14))
            });
        }

        /** Shows exactly these chips, in this order. Chips are kept by key: the ones that leave fade out where they were,
         *  new ones grow in, the rest glide to their new places (FlowLayout), and the island's height follows. */
        void bind(List<Collection> top, List<String> recent, boolean animated) {
            final ArrayList<String> keys = new ArrayList<>();
            final HashMap<String, Object> items = new HashMap<>();
            for (Collection c : top) {
                if (keys.size() >= MAX_CHIPS) break;
                final String k = "c" + c.id;
                keys.add(k);
                items.put(k, c);
            }
            for (String q : recent) {
                if (keys.size() >= MAX_CHIPS) break;
                final String k = "q" + lower(q);
                if (items.containsKey(k)) continue;
                keys.add(k);
                items.put(k, q);
            }
            final HashMap<String, View> existing = new HashMap<>();
            for (int i = 0; i < flow.getChildCount(); ++i) existing.put((String) flow.getChildAt(i).getTag(), flow.getChildAt(i));
            for (Map.Entry<String, View> e : existing.entrySet()) {
                if (!items.containsKey(e.getKey())) flow.removeChip(e.getValue(), animated);
            }
            for (int i = 0; i < keys.size(); ++i) {
                final String k = keys.get(i);
                View v = existing.get(k);
                if (v == null) {
                    final Object item = items.get(k);
                    v = item instanceof Collection ? collectionChip((Collection) item) : queryChip((String) item);
                    v.setTag(k);
                    flow.addChip(v, i, animated);
                } else if (flow.indexOfChild(v) != i) {
                    flow.removeView(v);
                    flow.addView(v, i);
                }
            }
            flow.animateNextLayout = animated;
            animateHeight = animated;
            hasContent = !keys.isEmpty();
        }

        private boolean animateHeight;
        private float drawnHeight = -1;
        private ValueAnimator heightAnimator;
        private Runnable onDrawnHeightChanged;

        /** Called on every change of {@link #getDrawnHeight}. */
        void setOnDrawnHeightChanged(Runnable listener) {
            onDrawnHeightChanged = listener;
        }

        /** The height of the island as it is drawn, following its height animation. */
        float getDrawnHeight() {
            return drawnHeight < 0 ? getHeight() : drawnHeight;
        }

        private void notifyDrawnHeight() {
            if (onDrawnHeightChanged != null) onDrawnHeightChanged.run();
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (heightAnimator != null) heightAnimator.cancel();
            if (!animateHeight || oldh <= 0 || drawnHeight < 0) {
                drawnHeight = h;
                notifyDrawnHeight();
                return;
            }
            heightAnimator = ValueAnimator.ofFloat(drawnHeight, h);
            heightAnimator.addUpdateListener(a -> { drawnHeight = (float) a.getAnimatedValue(); invalidate(); notifyDrawnHeight(); });
            heightAnimator.setDuration(240);
            heightAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
            heightAnimator.start();
        }

        @Override
        protected void dispatchDraw(@NonNull Canvas canvas) {
            canvas.save();
            canvas.clipRect(0, 0, getWidth(), drawnHeight < 0 ? getHeight() : drawnHeight);
            super.dispatchDraw(canvas);
            canvas.restore();
        }

        /** The market's filter chip: 28 tall, text colour at 6 %, bold 14, 12 dp side padding. */
        private LinearLayout baseChip() {
            final LinearLayout chip = new LinearLayout(getContext());
            chip.setOrientation(HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setPadding(dp(12), 0, dp(12), 0);
            chip.setBackground(chipBackground());
            ScaleStateListAnimator.apply(chip, .04f, 1.5f);
            return chip;
        }

        private TextView chipText(String text) {
            final TextView name = new FadeTextView(getContext());
            name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            name.setTypeface(AndroidUtilities.bold());
            name.setTextColor(textColor);
            name.setText(text);
            return name;
        }

        private static void haptic(View v) {
            try { v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); } catch (Throwable ignore) {}
        }

        private View collectionChip(Collection c) {
            final LinearLayout chip = baseChip();
            chip.setPadding(dp(5), 0, dp(12), 0);
            final BackupImageView icon = new BackupImageView(getContext());
            icon.getImageReceiver().setAutoRepeat(0);
            final TLRPC.Document d = c.document;
            if (d != null) {
                final TLRPC.PhotoSize thumb = FileLoader.getClosestPhotoSizeWithSize(d.thumbs, dp(20));
                icon.setImage(ImageLocation.getForDocument(d), "20_20_firstframe", ImageLocation.getForDocument(thumb, d), "20_20",
                    DocumentObject.getSvgThumb(d, Theme.key_windowBackgroundGray, 0.3f), d);
            }
            chip.addView(icon, LayoutHelper.createLinear(20, 20, Gravity.CENTER_VERTICAL, 0, 0, 5, 0));
            chip.addView(chipText(c.title), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
            chip.setOnClickListener(v -> delegate.onCollectionPicked(c.id));
            chip.setOnLongClickListener(v -> { haptic(v); delegate.onCollectionRemoved(c.id); return true; });
            chip.setContentDescription(c.title);
            return chip;
        }

        private View queryChip(String query) {
            final LinearLayout chip = baseChip();
            chip.addView(chipText(query), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
            chip.setOnClickListener(v -> delegate.onRecentPicked(query));
            chip.setOnLongClickListener(v -> { haptic(v); delegate.onRecentRemoved(query); return true; });
            chip.setContentDescription(query);
            return chip;
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent e) {
            // the room for the shadow isn't the panel: a touch there goes to what is under it
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN && !insideGlass(this, e, shadowPadding)) return false;
            return super.dispatchTouchEvent(e);
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            glass.setBounds(0, 0, getWidth(), drawnHeight < 0 ? getHeight() : Math.round(drawnHeight));
            glass.draw(canvas);
        }
    }

    /** Chips left to right, 6 dp apart, wrapping; lines past {@link #MAX_LINES} are not shown. A chip wider than the row
     *  is narrowed (its name ellipsizes). */
    static class FlowLayout extends ViewGroup {
        private static final int GAP_DP = 6;

        boolean animateNextLayout;
        private final HashMap<View, int[]> lastPos = new HashMap<>();
        private final TimeInterpolator ease = CubicBezierInterpolator.EASE_OUT_QUINT;

        FlowLayout(Context context) {
            super(context);
        }

        void addChip(View v, int index, boolean animated) {
            addView(v, Math.min(index, getChildCount()));
            if (animated) {
                v.setAlpha(0f);
                v.setScaleX(.7f);
                v.setScaleY(.7f);
                v.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(60).setDuration(220).setInterpolator(ease).start();
            }
        }

        /** Leaves at once (the others close the gap), drawn on the overlay while it fades out in place. */
        void removeChip(View v, boolean animated) {
            lastPos.remove(v);
            if (!animated || v.getWidth() <= 0) {
                removeView(v);
                return;
            }
            v.animate().cancel();
            final int l = v.getLeft(), t = v.getTop();
            removeView(v);
            getOverlay().add(v);
            v.layout(l, t, l + v.getMeasuredWidth(), t + v.getMeasuredHeight());
            v.animate().alpha(0f).scaleX(.7f).scaleY(.7f).setStartDelay(0).setDuration(140)
                .setInterpolator(CubicBezierInterpolator.EASE_IN)
                .withEndAction(() -> getOverlay().remove(v)).start();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int w = MeasureSpec.getSize(widthMeasureSpec);
            final int gap = dp(GAP_DP), ch = dp(28);
            int x = 0, line = 0;
            for (int i = 0; i < getChildCount(); ++i) {
                final View c = getChildAt(i);
                c.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY));
                final int cw = c.getMeasuredWidth();
                if (x > 0 && x + cw > w) { line++; x = 0; }
                final boolean shown = line < MAX_LINES;
                c.setVisibility(shown ? VISIBLE : GONE);
                x += cw + gap;
            }
            final int lines = Math.min(MAX_LINES, getChildCount() == 0 ? 0 : line + 1);
            setMeasuredDimension(w, lines == 0 ? 0 : lines * ch + (lines - 1) * gap);
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            final int w = r - l, gap = dp(GAP_DP), ch = dp(28);
            int x = 0, y = 0;
            final boolean animate = animateNextLayout;
            animateNextLayout = false;
            for (int i = 0; i < getChildCount(); ++i) {
                final View c = getChildAt(i);
                final int cw = c.getMeasuredWidth();
                if (x > 0 && x + cw > w) { x = 0; y += ch + gap; }
                if (c.getVisibility() != GONE) {
                    final int[] old = lastPos.get(c);
                    c.layout(x, y, x + cw, y + ch);
                    if (animate && old != null && (old[0] != x || old[1] != y)) {
                        c.setTranslationX(old[0] - x + c.getTranslationX());
                        c.setTranslationY(old[1] - y + c.getTranslationY());
                        c.animate().translationX(0).translationY(0).setStartDelay(0).setDuration(240).setInterpolator(ease).start();
                    }
                    lastPos.put(c, new int[] { x, y });
                }
                x += cw + gap;
            }
        }
    }

    /** A chip label that never grows past ~10 average characters of its font: a longer name is cut
     *  and its last 18 dp fade out (the text's own alpha, through a layer: right on any chip fill, Day or Night). Names
     *  that fit are drawn untouched. */
    static class FadeTextView extends TextView {
        private static final String AVERAGE = "abcdefghijklmnopqrstuvwxyz";
        private static final int CHARS = 11, FADE_DP = 18;
        private int cap = -1;
        private float capTextSize;
        private Typeface capTypeface;
        private final Paint fadePaint = new Paint();
        private int shaderW = -1;

        FadeTextView(Context context) {
            super(context);
            setSingleLine();
            setEllipsize(null);
            fadePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
        }

        private int cap() {
            final TextPaint p = getPaint();
            if (cap < 0 || capTextSize != p.getTextSize() || capTypeface != p.getTypeface()) {
                capTextSize = p.getTextSize();
                capTypeface = p.getTypeface();
                cap = (int) Math.ceil(p.measureText(AVERAGE) / AVERAGE.length() * CHARS);
            }
            return cap;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            final int c = cap() + getPaddingLeft() + getPaddingRight();
            if (getMeasuredWidth() > c) setMeasuredDimension(c, getMeasuredHeight());
        }

        private boolean cut() {
            final Layout l = getLayout();
            return l != null && l.getLineCount() > 0 && l.getLineWidth(0) > getWidth() - getPaddingLeft() - getPaddingRight() + .5f;
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            if (!cut()) {
                super.draw(canvas);
                return;
            }
            final int w = getWidth(), h = getHeight(), fade = dp(FADE_DP);
            if (shaderW != w) {
                shaderW = w;
                fadePaint.setShader(new LinearGradient(w - fade, 0, w, 0, 0x00000000, 0xFF000000, Shader.TileMode.CLAMP));
            }
            final int save = canvas.saveLayer(0, 0, w, h, null);
            super.draw(canvas);
            canvas.drawRect(w - fade, 0, w, h, fadePaint);
            canvas.restoreToCount(save);
        }
    }

    static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }
}
