// [DICTATION] Speech to text settings (opened from the ⚙ next to the dictation island): the on-device languages —
// Auto-Detect, and per language its model's download (progress on every language of that model, then a checkmark;
// without Auto-Detect the downloaded ones are switched on / off here) — on-device transcription of voice messages
// (Premium), and whether languages tinyasr doesn't know may go to the system's speech service. Betas can delete the
// downloaded models (with the VAD and tinylid) and the transcriptions made on this device.
package org.telegram.ui.Dictation;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.CheckBox2;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.TranslateAlert2;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

public class SpeechSettingsActivity extends UniversalFragment {

    private static final int ID_AUTO = 1;
    private static final int ID_LOCAL = 2;
    private static final int ID_GOOGLE = 3;
    private static final int ID_DELETE = 4;
    private static final int ID_DELETE_TRANSCRIPTIONS = 5;
    private static final int ID_LANGUAGE = 100; // + the row in DictationAsr.languages()

    private Row autoRow;
    private Row[] languageRows = new Row[0];
    private String[] rowLanguages = new String[0];
    private final Runnable onModelsChanged = this::onModelsChanged;

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        autoRow = new Row(context, null, org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextAutoDetect), null, true);
        // custom rows aren't clickable in UniversalAdapter: the rows take their own taps
        autoRow.setOnClickListener(v -> {
            DictationAsr.setAutoDetect(!DictationAsr.isAutoDetect());
            updateRows();
        });
        createLanguageRows(context);
        fragmentView = super.createView(context);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        DictationAsr.addListener(onModelsChanged);
        DictationModels.refresh(); // newer models since the last check
        return fragmentView;
    }

    /** A row per language of the server's models (they change when its list arrives). */
    private void createLanguageRows(Context context) {
        final String[] langs = DictationAsr.languages();
        rowLanguages = langs;
        languageRows = new Row[langs.length];
        for (int i = 0; i < langs.length; i++) {
            final DictationAsr.Model m = DictationAsr.modelOf(langs[i]);
            final boolean firstOfModel = i == 0 || DictationAsr.modelOf(langs[i - 1]) != m;
            final boolean lastOfModel = i < langs.length - 1 && DictationAsr.modelOf(langs[i + 1]) != m;
            // the name in the interface's language; the size on the first language of a model; a divider only between models
            final String name = TranslateAlert2.languageNameCapital(langs[i]);
            final Row row = languageRows[i] = new Row(context, langs[i], name != null ? name : langs[i], firstOfModel && m.bytes > 0 ? m.size() : null, lastOfModel);
            row.setOnClickListener(v -> {
                row.onClick();
                updateRows(); // a language picked from Auto-Detect takes Auto-Detect's tick away
            });
        }
    }

    private void onModelsChanged() {
        if (!java.util.Arrays.equals(rowLanguages, DictationAsr.languages()) && getContext() != null && listView != null) {
            createLanguageRows(getContext());
            listView.adapter.update(true);
            return;
        }
        updateRows();
    }

    @Override
    public void onFragmentDestroy() {
        DictationAsr.removeListener(onModelsChanged);
        super.onFragmentDestroy();
    }

    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    protected CharSequence getTitle() {
        return org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextTitle);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (DictationAsr.isLocalTranscriptionAvailable(currentAccount)) {
            // user 11-14: the long title was cut ("…on-d…") — a short one, the rest in grey below (as Fallback to Google)
            items.add(UItem.asCheck(ID_LOCAL, org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextOnDevice)).setChecked(DictationAsr.isLocalTranscription(currentAccount)));
            items.add(UItem.asShadow(android.text.TextUtils.concat(
                org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextOnDeviceInfo), " ", // two lines with the link
                SpeechPrivacySheet.learnMore(() -> SpeechPrivacySheet.show(getContext(), getResourceProvider())))));
        }
        items.add(UItem.asHeader(org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextLanguages)));
        if (autoRow != null) items.add(UItem.asCustom(ID_AUTO, autoRow));
        for (int i = 0; i < languageRows.length; i++) {
            if (languageRows[i] != null) items.add(UItem.asCustom(ID_LANGUAGE + i, languageRows[i]));
        }
        items.add(UItem.asShadow(null));
        items.add(UItem.asCheck(ID_GOOGLE, org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextGoogleFallback)).setChecked(DictationAsr.isGoogleFallback()));
        items.add(UItem.asShadow(org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextGoogleFallbackInfo)));
        if (BuildVars.DEBUG_VERSION || BuildVars.isBetaApp()) {
            items.add(UItem.asButton(ID_DELETE, org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextDeleteModels)).red());
            items.add(UItem.asButton(ID_DELETE_TRANSCRIPTIONS, org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextDeleteTranscriptions)).red());
            items.add(UItem.asShadow(null));
        }
        updateRows();
    }

    private void updateRows() {
        if (autoRow != null) autoRow.update();
        for (Row r : languageRows) {
            if (r != null) r.update();
        }
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        switch (item.id) {
            case ID_LOCAL:
                DictationAsr.setLocalTranscription(currentAccount, !DictationAsr.isLocalTranscription(currentAccount));
                // open transcriptions made the other way close; opening one again makes it the new way
                for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                    if (UserConfig.getInstance(a).isClientActivated()) {
                        NotificationCenter.getInstance(a).postNotificationName(NotificationCenter.updateTranscriptionLock);
                    }
                }
                break;
            case ID_GOOGLE:
                DictationAsr.setGoogleFallback(!DictationAsr.isGoogleFallback());
                break;
            case ID_DELETE:
                DictationAsr.deleteAll();
                updateRows();
                return;
            case ID_DELETE_TRANSCRIPTIONS:
                for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                    if (!UserConfig.getInstance(a).isClientActivated()) continue;
                    final boolean current = a == currentAccount;
                    org.telegram.messenger.MessagesStorage.getInstance(a).deleteLocalVoiceTranscriptions(count -> {
                        if (current) {
                            org.telegram.ui.Components.BulletinFactory.of(this).createSimpleBulletin(R.raw.ic_delete, org.telegram.messenger.LocaleController.formatPluralString("SpeechToTextTranscriptionsDeleted", count)).show();
                        }
                    });
                }
                return;
            default:
                return;
        }
        listView.adapter.update(true);
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    /**
     * "English  34MB" + on the right a checkmark (as in ItemOptions: a checkmark when on, nothing when off). A language
     * not downloaded yet shows a blue Download pill there instead: tapped, its text turns into a spinner (same width), and
     * once the model is in, the pill shrinks to .8 and fades out. A downloaded language whose model has a newer file the
     * background download skipped (off Wi-Fi / auto-download) shows an Update pill the same way, in place of its checkmark.
     * {@code lang} null: Auto-Detect.
     */
    private static class Row extends FrameLayout {

        private final String lang;
        private final String name;
        private final String size;
        private final boolean divider;
        private final DictationAsr.Model model;
        private final CheckBox2 check;
        private final TextPaint namePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint sizePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint pillTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final String DOWNLOAD = org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextDownload), UPDATE = org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.SpeechToTextUpdate);
        private String label = DOWNLOAD; // changes only while the pill is idle (its width stays during the spinner)
        private final RectF arc = new RectF();
        private final RectF pill = new RectF();
        private final android.graphics.Path pillClip = new android.graphics.Path();
        private final AnimatedFloat progressT = new AnimatedFloat(this, 0, 300, CubicBezierInterpolator.EASE_OUT_QUINT);
        private final AnimatedFloat downloadedT = new AnimatedFloat(this, 0, 420, CubicBezierInterpolator.EASE_OUT_QUINT);
        private final AnimatedFloat downloadingT = new AnimatedFloat(this, 0, 420, CubicBezierInterpolator.EASE_OUT_QUINT);
        private final org.telegram.ui.Components.ButtonBounce pillBounce = new org.telegram.ui.Components.ButtonBounce(this);
        private float spinAngle;
        private long spinLast;
        private boolean downloaded, downloading, updatable, updating;
        private float progress;

        Row(Context context, String lang, String name, String size, boolean divider) {
            super(context);
            setWillNotDraw(false);
            this.lang = lang;
            this.name = name;
            this.size = size;
            this.divider = divider;
            model = lang != null ? DictationAsr.modelOf(lang) : null;
            namePaint.setTextSize(dp(16));
            sizePaint.setTextSize(dp(14));
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeCap(Paint.Cap.ROUND);
            ringPaint.setStrokeWidth(dpf2(2));
            pillTextPaint.setTextSize(dp(14));
            pillTextPaint.setTypeface(AndroidUtilities.bold());
            // the ItemOptions checkmark: no circle, nothing when off
            check = new CheckBox2(context, 26);
            check.setDrawUnchecked(false);
            check.setColor(-1, -1, Theme.key_featuredStickers_addButton);
            check.setDrawBackgroundAsArc(-1);
            addView(check, LayoutHelper.createFrame(26, 26, Gravity.CENTER_VERTICAL | (LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT), 20, 0, 20, 0));
            update();
            progressT.force(progress);
            downloadedT.force(pill() ? 0 : 1);
            downloadingT.force(busy() ? 1 : 0);
        }

        void update() {
            final boolean on;
            if (model == null) {
                downloaded = true;
                on = DictationAsr.isAutoDetect();
            } else {
                downloaded = DictationAsr.isLanguageDownloaded(lang); // English (Russian) comes with any model having it
                // ticks only for the languages picked by hand (Auto-Detect off)
                on = downloaded && !DictationAsr.isAutoDetect() && DictationAsr.isLanguageEnabled(lang);
            }
            // a downloaded model's background check for newer files counts only after Update was tapped
            final boolean loading = model != null && DictationAsr.isLanguageDownloading(lang);
            if (!loading) updating = false;
            downloading = loading && (!downloaded || updating);
            updatable = downloaded && !downloading && DictationAsr.updatableModel(lang) != null;
            if (pill() && !downloading) label = downloaded ? UPDATE : DOWNLOAD;
            progress = model != null ? DictationAsr.languageProgress(lang) : 0;
            check.setChecked(on, isAttachedToWindow());
            // not downloaded: the pill bounces instead of the whole row rippling
            final boolean ripple = downloaded;
            if (ripple != (getBackground() != null)) setBackground(ripple ? Theme.getSelectorDrawable(false) : null);
            invalidate();
        }

        /** The pill is up: Download, or Update, or its spinner. */
        private boolean pill() {
            return !downloaded || updatable || downloading;
        }

        /** The spinner in the pill: downloading, and on as the pill fades out after it. */
        private boolean busy() {
            return downloading || !pill();
        }

        private void onPillClick() {
            if (downloading) return;
            if (!downloaded) {
                DictationAsr.download(model);
            } else if (updatable) {
                updating = true;
                DictationAsr.update(DictationAsr.updatableModel(lang));
            }
            update();
        }

        void onClick() {
            if (!downloaded) {
                if (!downloading) DictationAsr.download(model);
            } else if (DictationAsr.isAutoDetect()) {
                DictationAsr.selectLanguage(lang);
            } else {
                DictationAsr.setLanguageEnabled(lang, !DictationAsr.isLanguageEnabled(lang));
            }
            update();
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent e) {
            final int a = e.getAction();
            if (a == android.view.MotionEvent.ACTION_DOWN) {
                final boolean onPill = pill() && !downloading && pill.contains(e.getX(), e.getY());
                pillBounce.setPressed(onPill);
                if (onPill) return true; // the pill owns this tap: it bounces and downloads on release
            } else if (a == android.view.MotionEvent.ACTION_MOVE) {
                if (pillBounce.isPressed() && !pill.contains(e.getX(), e.getY())) pillBounce.setPressed(false);
                if (pillBounce.isPressed()) return true;
            } else if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL) {
                final boolean was = pillBounce.isPressed();
                pillBounce.setPressed(false);
                if (was) {
                    if (a == android.view.MotionEvent.ACTION_UP) {
                        performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                        onPillClick();
                    }
                    return true;
                }
            }
            return pillBounce.isPressed() || super.onTouchEvent(e);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(dp(50) + (divider ? 1 : 0), MeasureSpec.EXACTLY));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final boolean rtl = LocaleController.isRTL;
            final int gray = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2);
            final int accent = Theme.getColor(Theme.key_featuredStickers_addButton);
            final float cy = dp(25);
            namePaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            sizePaint.setColor(gray);
            final float nameW = namePaint.measureText(name);
            final float baseline = cy + dp(5.5f);
            canvas.drawText(name, rtl ? getWidth() - dp(21) - nameW : dp(21), baseline, namePaint);
            if (size != null) {
                final float sizeW = sizePaint.measureText(size);
                canvas.drawText(size, rtl ? getWidth() - dp(21) - nameW - dp(8) - sizeW : dp(21) + nameW + dp(8), baseline, sizePaint);
            }

            final float done = downloadedT.set(!pill());
            // the spinner stays on while the pill fades out after the download (a row without the pill never shows the text)
            final float busy = downloadingT.set(busy());
            final float p = progressT.set(progress);
            check.setAlpha(done);
            if (done < 1f) {
                final float textW = pillTextPaint.measureText(label);
                final float w = textW + dp(28), h = dp(30);
                final float right = rtl ? dp(17) + w : getWidth() - dp(17);
                pill.set(right - w, cy - h / 2f, right, cy + h / 2f);
                final float a = 1f - done;
                final float sc = (1f - .2f * done) * pillBounce.getScale(.08f);
                canvas.save();
                canvas.scale(sc, sc, pill.centerX(), pill.centerY());
                pillPaint.setColor(Theme.multAlpha(accent, a));
                canvas.drawRoundRect(pill, h / 2f, h / 2f, pillPaint);
                final int onAccent = Theme.getColor(Theme.key_featuredStickers_buttonText);
                // as ButtonWithCounterView: the text leaves upwards (flattening), the spinner rises from below, in the pill
                canvas.save();
                pillClip.rewind();
                pillClip.addRoundRect(pill, h / 2f, h / 2f, android.graphics.Path.Direction.CW);
                canvas.clipPath(pillClip);
                final float shift = dp(16);
                if (busy < 1f) {
                    pillTextPaint.setColor(Theme.multAlpha(onAccent, a * (1f - busy)));
                    canvas.save();
                    canvas.translate(0, -busy * shift);
                    canvas.scale(1f, 1f - .4f * busy, pill.centerX(), pill.centerY());
                    canvas.drawText(label, pill.centerX() - textW / 2f, pill.centerY() + dp(5), pillTextPaint);
                    canvas.restore();
                }
                if (busy > 0f) {
                    // a spinning arc (one turn a second) as long as the download's progress — clamped to 10…90 % so it
                    // always reads as a spinner
                    final long now = android.os.SystemClock.uptimeMillis();
                    if (spinLast != 0) spinAngle = (spinAngle + (now - spinLast) * .36f) % 360f;
                    spinLast = now;
                    final float r = dp(8);
                    final float scy = pill.centerY() + (1f - busy) * shift;
                    arc.set(pill.centerX() - r, scy - r, pill.centerX() + r, scy + r);
                    ringPaint.setColor(Theme.multAlpha(onAccent, a * busy));
                    canvas.drawArc(arc, spinAngle - 90, 360f * Math.max(.1f, Math.min(.9f, p)), false, ringPaint);
                }
                canvas.restore();
                canvas.restore();
                if (busy > 0f || done > 0f) invalidate();
            } else {
                spinLast = 0;
            }
            if (divider) {
                canvas.drawLine(rtl ? 0 : dp(21), getHeight() - 1, rtl ? getWidth() - dp(21) : getWidth(), getHeight() - 1, Theme.dividerPaint);
            }
        }
    }
}
