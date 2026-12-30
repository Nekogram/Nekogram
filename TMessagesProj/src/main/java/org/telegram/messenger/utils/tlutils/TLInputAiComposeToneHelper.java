package org.telegram.messenger.utils.tlutils;

import android.text.TextUtils;

import org.telegram.tlgen.*;

public class TLInputAiComposeToneHelper {
    private TLInputAiComposeToneHelper() {

    }

    public static TLGen_InputAiComposeTone of(TLGen_AiComposeTone tone) {
        if (tone instanceof TLGen_AiComposeTone_aiComposeTone) {
            final TLGen_InputAiComposeTone_inputAiComposeToneID input = new TLGen_InputAiComposeTone_inputAiComposeToneID();
            input.id = ((TLGen_AiComposeTone_aiComposeTone) tone).id;
            input.access_hash = ((TLGen_AiComposeTone_aiComposeTone) tone).access_hash;
            return input;
        } else if (tone instanceof TLGen_AiComposeTone_aiComposeToneDefault) {
            final TLGen_InputAiComposeTone_inputAiComposeToneDefault input = new TLGen_InputAiComposeTone_inputAiComposeToneDefault();
            input.tone = ((TLGen_AiComposeTone_aiComposeToneDefault) tone).tone;
            return input;
        }
        return null;
    }

    public static TLGen_InputAiComposeTone_inputAiComposeToneDefault ofDefault(String tone) {
        TLGen_InputAiComposeTone_inputAiComposeToneDefault i = new TLGen_InputAiComposeTone_inputAiComposeToneDefault();
        i.tone = tone;
        return i;
    }

    public static boolean equals(TLGen_InputAiComposeTone a, TLGen_InputAiComposeTone b) {
        if (a == null && b == null) return true;
        if (a == null || b == null) return false;
        if (a instanceof TLGen_InputAiComposeTone_inputAiComposeToneDefault)
            return b instanceof TLGen_InputAiComposeTone_inputAiComposeToneDefault && TextUtils.equals(((TLGen_InputAiComposeTone_inputAiComposeToneDefault) a).tone, ((TLGen_InputAiComposeTone_inputAiComposeToneDefault) b).tone);
        if (a instanceof TLGen_InputAiComposeTone_inputAiComposeToneID)
            return b instanceof TLGen_InputAiComposeTone_inputAiComposeToneID && ((TLGen_InputAiComposeTone_inputAiComposeToneID) a).id == ((TLGen_InputAiComposeTone_inputAiComposeToneID) b).id && ((TLGen_InputAiComposeTone_inputAiComposeToneID) a).access_hash == ((TLGen_InputAiComposeTone_inputAiComposeToneID) b).access_hash;
        if (a instanceof TLGen_InputAiComposeTone_inputAiComposeToneSlug)
            return b instanceof TLGen_InputAiComposeTone_inputAiComposeToneSlug && TextUtils.equals(((TLGen_InputAiComposeTone_inputAiComposeToneSlug) a).slug, ((TLGen_InputAiComposeTone_inputAiComposeToneSlug) b).slug);
        if (a instanceof TLGen_InputAiComposeTone_inputAiComposeToneSingleUse)
            return b instanceof TLGen_InputAiComposeTone_inputAiComposeToneSingleUse && TextUtils.equals(((TLGen_InputAiComposeTone_inputAiComposeToneSingleUse) a).custom_prompt, ((TLGen_InputAiComposeTone_inputAiComposeToneSingleUse) b).custom_prompt);
        return false;
    }
}
