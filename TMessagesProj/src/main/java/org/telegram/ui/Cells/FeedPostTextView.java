package org.telegram.ui.Cells;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Region;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.LeadingMarginSpan;
import android.text.style.LineHeightSpan;
import android.text.style.MetricAffectingSpan;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LinkSpanDrawable;
import org.telegram.ui.Components.QuoteSpan;
import org.telegram.ui.Components.URLSpanMono;
import org.telegram.ui.Components.spoilers.SpoilerEffect;
import org.telegram.utils.code.highlight.CodeHighlighting;

import java.util.ArrayList;
import java.util.List;
import java.util.Stack;

/**
 * [NEWS-RICH] The expanded News post's text, drawn as a chat message's (ChatMessageCell): quotes in the channel's colour,
 * code blocks as the compact chat's cards (the language, a copy button, the syntax colours), spoilers hidden until tapped,
 * monospace copied with a tap. Links stay LinksTextView's: pressed, long pressed, cancelled when the finger scrolls away.
 * Collapsible quotes show in full: the expanded post is the whole post.
 */
public class FeedPostTextView extends LinkSpanDrawable.LinksTextView {

    /** What a tap on monospace text copies through (the host knows a channel that forbids copying). */
    public interface MonoCopier {
        void copy(URLSpanMono span);
    }

    private final Theme.ResourcesProvider resourcesProvider;
    private MonoCopier monoCopier;
    private int accentColor;
    private boolean noforwards;

    private ArrayList<QuoteSpan.Block> quoteBlocks;
    private final ArrayList<CodeCard> codeCards = new ArrayList<>();
    private final List<SpoilerEffect> spoilers = new ArrayList<>();
    private final Stack<SpoilerEffect> spoilersPool = new Stack<>();
    private boolean spoilersRevealed, revealing;
    private final Path clipPath = new Path();
    private Layout lastLayout;

