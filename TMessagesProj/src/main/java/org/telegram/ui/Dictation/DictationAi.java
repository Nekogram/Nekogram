// [DICTATION] AI styles for the dictation island. Uses the SAME tones as the composer's AI button / AIEditorAlert
// (AiTonesController → AiComposeTone, rendered with their custom emoji) and the same request
// (messages.composeMessageWithAI). "Enhance" = the default style (server: the default "voice" tone, made for transcribed
// speech — drops filler words and repetitions, fixes punctuation). Only the server's tones are offered; a failed request
// leaves the text as it was and reports the error.
package org.telegram.ui.Dictation;

import android.text.TextUtils;

import org.telegram.messenger.AiTonesController;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.utils.tlutils.TLInputAiComposeToneHelper;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;

import java.util.ArrayList;

public class DictationAi {

    /** One entry of the styles menu. */
    public static class Style {
        private final String title;
        public final long emojiId;       // custom emoji of a server tone (0 = none)
        public final TLGen_AiComposeTone tone; // null = Enhance
        public final boolean enhance;
        public boolean proofread;       // [AI-INLINE] Fix: spelling / punctuation (composeMessageWithAI.proofread)
        public String translateLang;    // [AI-INLINE] Translate to this language
        public int iconRes;             // [AI-INLINE] menu icon for a style without an emoji

        Style(String title, long emojiId, TLGen_AiComposeTone tone, boolean enhance) {
            this.title = title;
            this.emojiId = emojiId;
            this.tone = tone;
            this.enhance = enhance;
        }

        public String title() {
            return enhance ? LocaleController.getString(R.string.SpeechToTextEnhance) : title;
        }

        /** [AI-INLINE] Translate into {@code lang}; titled with the language's name */
        public static Style translate(String lang) {
            final Style s = new Style(org.telegram.ui.Components.TranslateAlert2.capitalFirst(org.telegram.ui.Components.TranslateAlert2.languageName(lang)), 0, null, false);
            s.translateLang = lang;
            s.iconRes = R.drawable.outline_ai_translate2;
            return s;
        }
    }

    /** [AI-INLINE] Enhance on a typed text: the AI editor's Fix (proofread), not the "voice" tone made for speech */
    public static final Style ENHANCE_TEXT = new Style(null, 0, null, true);
    static {
        ENHANCE_TEXT.proofread = true;
    }

    public interface Result {
        /** {@code text} null = failed; {@code error} is the server's (null on a timeout). */
        void done(String text, TLRPC.TL_error error);
    }

    public static final Style ENHANCE = new Style(null, 0, null, true);

    private static final long TIMEOUT_MS = 25_000;

    private final int currentAccount;
    private int requestId = -1;

    public DictationAi(int currentAccount) {
        this.currentAccount = currentAccount;
        try {
            MessagesController.getInstance(currentAccount).getTonesController().load();
        } catch (Exception ignore) {}
    }

    /** The account's AI tones (from the server); empty until they're loaded. */
    public ArrayList<Style> styles() {
        final ArrayList<Style> list = new ArrayList<>();
        final AiTonesController c = MessagesController.getInstance(currentAccount).getTonesController();
        if (c != null) {
            for (TLGen_AiComposeTone tone : c.tones) {
                if (tone == null || TextUtils.isEmpty(tone.title)) continue;
                list.add(new Style(tone.title, tone.emoji_id, tone, false));
            }
        }
        return list;
    }

    public void cancel() {
        if (requestId >= 0) {
            ConnectionsManager.getInstance(currentAccount).cancelRequest(requestId, true);
            requestId = -1;
        }
    }

    public void apply(Style style, String text, Result result) {
        cancel();
        if (!style.enhance && style.tone == null && !style.proofread && style.translateLang == null) {
            AndroidUtilities.runOnUIThread(() -> result.done(null, null));
            return;
        }
        final long started = System.currentTimeMillis();
        final TLMethod_messages_composeMessageWithAI req = new TLMethod_messages_composeMessageWithAI();
        final TLRPC.TL_textWithEntities t = new TLRPC.TL_textWithEntities();
        t.text = text;
        req.text = t;
        if (style.translateLang != null) {
            req.translate_to_lang = style.translateLang;
        } else if (style.proofread) {
            req.proofread = true;
        } else if (style.enhance) {
            req.tone = TLInputAiComposeToneHelper.ofDefault("voice");
        } else {
            req.tone = TLInputAiComposeToneHelper.of(style.tone);
        }
        final boolean[] done = new boolean[1];
        // tones can take a while server-side; don't leave "Style…" shimmering forever
        AndroidUtilities.runOnUIThread(() -> {
            if (done[0]) return;
            done[0] = true;
            cancel();
            result.done(null, null);
        }, TIMEOUT_MS);
        requestId = ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (res, err) -> {
            requestId = -1;
            if (done[0]) return;
            done[0] = true;
            if (res != null && res.result_text != null && !TextUtils.isEmpty(res.result_text.text)) {
                // keep the "Enhancing…" shimmer on screen for at least a beat
                final long wait = Math.max(0, 900 - (System.currentTimeMillis() - started));
                AndroidUtilities.runOnUIThread(() -> result.done(res.result_text.text, null), wait);
            } else {
                result.done(null, err);
            }
        });
    }
}
