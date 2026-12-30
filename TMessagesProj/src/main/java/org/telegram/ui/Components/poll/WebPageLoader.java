package org.telegram.ui.Components.poll;

import androidx.collection.LongSparseArray;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tlgen.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public class WebPageLoader {
    private final int currentAccount;

    public WebPageLoader(int currentAccount) {
        this.currentAccount = currentAccount;
    }

    private final HashMap<String, TLGen_WebPage> pages = new HashMap<>();
    private final HashMap<String, ArrayList<Utilities.Callback2<TLGen_WebPage, TLObject>>> callbacks = new HashMap<>();

    public boolean isLoading(String url) {
        return callbacks.containsKey(url);
    }

    public TLGen_WebPage getWebPage(String url) {
        return pages.get(url);
    }

    public void get(String url, Utilities.Callback2<TLGen_WebPage, TLObject> callback) {
        if (pages.containsKey(url)) {
            callback.run(pages.get(url), null);
            return;
        }

        final boolean loading = callbacks.containsKey(url);
        ArrayList<Utilities.Callback2<TLGen_WebPage, TLObject>> callbacksList = callbacks.get(url);
        if (callbacksList == null) {
            callbacksList = new ArrayList<>();
            callbacks.put(url, callbacksList);
        }
        callbacksList.add(callback);
        if (loading) {
            return;
        }

        TLMethod_messages_getWebPagePreview req = new TLMethod_messages_getWebPagePreview();
        req.message = url;
        ConnectionsManager.getInstance(currentAccount).sendRequestTyped(req, AndroidUtilities::runOnUIThread, (res, err) -> {
            TLGen_WebPage webPage = null;
            if (res != null) {
                MessagesController.getInstance(currentAccount).putUsers(res.users, false);
                MessagesController.getInstance(currentAccount).putChats(res.chats, false);
                if (res.media != null) {
                    webPage = res.media.webpage;
                }
            }
            pages.put(url, webPage);
            ArrayList<Utilities.Callback2<TLGen_WebPage, TLObject>> cbs = callbacks.remove(url);
            if (cbs != null) {
                for (Utilities.Callback2<TLGen_WebPage, TLObject> cb : cbs) {
                    cb.run(webPage, err);
                }
            }
        });
    }

    public void apply(LongSparseArray<TLGen_WebPage> newPages) {
        for (Map.Entry<String, TLGen_WebPage> entry : pages.entrySet()) {
            if (entry.getValue() == null) {
                continue;
            }

            final TLGen_WebPage updated = newPages.get(entry.getValue().id);
            if (updated != null) {
                entry.setValue(updated);
            }
        }
    }
}