    public FeedPostTextView(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context, resourcesProvider);
        this.resourcesProvider = resourcesProvider;
    }

    public void setMonoCopier(MonoCopier copier) {
        this.monoCopier = copier;
    }

    /** The post's channel colour: its quotes are drawn in it, as a chat draws a channel's. */
    public void setAccentColor(int color) {
        if (accentColor != color) {
            accentColor = color;
            invalidate();
        }
    }

    // MARK: text

    /**
     * Sets the post's text: the code blocks (pre entities, CodeHighlighting.Span) get the compact chat's card room and
     * size, and their syntax is coloured once the highlighter answers (it posts emojiLoaded, which redraws the text).
     */
    public void setPostText(CharSequence text, boolean noforwards) {
        this.noforwards = noforwards;
        spoilersRevealed = false;
        revealing = false;
        wrappedWidth = 0;
        if (text == null) {
            source = null;
            setText(null);
            return;
        }
        SpannableStringBuilder ssb = text instanceof SpannableStringBuilder ? (SpannableStringBuilder) text : new SpannableStringBuilder(text);
        CodeHighlighting.Span[] codes = ssb.getSpans(0, ssb.length(), CodeHighlighting.Span.class);
        for (CodeHighlighting.Span code : codes) {
            int start = ssb.getSpanStart(code), end = ssb.getSpanEnd(code);
            if (start < 0 || end <= start) continue;
            ssb.setSpan(new CodeBlockSpan(code, start == 0, end >= ssb.length() || end + 1 >= ssb.length(), noforwards, getPaint()), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        // Quotes as a chat's: their own padding (QuoteSpan's guesses a multi-line quote before it is laid out), a little
        // more room after the line, and the chat's quote size (its font size less two, in dp, as ChatMessageCell's).
        for (QuoteSpan quote : ssb.getSpans(0, ssb.length(), QuoteSpan.class)) {
            int start = ssb.getSpanStart(quote), end = ssb.getSpanEnd(quote);
            if (start < 0 || end <= start) continue;
            quote.adaptLineHeight = false;
            ssb.setSpan(new QuoteBlockSpan(dp(SharedConfig.fontSize - 2)), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        source = ssb;
        applyText(ssb);
        requestLayout();
    }

    /** The text as given, without the line breaks that keep quotes and code clear of their icons. */
    private SpannableStringBuilder source;
    private int wrappedWidth;

    private void applyText(SpannableStringBuilder text) {
        setText(text, BufferType.SPANNABLE);
        if (getText() instanceof Spannable) {
            Spannable spannable = (Spannable) getText();
            for (CodeBlockSpan block : spannable.getSpans(0, spannable.length(), CodeBlockSpan.class)) {
                if (TextUtils.isEmpty(block.code.lng)) continue;
                int start = spannable.getSpanStart(block), end = spannable.getSpanEnd(block);
                try {
                    CodeHighlighting.highlight(spannable, start, end, block.code.lng, 0, null, true);
                } catch (Exception ignore) {}
            }
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // A TextView has no right margin for a paragraph: quotes (their icon) and code (the card's inset) are wrapped
        // short of it here, with line breaks where a narrower layout breaks them, as a chat lays them out narrower.
        final int width = MeasureSpec.getSize(widthMeasureSpec) - getCompoundPaddingLeft() - getCompoundPaddingRight();
        if (source != null && width > 0 && width != wrappedWidth) {
            wrappedWidth = width;
            SpannableStringBuilder text = new SpannableStringBuilder(source);
            boolean changed = wrapShort(text, QuoteSpan.class, width - dp(QUOTE_RIGHT));
            changed |= wrapShort(text, CodeBlockSpan.class, width - dp(MessageObject.TextLayoutBlock.COMPACT_CODE_HPAD));
            if (changed || getText() == null || getText().length() != source.length()) applyText(text);
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    /** Breaks the paragraphs under {@code kind} where they would wrap at {@code width}; true when a break was added. */
    private boolean wrapShort(SpannableStringBuilder text, Class<?> kind, int width) {
        Object[] spans = text.getSpans(0, text.length(), kind);
        if (spans.length == 0 || width <= 0) return false;
        Layout layout = android.text.StaticLayout.Builder.obtain(text, 0, text.length(), getPaint(), width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(getLineSpacingExtra(), getLineSpacingMultiplier())
            .setIncludePad(getIncludeFontPadding())
            .setBreakStrategy(getBreakStrategy())
            .setHyphenationFrequency(getHyphenationFrequency())
            .build();
        ArrayList<Integer> breaks = new ArrayList<>();
        for (Object span : spans) {
            int start = text.getSpanStart(span), end = text.getSpanEnd(span);
            if (start < 0 || end <= start) continue;
            for (int line = layout.getLineForOffset(start), last = layout.getLineForOffset(end - 1); line < last; line++) {
                int lineEnd = layout.getLineEnd(line);
                if (lineEnd > start && lineEnd < end && text.charAt(lineEnd - 1) != '\n') breaks.add(lineEnd);
            }
        }
        if (breaks.isEmpty()) return false;
        java.util.Collections.sort(breaks);
        for (int i = breaks.size() - 1; i >= 0; i--) text.insert(breaks.get(i), "\n");
        return true;
    }

    private static final int QUOTE_RIGHT = 26, QUOTE_LINE = 3, QUOTE_OUTER = 4, QUOTE_INNER = 6;

    /** A quote's paragraphs: room around the block and inside it, past the line, at the chat's quote size (the same in dp). */
    private static class QuoteBlockSpan extends MetricAffectingSpan implements LeadingMarginSpan, LineHeightSpan {
        final float size;

        QuoteBlockSpan(float size) {
            this.size = size;
        }

        @Override public void updateMeasureState(@NonNull TextPaint tp) {
            tp.setTextSize(size);
            tp.setTextScaleX(1f);
        }

        @Override public void updateDrawState(TextPaint tp) {
            tp.setTextSize(size);
        }

        @Override public int getLeadingMargin(boolean first) {
            return dp(2); // with QuoteSpan's 10dp: the text 9dp past the 3dp line
        }

        @Override public void drawLeadingMargin(Canvas c, Paint p, int x, int dir, int top, int baseline, int bottom, CharSequence text, int start, int end, boolean first, Layout layout) {}

        @Override public void chooseHeight(CharSequence text, int start, int end, int spanstartv, int lineHeight, Paint.FontMetricsInt fm) {
            if (!(text instanceof Spanned)) return;
            Spanned spanned = (Spanned) text;
            if (start <= spanned.getSpanStart(this)) {
                fm.ascent -= dp(QUOTE_OUTER + QUOTE_INNER);
                fm.top -= dp(QUOTE_OUTER + QUOTE_INNER);
            }
            if (end >= spanned.getSpanEnd(this)) {
                fm.descent += dp(QUOTE_OUTER + QUOTE_INNER);
                fm.bottom += dp(QUOTE_OUTER + QUOTE_INNER);
            }
        }
    }

    /** A pre entity's paragraphs: the compact chat code card's insets around them (ChatMessageCell's compactCode). */
    private static class CodeBlockSpan extends MetricAffectingSpan implements LeadingMarginSpan, LineHeightSpan {
        final CodeHighlighting.Span code;
        final boolean first, last;
        final MessageObject.TextLayoutBlock card = new MessageObject.TextLayoutBlock();

        CodeBlockSpan(CodeHighlighting.Span code, boolean first, boolean last, boolean noforwards, TextPaint paint) {
            this.code = code;
            this.first = first;
            this.last = last;
            // Laid out before the text is: the card's header decides the room above the code.
            card.layoutCompactCode(code.lng, noforwards);
            // Without a language the copy button stands beside the first line (compactCopyTop() measures it).
            TextPaint codePaint = new TextPaint(paint);
            apply(codePaint);
            card.textLayout = android.text.StaticLayout.Builder.obtain("M", 0, 1, codePaint, dp(100)).setIncludePad(false).build();
        }

        int padTop() {
            return card.compactCodeTop() + (first ? 0 : dp(8));
        }

        int padBottom() {
            return dp(MessageObject.TextLayoutBlock.COMPACT_CODE_BOTTOM) + (last ? 0 : dp(8));
        }

        // The size CodeHighlighting.Span draws at, measured too (it only draws it).
        private void apply(TextPaint tp) {
            tp.setTextSize(dp(SharedConfig.fontSize - code.decrementSize));
            tp.setTypeface(Typeface.MONOSPACE);
        }

        @Override public void updateMeasureState(@NonNull TextPaint tp) {
            apply(tp);
        }

        @Override public void updateDrawState(TextPaint tp) {
            apply(tp);
        }

        @Override public int getLeadingMargin(boolean first) {
            return dp(MessageObject.TextLayoutBlock.COMPACT_CODE_HPAD);
        }

        @Override public void drawLeadingMargin(Canvas c, Paint p, int x, int dir, int top, int baseline, int bottom, CharSequence text, int start, int end, boolean first, Layout layout) {}

        @Override public void chooseHeight(CharSequence text, int start, int end, int spanstartv, int lineHeight, Paint.FontMetricsInt fm) {
            if (!(text instanceof Spanned)) return;
            Spanned spanned = (Spanned) text;
            if (start <= spanned.getSpanStart(this)) {
                fm.ascent -= padTop();
                fm.top -= padTop();
            }
            if (end >= spanned.getSpanEnd(this)) {
                fm.descent += padBottom();
                fm.bottom += padBottom();
            }
        }
    }

    /** A code block's card where the layout puts it: its code from top to bottom, in the layout's coordinates. */
    private static class CodeCard {
        CodeBlockSpan span;
        int codeTop, codeBottom;
    }

    private void updateBlocks() {
        Layout layout = getLayout();
        if (layout == lastLayout) return;
        lastLayout = layout;
        quoteBlocks = QuoteSpan.updateQuoteBlocksSpanned(layout, quoteBlocks);
        codeCards.clear();
        if (layout != null && layout.getText() instanceof Spanned) {
            Spanned spanned = (Spanned) layout.getText();
            for (CodeBlockSpan span : spanned.getSpans(0, spanned.length(), CodeBlockSpan.class)) {
                int start = spanned.getSpanStart(span), end = spanned.getSpanEnd(span);
                if (start < 0 || end <= start) continue;
                CodeCard card = new CodeCard();
                card.span = span;
                int startLine = layout.getLineForOffset(start), endLine = layout.getLineForOffset(Math.max(start, end - 1));
                card.codeTop = layout.getLineTop(startLine) + span.padTop();
                card.codeBottom = layout.getLineBottom(endLine) - span.padBottom();
                span.card.height = Math.max(0, card.codeBottom - card.codeTop);
                codeCards.add(card);
            }
        }
        invalidateSpoilers();
    }

    // MARK: drawing

    @Override
    protected void onDraw(Canvas canvas) {
        updateBlocks();
        final float left = getTotalPaddingLeft() - getScrollX(), top = getTotalPaddingTop() - getScrollY();
        final Layout layout = getLayout();
        // Under the text, as a chat draws them: the quotes, then the code cards.
        if (layout != null && (quoteBlocks != null && !quoteBlocks.isEmpty() || !codeCards.isEmpty())) {
            canvas.save();
            canvas.translate(left, top);
            drawQuotes(canvas, layout);
            final int background = Theme.getColor(Theme.key_chat_inArticleCodeBackground, resourcesProvider);
            final int secondary = Theme.multAlpha(Theme.getColor(Theme.key_chat_messageTextIn, resourcesProvider), .5f);
            for (CodeCard card : codeCards) {
                canvas.save();
                canvas.translate(0, card.codeTop);
                card.span.card.drawCompactCode(canvas, layout.getWidth(), background, secondary, pressedCopy == card, 1f);
                canvas.restore();
            }
            canvas.restore();
        }
        if (spoilers.isEmpty()) {
            super.onDraw(canvas);
            return;
        }
        // Hidden text: the rest of the text is drawn around the spoilers, their particles over them.
        canvas.save();
        clipPath.rewind();
        for (SpoilerEffect eff : spoilers) {
            Rect bounds = eff.getBounds();
            clipPath.addRect(bounds.left + left, bounds.top + top, bounds.right + left, bounds.bottom + top, Path.Direction.CW);
        }
        canvas.clipPath(clipPath, Region.Op.DIFFERENCE);
        super.onDraw(canvas);
        canvas.restore();
        if (spoilers.get(0).hasRipplePath()) {
            canvas.save();
            canvas.clipPath(clipPath);
            clipPath.rewind();
            spoilers.get(0).getRipplePath(clipPath);
            canvas.clipPath(clipPath);
            super.onDraw(canvas);
            canvas.restore();
        }
        final boolean rippling = spoilers.get(0).getRippleProgress() != -1;
        if (rippling) {
            canvas.saveLayer(0, 0, getMeasuredWidth(), getMeasuredHeight(), null, Canvas.ALL_SAVE_FLAG);
        } else {
            canvas.save();
        }
        canvas.translate(left, top + dp(2));
        for (SpoilerEffect eff : spoilers) {
            eff.setColor(getPaint().getColor());
            eff.draw(canvas);
        }
        if (rippling) {
            clipPath.rewind();
            spoilers.get(0).getRipplePath(clipPath);
            canvas.drawPath(clipPath, Theme.PAINT_CLEAR);
        }
        canvas.restore();
    }

    private final Paint quotePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path quotePath = new Path();
    private final float[] quoteRadii = new float[8];
    private android.graphics.drawable.Drawable quoteIcon;
    private int quoteIconColor;

    /** A chat's quote (ChatMessageCell, ReplyMessageLine): the block across the text, the line at its start, the icon at its end. */
    private void drawQuotes(Canvas canvas, Layout layout) {
        if (!(layout.getText() instanceof Spanned)) return;
        final Spanned spanned = (Spanned) layout.getText();
        final QuoteSpan[] quotes = spanned.getSpans(0, spanned.length(), QuoteSpan.class);
        if (quotes.length == 0) return;
        final int color = accentColor != 0 ? accentColor : Theme.getColor(Theme.key_chat_inReplyLine, resourcesProvider);
        if (quoteIcon == null) quoteIcon = getContext().getResources().getDrawable(R.drawable.mini_quote).mutate();
        if (quoteIconColor != color) {
            quoteIcon.setColorFilter(new android.graphics.PorterDuffColorFilter(quoteIconColor = color, android.graphics.PorterDuff.Mode.SRC_IN));
        }
        final float width = layout.getWidth();
        final float radius = dp(5);
        for (QuoteSpan quote : quotes) {
            int start = spanned.getSpanStart(quote), end = spanned.getSpanEnd(quote);
            if (start < 0 || end <= start) continue;
            final int firstLine = layout.getLineForOffset(start), lastLine = layout.getLineForOffset(Math.max(start, end - 1));
            final float top = layout.getLineTop(firstLine) + dp(QUOTE_OUTER);
            final float bottom = layout.getLineBottom(lastLine) - dp(QUOTE_OUTER);
            AndroidUtilities.rectTmp.set(0, top, width, bottom);
            for (int i = 0; i < 8; i++) quoteRadii[i] = radius;
            quotePath.rewind();
            quotePath.addRoundRect(AndroidUtilities.rectTmp, quoteRadii, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(quotePath);
            quotePaint.setColor(Theme.multAlpha(color, .1f));
            canvas.drawRect(AndroidUtilities.rectTmp, quotePaint);
            quotePaint.setColor(color);
            canvas.drawRect(0, top, dp(QUOTE_LINE), bottom, quotePaint);
            canvas.restore();
            final int iw = quoteIcon.getIntrinsicWidth(), ih = quoteIcon.getIntrinsicHeight();
            quoteIcon.setBounds((int) (width - dp(4) - iw), (int) (top + dp(4)), (int) (width - dp(4)), (int) (top + dp(4) + ih));
            quoteIcon.draw(canvas);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        lastLayout = null;
    }

    @Override
    protected void onTextChanged(CharSequence text, int start, int lengthBefore, int lengthAfter) {
        super.onTextChanged(text, start, lengthBefore, lengthAfter);
        lastLayout = null;
        invalidate();
    }

    private void invalidateSpoilers() {
        if (spoilers == null) return; // called from the super constructor
        spoilersPool.addAll(spoilers);
        spoilers.clear();
        if (!spoilersRevealed && getLayout() != null && getText() instanceof Spanned) {
            SpoilerEffect.addSpoilers(this, spoilersPool, spoilers, quoteBlocks);
        }
        invalidate();
    }

    private void reveal(float x, float y) {
        if (spoilersRevealed || revealing || spoilers.isEmpty()) return;
        revealing = true;
        spoilers.get(0).setOnRippleEndCallback(() -> post(() -> {
            revealing = false;
            spoilersRevealed = true;
            invalidateSpoilers();
        }));
        final float radius = (float) Math.hypot(getWidth(), getHeight());
        for (SpoilerEffect spoiler : spoilers) {
            spoiler.startRipple(x, y, radius);
        }
    }

    // MARK: touch

    /** What the finger went down on, besides a link: a spoiler, a code card's copy button, monospace text. */
    private static final int TARGET_NONE = 0, TARGET_SPOILER = 1, TARGET_COPY = 2, TARGET_MONO = 3;
    private int target = TARGET_NONE;
    private CodeCard pressedCopy;
    private URLSpanMono pressedMono;
    private float downX, downY;
    private boolean linkDown;

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        final int action = event.getActionMasked();
        // A finger that moves off what it pressed scrolls the list, as in a chat: the press (and a link's long-press
        // menu) is cancelled and the list may take the gesture again.
        if ((linkDown || target != TARGET_NONE) && action == MotionEvent.ACTION_MOVE) {
            final float slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
            if (Math.abs(event.getX() - downX) > slop || Math.abs(event.getY() - downY) > slop) {
                if (linkDown) {
                    MotionEvent cancel = MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.onTouchEvent(cancel);
                    cancel.recycle();
                }
                clearPress();
                getParent().requestDisallowInterceptTouchEvent(false);
                return false;
            }
        }
        if (target != TARGET_NONE) {
            if (action == MotionEvent.ACTION_UP) {
                performTarget(event.getX(), event.getY());
                clearPress();
            } else if (action == MotionEvent.ACTION_CANCEL) {
                clearPress();
            }
            return true;
        }
        boolean handled = super.onTouchEvent(event);
        if (action == MotionEvent.ACTION_DOWN) {
            downX = event.getX();
            downY = event.getY();
            linkDown = handled;
            if (!handled) {
                target = findTarget(event.getX(), event.getY());
                handled = target != TARGET_NONE;
                if (target == TARGET_COPY) invalidate();
            }
            // A pressed link (or code, or spoiler) keeps the gesture from the list, so the row isn't opened under it.
            if (handled) getParent().requestDisallowInterceptTouchEvent(true);
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            linkDown = false;
        }
        return handled;
    }

    private void clearPress() {
        linkDown = false;
        target = TARGET_NONE;
        pressedMono = null;
        if (pressedCopy != null) {
            pressedCopy = null;
            invalidate();
        }
    }

    private int findTarget(float x, float y) {
        final Layout layout = getLayout();
        if (layout == null) return TARGET_NONE;
        final float lx = x - getTotalPaddingLeft() + getScrollX(), ly = y - getTotalPaddingTop() + getScrollY();
        for (SpoilerEffect eff : spoilers) {
            if (eff.getBounds().contains((int) lx, (int) ly)) return TARGET_SPOILER;
        }
        for (CodeCard card : codeCards) {
            if (card.span.card.isCompactCopyHit(lx, ly - card.codeTop, layout.getWidth())) {
                pressedCopy = card;
                return TARGET_COPY;
            }
        }
        if (ly < 0 || ly > layout.getHeight()) return TARGET_NONE;
        final int line = layout.getLineForVertical((int) ly);
        if (lx < layout.getLineLeft(line) || lx > layout.getLineRight(line)) return TARGET_NONE;
        final int offset = layout.getOffsetForHorizontal(line, lx);
        if (layout.getText() instanceof Spanned) {
            URLSpanMono[] monos = ((Spanned) layout.getText()).getSpans(offset, offset, URLSpanMono.class);
            if (monos.length > 0 && monoCopier != null) {
                pressedMono = monos[0];
                return TARGET_MONO;
            }
        }
        return TARGET_NONE;
    }

    private void performTarget(float x, float y) {
        switch (target) {
            case TARGET_SPOILER:
                reveal(x - getTotalPaddingLeft() + getScrollX(), y - getTotalPaddingTop() + getScrollY());
                break;
            case TARGET_COPY:
                if (pressedCopy != null && pressedCopy.span.code.code != null) {
                    AndroidUtilities.addToClipboard(pressedCopy.span.code.code);
                    BulletinFactory.global().createCopyBulletin(org.telegram.messenger.LocaleController.getString(R.string.CodeCopied)).show();
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                }
                break;
            case TARGET_MONO:
                if (pressedMono != null && monoCopier != null) monoCopier.copy(pressedMono);
                break;
        }
    }
}
