// [AI-ALWAYS] "Always use in this chat" for the AI Editor (iOS demo 11-03): a per-chat rewrite setting stored in the app's
// own prefs, the server rewrite call (the same TLMethod_messages_composeMessageWithAI the sheet's Apply uses, built by
// AIEditorAlert.buildRequest) and the send-button effects: slow-twinkling sparkles while the setting is on, and a
// clipped comet wave inside the circle while the rewrite request runs.
package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Base64;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.utils.tlutils.TLInputAiComposeToneHelper;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;

public class AiAlways {

    // ---------------------------------------------------------------- per-chat setting

    public static class Setting {
        public boolean proofread, emojify;
        public String lang;                         // translate_to_lang, null = not a translation
        public TLGen_InputAiComposeTone tone; // may be null
        public String label;                        // "Russian", "Viking", "Viking Russian" …
        public int tab;                             // AIEditorAlert.TAB_*
    }

    // Translate / Style live on the server (aicompose.setChatStyle, read back from the drafts; MediaDataController keeps
    // them). Fix (proofread) has no server form: it stays in the app's own prefs, like everything in a secret chat.
    // One mode at a time: turning one on clears the other.

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("anim_ai_always", Context.MODE_PRIVATE);
    }

    private static String key(int account, long dialogId) {
        return account + "_" + dialogId;
    }

    private static final android.util.LongSparseArray<Setting> cache = new android.util.LongSparseArray<>();
    private static final android.util.LongSparseArray<Boolean> cacheLoaded = new android.util.LongSparseArray<>();

    private static long ck(int account, long dialogId) {
        return dialogId * 8 + account;
    }

    private static boolean localOnly(long dialogId) {
        return DialogObject.isEncryptedDialog(dialogId);
    }

    public static Setting get(int account, long dialogId) {
        if (dialogId == 0) return null;
        if (!localOnly(dialogId)) {
            final TLGen_InputAiComposeStyle style = MediaDataController.getInstance(account).getAiChatStyle(dialogId);
            if (style != null) return fromStyle(account, style);
        }
        final Setting local = getLocal(account, dialogId);
        return local != null && (local.proofread || localOnly(dialogId)) ? local : null;
    }

    private static Setting getLocal(int account, long dialogId) {
        final long k = ck(account, dialogId);
        if (cacheLoaded.get(k) != null) return cache.get(k);
        Setting s = null;
        final String v = prefs().getString(key(account, dialogId), null);
        if (v != null) {
            try {
                final SerializedData d = new SerializedData(Base64.decode(v, Base64.NO_WRAP));
                s = new Setting();
                d.readInt32(false); // version
                s.tab = d.readInt32(false);
                s.proofread = d.readBool(false);
                s.emojify = d.readBool(false);
                s.lang = d.readBool(false) ? d.readString(false) : null;
                s.label = d.readString(false);
                if (d.readBool(false)) {
                    s.tone = TLGen_InputAiComposeTone.TLdeserialize(d, d.readInt32(false), false);
                }
                d.cleanup();
            } catch (Throwable e) {
                s = null;
            }
        }
        cache.put(k, s);
        cacheLoaded.put(k, true);
        return s;
    }

    public static void set(int account, long dialogId, Setting s) {
        if (dialogId == 0) return;
        final boolean local = s != null && (s.proofread || localOnly(dialogId));
        setLocal(account, dialogId, local ? s : null);
        if (!localOnly(dialogId)) {
            MediaDataController.getInstance(account).setAiChatStyle(dialogId, s == null || local ? null : toStyle(s));
        }
    }

    private static void setLocal(int account, long dialogId, Setting s) {
        final long k = ck(account, dialogId);
        if (s == null && cacheLoaded.get(k) != null && cache.get(k) == null) return;
        cache.put(k, s);
        cacheLoaded.put(k, true);
        if (s == null) {
            prefs().edit().remove(key(account, dialogId)).apply();
            return;
        }
        final SerializedData d = new SerializedData();
        d.writeInt32(1);
        d.writeInt32(s.tab);
        d.writeBool(s.proofread);
        d.writeBool(s.emojify);
        d.writeBool(s.lang != null);
        if (s.lang != null) d.writeString(s.lang);
        d.writeString(s.label == null ? "" : s.label);
        final TLGen_InputAiComposeTone tone = normalizeTone(s.tone);
        d.writeBool(tone != null);
        if (tone != null) tone.serializeToStream(d);
        prefs().edit().putString(key(account, dialogId), Base64.encodeToString(d.toByteArray(), Base64.NO_WRAP)).apply();
        d.cleanup();
    }

    /** "No tone" in every spelling (null, a default tone with an empty name) → null; single-use prompts can't be stored. */
    private static TLGen_InputAiComposeTone normalizeTone(TLGen_InputAiComposeTone tone) {
        if (tone instanceof TLGen_InputAiComposeTone_inputAiComposeToneDefault && TextUtils.isEmpty(((TLGen_InputAiComposeTone_inputAiComposeToneDefault) tone).tone)) return null;
        if (tone instanceof TLGen_InputAiComposeTone_inputAiComposeToneSingleUse) return null;
        return tone;
    }

    /** Whether a selection can be kept as the chat's setting (a single-use custom prompt can't: AICOMPOSE_TONE_INVALID). */
    public static boolean storable(Setting s) {
        return s != null && !(s.tone instanceof TLGen_InputAiComposeTone_inputAiComposeToneSingleUse);
    }

    private static TLGen_InputAiComposeStyle toStyle(Setting s) {
        final TLGen_InputAiComposeStyle style = new TLGen_InputAiComposeStyle();
        style.tone = normalizeTone(s.tone);
        style.to_lang = TextUtils.isEmpty(s.lang) ? null : s.lang;
        style.emojify = s.emojify;
        return style;
    }

    private static Setting fromStyle(int account, TLGen_InputAiComposeStyle style) {
        final Setting s = new Setting();
        s.lang = TextUtils.isEmpty(style.to_lang) ? null : style.to_lang;
        s.tone = normalizeTone(style.tone);
        s.emojify = style.emojify;
        s.tab = s.lang != null ? AIEditorAlert.TAB_TRANSLATE : AIEditorAlert.TAB_STYLE;
        final TLGen_AiComposeTone tone = findTone(account, s.tone);
        final String toneTitle = tone != null && !TextUtils.isEmpty(tone.title) ? tone.title : null;
        if (s.lang != null) {
            final String lng = TranslateAlert2.capitalFirst(TranslateAlert2.languageName(s.lang));
            s.label = toneTitle != null ? toneTitle + " " + lng : lng;
        } else {
            s.label = toneTitle != null ? toneTitle : LocaleController.getString(R.string.AIEditorTabStyle);
        }
        if (s.emojify) s.label += " + Emoji";
        return s;
    }

    /** The loaded tone an input tone points at, or null (tones not loaded yet / gone). */
    public static TLGen_AiComposeTone findTone(int account, TLGen_InputAiComposeTone in) {
        if (in == null) return null;
        for (TLGen_AiComposeTone t : MessagesController.getInstance(account).getTonesController().tones) {
            if (in instanceof TLGen_InputAiComposeTone_inputAiComposeToneID && t instanceof TLGen_AiComposeTone_aiComposeTone
                && ((TLGen_InputAiComposeTone_inputAiComposeToneID) in).id == ((TLGen_AiComposeTone_aiComposeTone) t).id) return t;
            if (in instanceof TLGen_InputAiComposeTone_inputAiComposeToneSlug && t instanceof TLGen_AiComposeTone_aiComposeTone
                && TextUtils.equals(((TLGen_InputAiComposeTone_inputAiComposeToneSlug) in).slug, ((TLGen_AiComposeTone_aiComposeTone) t).slug)) return t;
            if (in instanceof TLGen_InputAiComposeTone_inputAiComposeToneDefault && t instanceof TLGen_AiComposeTone_aiComposeToneDefault
                && TextUtils.equals(((TLGen_InputAiComposeTone_inputAiComposeToneDefault) in).tone, ((TLGen_AiComposeTone_aiComposeToneDefault) t).tone)) return t;
        }
        return null;
    }

    public static boolean same(Setting a, Setting b) {
        if (a == null || b == null) return a == b;
        return a.tab == b.tab && a.proofread == b.proofread && a.emojify == b.emojify && TextUtils.equals(a.lang, b.lang)
            && TLInputAiComposeToneHelper.equals(normalizeTone(a.tone), normalizeTone(b.tone));
    }

    // ---------------------------------------------------------------- the rewrite (the sheet's own request)

    /** Rewrites {@code text} with the stored setting. {@code done(result, error)} on the UI thread; returns the request id. */
    public static int request(int account, CharSequence text, Setting s, Utilities.Callback2<CharSequence, TLRPC.TL_error> done) {
        final TLRPC.TL_textWithEntities from = new TLRPC.TL_textWithEntities();
        final CharSequence[] message = new CharSequence[]{text};
        from.entities = MediaDataController.getInstance(account).getEntities(message, true);
        from.text = message[0] == null ? "" : message[0].toString();
        final TLMethod_messages_composeMessageWithAI req = new TLMethod_messages_composeMessageWithAI();
        req.text = from;
        req.proofread = s.proofread;
        req.emojify = s.emojify;
        req.translate_to_lang = s.lang;
        req.tone = s.tone instanceof TLGen_InputAiComposeTone_inputAiComposeToneSingleUse ? s.tone : normalizeTone(s.tone);
        return ConnectionsManager.getInstance(account).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (res, err) -> {
            if (err != null || res == null || res.result_text == null) {
                done.run(null, err != null ? err : new TLRPC.TL_error());
                return;
            }
            done.run(MessageObject.formatTextWithEntities(res.result_text), null);
        });
    }

    // ---------------------------------------------------------------- send button effects

    /**
     * Drawn by ChatActivityEnterView.SendButton on its resting circle: sparkles (setting on, idle) and the "rewriting"
     * wave (request running). All shaders / paths are built once per circle size; per frame only matrices move.
     */
    public static class SendFx {
        private final View view;
        private boolean sparkles, busy, hold;
        private final AnimatedFloat sparkleT, busyT;
        private long busyStart;

        private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path star = new Path();
        private final Paint wavePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cometPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint headPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint streakPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF arcRect = new RectF();
        private final Matrix m = new Matrix();
        private LinearGradient waveShader;
        private SweepGradient cometShader;
        private RadialGradient glowShader;
        private float builtR = -1;
        private int builtFill;

        // random sparkles: preallocated slots, spawn points precomputed outside the plane (per circle size)
        private static final String PLANE = "M6.232,35.046C22.115,28.147 32.706,23.599 38.006,21.401C53.136,15.126 56.28,14.036 58.329,14C58.78,13.992 59.788,14.104 60.441,14.632C60.992,15.078 61.143,15.68 61.216,16.103C61.289,16.526 61.379,17.489 61.307,18.241C60.487,26.831 56.939,47.675 55.134,57.295C54.371,61.366 52.867,62.731 51.411,62.865C48.247,63.155 45.844,60.78 42.78,58.777C37.985,55.643 35.276,53.692 30.621,50.634C25.242,47.1 28.729,45.157 31.795,41.983C32.597,41.152 46.537,28.51 46.807,27.363C46.841,27.22 46.872,26.685 46.554,26.403C46.235,26.12 45.765,26.217 45.426,26.294C44.945,26.402 37.284,31.451 22.444,41.438C20.27,42.927 18.3,43.652 16.536,43.614C14.591,43.572 10.849,42.518 8.067,41.616C4.655,40.51 2.448,39.938 2.684,38.06C2.807,37.082 3.99,36.077 6.232,35.046Z";
        private static final int SLOTS = 3;
        private final float[] spX = new float[SLOTS], spY = new float[SLOTS], spR = new float[SLOTS], spRot = new float[SLOTS];
        private final long[] spStart = new long[SLOTS];
        private final int[] spLife = new int[SLOTS];
        private final boolean[] spAlive = new boolean[SLOTS];
        private final java.util.Random rnd = new java.util.Random(0x5A1A7EL);
        private float[] candX, candY, candMax; // offsets from the centre + the biggest star that fits there
        private int candCount;
        private float candR = -1;
        private long nextSpawn;
        private float lastX = Float.NaN, lastY = Float.NaN;

        // trail stars (wave): preallocated per-slot parameters
        private static final int TRAILS = 5;
        private final float[] trPhase = new float[TRAILS], trPeriod = new float[TRAILS], trOff = new float[TRAILS], trSize = new float[TRAILS], trTail = new float[TRAILS];

        /** The plane "flying" while the wave runs: vertical bob (px) and rotation wobble (deg), 0 at rest. */
        public float planeDy() {
            final float b = busyT.get();
            if (b <= 0.001f) return 0;
            final float t = t();
            return dp(1.25f) * b * (float) Math.sin(2 * Math.PI * t / 1.3f + .6f * Math.sin(2 * Math.PI * t / 3.1f));
        }

        public float planeRot() {
            final float b = busyT.get();
            if (b <= 0.001f) return 0;
            final float t = t();
            return 3.5f * b * (float) Math.sin(2 * Math.PI * t / 1.7f + 1.1f + .5f * Math.sin(2 * Math.PI * t / 2.9f));
        }

        /** [AI-SEND-PREVIEW] other buttons drawing this same effect (the long-press preview's copy): the same stars, same
         *  places, same clock — nothing jumps when the preview opens or closes */
        private final java.util.ArrayList<View> mirrors = new java.util.ArrayList<>();

        public void addMirror(View v) {
            if (v != null && !mirrors.contains(v)) mirrors.add(v);
            if (v != null) v.invalidate();
        }

        public void removeMirror(View v) {
            mirrors.remove(v);
        }

        private void invalidateAll() {
            view.invalidate();
            for (int i = 0; i < mirrors.size(); i++) mirrors.get(i).invalidate();
        }

        public SendFx(View view) {
            this.view = view;
            final java.util.Random tr = new java.util.Random(0x7A11L);
            final float[] offs = {-1f, 1f, -.6f, .7f, -.85f};
            for (int i = 0; i < TRAILS; i++) {
                trPhase[i] = tr.nextFloat() * 2f;
                trPeriod[i] = .75f + tr.nextFloat() * .55f;
                trOff[i] = offs[i] * dp(9 + tr.nextInt(5));    // beside the plane, never through it
                trSize[i] = dp(1.6f + tr.nextFloat() * 1.4f);
                trTail[i] = dp(6 + tr.nextInt(6));
            }
            sparkleT = new AnimatedFloat(view, 0, 420, CubicBezierInterpolator.EASE_OUT_QUINT);
            busyT = new AnimatedFloat(view, 0, 360, CubicBezierInterpolator.EASE_OUT);
            // a 4-point star (unit radius): concave sides, like the filled sparkle icons
            star.moveTo(0, -1);
            star.quadTo(0.2f, -0.2f, 1, 0);
            star.quadTo(0.2f, 0.2f, 0, 1);
            star.quadTo(-0.2f, 0.2f, -1, 0);
            star.quadTo(-0.2f, -0.2f, 0, -1);
            star.close();
            cometPaint.setStyle(Paint.Style.STROKE);
            cometPaint.setStrokeCap(Paint.Cap.ROUND);
            streakPaint.setStyle(Paint.Style.STROKE);
            streakPaint.setStrokeCap(Paint.Cap.ROUND);
        }

        public void setSparkles(boolean on) {
            if (sparkles == on) return;
            sparkles = on;
            invalidateAll();
        }

        public void setBusy(boolean on) {
            if (busy == on) return;
            busy = on;
            if (on) busyStart = SystemClock.uptimeMillis();
            busyT.setDuration(on ? 300 : 560);
            invalidateAll();
        }

        /** The whole rewrite (request + reflow + send): sparkles stay away even after the wave eased out. */
        public void setHold(boolean on) {
            if (hold == on) return;
            hold = on;
            invalidateAll();
        }

        public boolean isBusy() {
            return busy;
        }

        private void build(float r, int fill) {
            if (builtR == r && builtFill == fill) return;
            builtR = r;
            builtFill = fill;
            // soft light band drifting diagonally through the circle (mirrored → seamless loop)
            waveShader = new LinearGradient(0, 0, 2.2f * r, 0,
                new int[]{0x00FFFFFF, 0x00FFFFFF, 0x38FFFFFF, 0x00FFFFFF, 0x00FFFFFF},
                new float[]{0f, .3f, .5f, .7f, 1f}, Shader.TileMode.REPEAT);
            wavePaint.setShader(waveShader);
            // comet tail: transparent → cyan → white head, ~150° long (sweep runs clockwise from 0°)
            cometShader = new SweepGradient(0, 0,
                new int[]{0x0090ECFF, 0x0090ECFF, 0x8C9CF0FF, 0xE6D8F8FF, 0xFFFFFFFF},
                new float[]{0f, .55f, .8f, .95f, 1f});
            cometPaint.setShader(cometShader);
            // the outer halo (outside the clip): the circle's own blue, lightened
            final int halo = androidx.core.graphics.ColorUtils.blendARGB(fill, 0xFF9FE8FF, .55f);
            glowShader = new RadialGradient(0, 0, r + dp(4),
                new int[]{halo & 0x00FFFFFF, halo & 0x00FFFFFF | 0x80000000, halo & 0x00FFFFFF},
                new float[]{(r - dp(1)) / (r + dp(4)), (r + dp(.5f)) / (r + dp(4)), 1f}, Shader.TileMode.CLAMP);
            glowPaint.setShader(glowShader);
        }

        /** Under the circle (outside its clip): the halo while rewriting. */
        public void drawGlow(Canvas c, RectF circle, int fill) {
            final float b = busyT.set(busy);
            if (b <= 0.003f) return;
            final float r = circle.height() / 2f;
            build(r, fill);
            c.save();
            c.translate(circle.centerX(), circle.centerY());
            glowPaint.setAlpha((int) (255 * b * (.75f + .25f * (float) Math.sin(t() * 4.2f))));
            c.drawCircle(0, 0, r + dp(4), glowPaint);
            c.restore();
        }

        private float t() {
            return (SystemClock.uptimeMillis() - busyStart) / 1000f;
        }

        /** Inside the circle, under the icon: the light band + speed streaks. */
        public void drawUnder(Canvas c, RectF circle, int fill) {
            final float b = busyT.set(busy);
            if (b <= 0.003f) return;
            final float r = circle.height() / 2f;
            build(r, fill);
            final float t = t();
            c.save();
            clip.rewind();
            clip.addCircle(circle.centerX(), circle.centerY(), r, Path.Direction.CW);
            c.clipPath(clip);
            c.translate(circle.centerX(), circle.centerY());
            // band: along the plane's flight direction (−32°), looping every 1.25 s
            m.reset();
            m.setTranslate(-r * 1.1f + (t / 1.25f % 1f) * 2.2f * r, 0);
            m.postRotate(-32f);
            waveShader.setLocalMatrix(m);
            wavePaint.setAlpha((int) (255 * b));
            c.drawRect(-r, -r, r, r, wavePaint);
            // tiny 4-point stars streaking past (down-left, behind the plane), each with a short tapering tail
            final float ux = -.848f, uy = .530f; // the plane flies up-right (−32°); the air flows back down-left
            for (int i = 0; i < TRAILS; i++) {
                final float q = (t + trPhase[i]) / trPeriod[i];
                final int cycle = (int) Math.floor(q);
                final float p = q - cycle;                                     // 0..1 along the path
                // a little irregularity per pass: side offset + size drift by cycle (hash, no allocation)
                final float jit = (((cycle * 7919 + i * 104729) & 1023) / 1023f) - .5f;
                final float off = trOff[i] + jit * dp(3);
                final float along = -r * 1.05f + p * r * 2.1f;
                final float px = ux * along - uy * off, py = uy * along + ux * off;
                final float a = (float) Math.sin(Math.PI * p) * b * FLY_STAR_K; // [AI-STARS-SOFT]
                if (a <= .01f) continue;
                final float sz = trSize[i] * (1f + jit * .3f);
                final float tail = trTail[i];
                // tail: a few segments, thinner and fainter towards the end
                for (int k = 0; k < 4; k++) {
                    final float f0 = k / 4f, f1 = (k + 1) / 4f;
                    streakPaint.setStrokeWidth(Math.max(dp(.5f), sz * .55f * (1f - f0)));
                    streakPaint.setColor(Color.argb((int) (255 * a * .55f * (1f - f0) * (1f - f0)), 255, 255, 255));
                    c.drawLine(px - ux * tail * f0, py - uy * tail * f0, px - ux * tail * f1, py - uy * tail * f1, streakPaint);
                }
                starPaint.setColor(Color.WHITE);
                starPaint.setAlpha((int) (255 * a));
                c.save();
                c.translate(px, py);
                c.rotate(30f * p);
                c.scale(sz, sz);
                c.drawPath(star, starPaint);
                c.restore();
            }
            c.restore();
        }

        /** [AI-STARS-SOFT] user 11-09: the stars flying through the send button read too bright white → ~half */
        private static final float FLY_STAR_K = 0.5f;

        /** Over the icon: sparkles (idle) and the comet on the rim (rewriting). */
        public void drawOver(Canvas c, RectF circle, int iconColor, int fill) {
            final float b = busyT.set(busy);
            final float s = sparkleT.set(sparkles && !busy && !hold);
            final float r = circle.height() / 2f;
            final float cx = circle.centerX(), cy = circle.centerY();
            final long now = SystemClock.uptimeMillis();
            final boolean sparkling = sparkles && !busy && !hold;
            if (s > 0.003f) {
                buildCandidates(r);
                if (sparkling) spawn(now);
                starPaint.setColor(iconColor);
                for (int i = 0; i < SLOTS; i++) {
                    if (!spAlive[i]) continue;
                    final float p = (now - spStart[i]) / (float) spLife[i];
                    if (p >= 1f) {
                        spAlive[i] = false;
                        continue;
                    }
                    // pop in (scale + fade, ease-out), short hold, shrink + fade out
                    final float in = Math.min(1f, p / .3f), out = Math.min(1f, (1f - p) / .4f);
                    final float e = CubicBezierInterpolator.EASE_OUT.getInterpolation(in) * CubicBezierInterpolator.EASE_BOTH.getInterpolation(out);
                    final float sc = spR[i] * s * (.25f + .75f * e);
                    starPaint.setAlpha((int) (255 * s * e));
                    c.save();
                    c.translate(cx + spX[i], cy + spY[i]);
                    c.rotate(spRot[i] * (p - .5f));
                    c.scale(sc, sc);
                    c.drawPath(star, starPaint);
                    c.restore();
                }
            } else {
                for (int i = 0; i < SLOTS; i++) spAlive[i] = false;
                nextSpawn = 0;
            }
            if (b > 0.003f) {
                build(r, fill);
                final float t = t();
                c.save();
                c.translate(cx, cy);
                // clockwise lap every 1.1 s, starting at the bottom (90°) like the demo; slight ease per lap
                final float lap = t / 1.1f;
                final float frac = lap % 1f;
                final float ang = 90f + 360f * ((float) Math.floor(lap) + (frac - .06f * (float) Math.sin(frac * 2 * Math.PI)));
                m.reset();
                m.setRotate(ang - 360f); // the sweep's bright end (1.0 = 360°) sits at the head angle
                cometShader.setLocalMatrix(m);
                final float ar = r - dp(2.2f);
                arcRect.set(-ar, -ar, ar, ar);
                cometPaint.setStrokeWidth(dp(2.6f));
                cometPaint.setAlpha((int) (255 * b));
                c.drawArc(arcRect, ang - 160f, 160f, false, cometPaint);
                final double hr = Math.toRadians(ang);
                final float hx = (float) Math.cos(hr) * ar, hy = (float) Math.sin(hr) * ar;
                headPaint.setColor(Color.argb((int) (110 * b), 200, 245, 255));
                c.drawCircle(hx, hy, dp(3.6f), headPaint);
                headPaint.setColor(Color.argb((int) (255 * b), 255, 255, 255));
                c.drawCircle(hx, hy, dp(1.7f), headPaint);
                c.restore();
            }
            if (s > 0.003f || b > 0.003f || sparkleT.isInProgress() || busyT.isInProgress()) invalidateAll();
        }

        /** Once per circle size: grid points inside the circle whose star (of size candMax) stays clear of the plane. */
        private void buildCandidates(float r) {
            if (candR == r) return;
            candR = r;
            final Path plane = androidx.core.graphics.PathParser.createPathFromPathData(PLANE);
            final Matrix pm = new Matrix();
            pm.setTranslate(-36, -36);
            pm.postScale(dp(24) / 72f, dp(24) / 72f);
            plane.transform(pm);
            final android.graphics.Region clipR = new android.graphics.Region(-(int) r - 2, -(int) r - 2, (int) r + 2, (int) r + 2);
            final android.graphics.Region region = new android.graphics.Region();
            region.setPath(plane, clipR);
            final int n = 13;
            candX = new float[n * n];
            candY = new float[n * n];
            candMax = new float[n * n];
            candCount = 0;
            final float minR = r * .09f, maxR = r * .2f, margin = dp(1.5f);
            for (int iy = 0; iy < n; iy++) {
                for (int ix = 0; ix < n; ix++) {
                    final float x = -r + 2 * r * (ix + .5f) / n, y = -r + 2 * r * (iy + .5f) / n;
                    final float d = (float) Math.hypot(x, y);
                    float best = 0;
                    for (float rad = maxR; rad >= minR - .01f; rad -= (maxR - minR) / 4f) {
                        if (d + rad > r - dp(2.5f)) continue; // keep off the rim
                        if (clear(region, x, y, rad + margin)) {
                            best = rad;
                            break;
                        }
                    }
                    if (best > 0) {
                        candX[candCount] = x;
                        candY[candCount] = y;
                        candMax[candCount] = best;
                        candCount++;
                    }
                }
            }
        }

        private static boolean clear(android.graphics.Region region, float x, float y, float rad) {
            if (region.contains((int) x, (int) y)) return false;
            for (int k = 0; k < 12; k++) {
                final double a = k * Math.PI / 6;
                for (float f = .5f; f <= 1f; f += .5f) {
                    if (region.contains((int) (x + Math.cos(a) * rad * f), (int) (y + Math.sin(a) * rad * f))) return false;
                }
            }
            return true;
        }

        /** 1–3 alive, staggered gaps, never the same spot twice in a row, never overlapping each other. */
        private void spawn(long now) {
            if (candCount == 0) return;
            if (nextSpawn == 0) nextSpawn = now + 120;
            if (now < nextSpawn) return;
            int alive = 0, free = -1;
            for (int i = 0; i < SLOTS; i++) {
                if (spAlive[i] && now - spStart[i] < spLife[i]) alive++;
                else if (free < 0) free = i;
            }
            if (free < 0) {
                nextSpawn = now + 200 + rnd.nextInt(300);
                return;
            }
            for (int attempt = 0; attempt < 24; attempt++) {
                final int k = rnd.nextInt(candCount);
                final float x = candX[k], y = candY[k];
                final float maxR = candMax[k], minR = candR * .09f;
                final float rad = minR + rnd.nextFloat() * Math.max(0, maxR - minR);
                if (!Float.isNaN(lastX) && Math.hypot(x - lastX, y - lastY) < candR * .45f) continue;
                boolean overlap = false;
                for (int i = 0; i < SLOTS; i++) {
                    if (spAlive[i] && Math.hypot(x - spX[i], y - spY[i]) < rad + spR[i] + dp(2)) {
                        overlap = true;
                        break;
                    }
                }
                if (overlap) continue;
                spX[free] = x;
                spY[free] = y;
                spR[free] = rad;
                spRot[free] = (rnd.nextBoolean() ? 1 : -1) * (10 + rnd.nextInt(14));
                spStart[free] = now;
                spLife[free] = 900 + rnd.nextInt(700);
                spAlive[free] = true;
                lastX = x;
                lastY = y;
                break;
            }
            // with nothing alive come back soon; the more alive, the longer the gap
            nextSpawn = now + (alive == 0 ? 200 + rnd.nextInt(250) : 300 + rnd.nextInt(600));
        }
    }
}
