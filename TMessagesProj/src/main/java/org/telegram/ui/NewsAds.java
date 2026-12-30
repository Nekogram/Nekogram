package org.telegram.ui;

// [NEWS-ADS] Sponsored posts for the News feed: the ad model, each tab's queue of ads from feed.getSponsoredMessages,
// and the constructor's settings. Unlike a channel's ads, the feed's are shown to Premium subscribers too.

import android.graphics.Bitmap;
import android.net.Uri;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tlgen.*;

import java.util.ArrayList;
import java.util.HashSet;

public class NewsAds {

    /**
     * The ads constructor (the palette in News's left corner: label, weight, dots, button, shuffle). Hidden for now: the
     * style is chosen (Post, "Ad" regular with the dots, no button) and the getters below return it. true brings the
     * constructor back with its saved choices.
     */
    public static final boolean CONSTRUCTOR = false;

    public static final int DESIGN_OFF = 0, DESIGN_POST = 1, DESIGN_CARD = 2, DESIGN_BANNER = 3;
    public static final String[] DESIGN_NAMES = {"No ads", "Post", "Card", "Banner"};
    public static final String[] LABELS = {"Ad", "what's this?", "Ad · what's this?", "Sponsored"};
    /** Where the expanded ad's button goes when it has a picture. */
    public static final int BUTTON_BELOW = 0, BUTTON_PHOTO_PILL = 1, BUTTON_PHOTO_BAR = 2, BUTTON_PHOTO_ISLANDS = 3, BUTTON_NONE = 4;
    public static final String[] BUTTON_NAMES = {"Under the photo", "On the photo · pill", "On the photo · bar", "On the photo · islands", "No button"};

    private static final String DESIGN_KEY = "news_ads_design", LABEL_KEY = "news_ads_label", LABEL_BOLD_KEY = "news_ads_label_bold", LABEL_DOTS_KEY = "news_ads_label_dots", BUTTON_KEY = "news_ads_button";

    /** A server answer without posts_between: a gap for the ads after the first one. */
    private static final int DEFAULT_POSTS_BETWEEN = 10;

    private static long nextId = 1;

    /** One sponsored post (a TL_sponsoredMessage) and where the feed put it. */
    public static class Ad {
        /** The row's id in the list; local, as the ad's own id is its random_id bytes. */
        public final long id;
        public final TLGen_SponsoredMessage message;
        public final String name, text, button, url, sponsorInfo, additionalInfo;
        /** Choices under the expanded ad, two per row (a restaurant's menu); null for none. The server sends none. */
        public final String[] inline = null;

        /** The post (NewsActivity's readKey) the ad stands after; null until the feed places it. */
        public String afterKey;
        /** Reported or hidden: its row leaves the feed, its place still counts for the next ad's gap. */
        public boolean hidden;
        boolean viewed;

        Ad(TLGen_SponsoredMessage message) {
            this.id = nextId++;
            this.message = message;
            this.name = message.title != null ? message.title : "";
            this.text = message.message != null ? message.message : "";
            this.button = message.button_text != null ? message.button_text : "";
            this.url = message.url;
            this.sponsorInfo = message.sponsor_info;
            this.additionalInfo = message.additional_info;
        }

        /** The link for Sponsor Info: whole but without http(s)://, its host decoded from punycode. */
        public String displayUrl() {
            if (url == null) return "";
            String result = url;
            try {
                Uri uri = Uri.parse(url);
                if (uri.getHost() != null) result = Browser.replaceHostname(uri, Browser.IDN_toUnicode(uri.getHost()), null);
            } catch (Exception ignore) {}
            return result.replaceFirst("(?i)^https?://", "");
        }

        public String domain() {
            if (url == null) return "";
            String d = url.replaceFirst("^https?://", "");
            int slash = d.indexOf('/');
            return slash > 0 ? d.substring(0, slash) : d;
        }
    }

    /**
     * One tab's ads: feed.getSponsoredMessages with the tab's for_you, the ads still to place, the ones placed (in feed
     * order) and the spacing of the last answer. No ads (sponsoredMessagesEmpty) stops the requests until the feed is
     * opened again ({@link #newSession}).
     */
    public static class Queue {
        private final int account;
        private final boolean forYou;
        public final ArrayList<Ad> pending = new ArrayList<>();
        public final ArrayList<Ad> placed = new ArrayList<>();
        /** Posts before the first ad, and between the ads after it. */
        public int firstAfterPosts = 1, postsBetween = DEFAULT_POSTS_BETWEEN;
        private boolean loading, exhausted, spacingSet;
        private int requestId = -1;

        public Queue(int account, boolean forYou) {
            this.account = account;
            this.forYou = forYou;
        }

        public boolean isLoading() {
            return loading;
        }

        public Ad lastPlaced() {
            return placed.isEmpty() ? null : placed.get(placed.size() - 1);
        }

