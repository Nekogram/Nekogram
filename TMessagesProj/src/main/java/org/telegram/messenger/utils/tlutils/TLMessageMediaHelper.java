package org.telegram.messenger.utils.tlutils;

import org.telegram.messenger.MessagesController;
import org.telegram.tgnet.TLRPC;

public class TLMessageMediaHelper {
    private TLMessageMediaHelper() {

    }

    public static TLRPC.Document getDocument(TLRPC.MessageMedia media) {
        if (!media.alt_documents.isEmpty() && !MessagesController.isStoryQualityFull()) {
            return media.alt_documents.get(0);
        }
        return media.document;
    }
}