        /** Asks for more ads, unless some wait, a request runs or the server had none this session. */
        public void load(int classGuid, Runnable onLoaded) {
            if (loading || exhausted || !pending.isEmpty()) return;
            loading = true;
            TLMethod_feed_getSponsoredMessages req = new TLMethod_feed_getSponsoredMessages();
            req.for_you = forYou;
            ConnectionsManager connections = ConnectionsManager.getInstance(account);
            requestId = connections.sendRequestTyped(req, AndroidUtilities::runOnUIThread, (res, error) -> {
                requestId = -1;
                loading = false;
                if (!(res instanceof TLGen_messages_SponsoredMessages_sponsoredMessages) || res.messages.isEmpty()) {
                    // No ads (or an error): nothing more this session.
                    exhausted = true;
                    return;
                }
                MessagesController.getInstance(account).putUsers(res.users, false);
                MessagesController.getInstance(account).putChats(res.chats, false);
                int between = TLObject.hasFlag(res.flags, TLObject.FLAG_0) && res.posts_between > 0 ? res.posts_between : DEFAULT_POSTS_BETWEEN;
                postsBetween = between;
                // first_after_posts counts from the feed's top: the first answer's is the one that matters.
                if (!spacingSet) {
                    spacingSet = true;
                    firstAfterPosts = Math.max(1, TLObject.hasFlag(res.flags, TLObject.FLAG_3) ? res.first_after_posts : between);
                }
                for (TLGen_SponsoredMessage message : res.messages) {
                    if (message != null) pending.add(new Ad(message));
                }
                if (onLoaded != null) onLoaded.run();
            });
            if (classGuid != 0) connections.bindRequestToGuid(requestId, classGuid);
        }

        /** The feed opened again: the server is asked anew even if it had no ads. */
        public void newSession() {
            exhausted = false;
        }

        /** The feed was loaded anew from its top: the placed ads go with its old posts; the waiting ones stay. */
        public void clearPlacements() {
            placed.clear();
        }

        /** The posts of these keys left the feed: ads placed after them that no one has seen wait again, in their order. */
        public void unplace(HashSet<String> keys) {
            int at = 0;
            for (int i = 0; i < placed.size(); i++) {
                Ad ad = placed.get(i);
                if (!keys.contains(ad.afterKey)) continue;
                placed.remove(i--);
                ad.afterKey = null;
                if (!ad.viewed && !ad.hidden) pending.add(at++, ad);
            }
        }

        public void markViewed(Ad ad) {
            if (ad == null || ad.viewed) return;
            ad.viewed = true;
            TLMethod_messages_viewSponsoredMessage req = new TLMethod_messages_viewSponsoredMessage();
            req.random_id = ad.message.random_id;
            ConnectionsManager.getInstance(account).sendRequest(req, null);
        }

        public void markClicked(Ad ad, boolean media) {
            if (ad == null) return;
            TLMethod_messages_clickSponsoredMessage req = new TLMethod_messages_clickSponsoredMessage();
            req.random_id = ad.message.random_id;
            req.media = media;
            ConnectionsManager.getInstance(account).sendRequest(req, null);
        }
    }

    // MARK: settings

    public static int getDesign() {
        // The feed's ads wear Post only; Card and Banner stay in the code, out of the menu.
        return DESIGN_POST;
    }

    public static void setDesign(int design) {
        MessagesController.getGlobalMainSettings().edit().putInt(DESIGN_KEY, design).apply();
    }

    public static int getLabel() {
        if (!CONSTRUCTOR) return 0;
        return MessagesController.getGlobalMainSettings().getInt(LABEL_KEY, 0);
    }

    public static void setLabel(int label) {
        MessagesController.getGlobalMainSettings().edit().putInt(LABEL_KEY, label).apply();
    }

    public static boolean isLabelBold() {
        if (!CONSTRUCTOR) return false;
        return MessagesController.getGlobalMainSettings().getBoolean(LABEL_BOLD_KEY, false);
    }

    public static void setLabelBold(boolean bold) {
        MessagesController.getGlobalMainSettings().edit().putBoolean(LABEL_BOLD_KEY, bold).apply();
    }

    public static boolean hasLabelDots() {
        if (!CONSTRUCTOR) return true;
        return MessagesController.getGlobalMainSettings().getBoolean(LABEL_DOTS_KEY, true);
    }

    public static void setLabelDots(boolean dots) {
        MessagesController.getGlobalMainSettings().edit().putBoolean(LABEL_DOTS_KEY, dots).apply();
    }

    public static int getButton() {
        if (!CONSTRUCTOR) return BUTTON_NONE;
        return MessagesController.getGlobalMainSettings().getInt(BUTTON_KEY, BUTTON_NONE);
    }

    public static void setButton(int button) {
        MessagesController.getGlobalMainSettings().edit().putInt(BUTTON_KEY, button).apply();
    }

    // MARK: pictures

    /** The picture small and blurred: the frosted glass under a button laid on it. */
    public static Bitmap blurred(Bitmap source) {
        if (source == null || source.isRecycled()) return null;
        int w = Math.max(1, source.getWidth() / 12), h = Math.max(1, source.getHeight() / 12);
        Bitmap result = Bitmap.createScaledBitmap(source, w, h, true).copy(Bitmap.Config.ARGB_8888, true);
        Utilities.stackBlurBitmap(result, Math.max(3, Math.min(w, h) / 10));
        return result;
    }
}
