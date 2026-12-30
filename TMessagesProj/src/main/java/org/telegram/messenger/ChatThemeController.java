package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.text.TextUtils;
import android.util.LongSparseArray;

import androidx.annotation.Nullable;

import org.telegram.utils.wallpaper.WallpaperBitmapHolder;
import org.telegram.utils.wallpaper.WallpaperImageStore;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.ResultCallback;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.EmojiThemes;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.theme.ThemeKey;
import org.telegram.ui.ChatBackgroundDrawable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ChatThemeController extends BaseController {

    private final long reloadTimeoutMs = 2 * 60 * 60 * 1000;
    public static volatile DispatchQueue2 chatThemeQueue = new DispatchQueue2("chatThemeQueue");

    private final HashMap<Long, Bitmap> themeIdWallpaperThumbMap = new HashMap<>();
    private List<EmojiThemes> allChatThemes;
    private volatile long themesHash;
    private volatile long lastReloadTimeMs;

    private final Map<String, EmojiThemes> allChatGiftThemes = new HashMap<>();
    private final ThemeList giftsThemeList = new ThemeList();

    private static class ThemeList {
        private List<EmojiThemes> themes;
        private long hash;
        private String offset;
        private long lastReloadTimeMs;
        private boolean completed;
    }

    private ChatThemeController(int num) {
        super(num);
        init();
    }

    private void init() {
        SharedPreferences preferences = getSharedPreferences();
        themesHash = 0;
        lastReloadTimeMs = 0;
        final long userId = getUserConfig().getClientUserId();
        if (userId != 0 && preferences.getLong("userId", 0) != userId) {
            // the cache belongs to the account slot, not to the user: themes saved for another user carry
            // documents with that user's access hashes, which cannot be downloaded by this one
            preferences.edit().clear().apply();
        }
        try {
            themesHash = preferences.getLong("hash", 0);
            lastReloadTimeMs = preferences.getLong("lastReload", 0);
        } catch (Exception e) {
            FileLog.e(e);
        }

        allChatThemes = getAllChatThemesFromPrefs();
        getMessagesStorage().loadGiftChatTheme(themes -> {
            if (themes != null) {
                for (TLGen_ChatTheme_chatThemeUniqueGift theme: themes) {
                    EmojiThemes emojiThemes = new EmojiThemes(currentAccount, theme);
                    allChatGiftThemes.put(theme.gift.slug, emojiThemes);
                }
            }
        });

        preloadSticker("❌");
        if (!allChatThemes.isEmpty()) {
            for (EmojiThemes chatTheme : allChatThemes) {
               preloadSticker(chatTheme.getEmoticon());
            }
        }
    }

    public void putThemeIfNeeded(TLGen_ChatTheme theme) {
        if (theme instanceof TLGen_ChatTheme_chatThemeUniqueGift) {
            TLGen_ChatTheme_chatThemeUniqueGift giftTheme = (TLGen_ChatTheme_chatThemeUniqueGift) theme;
            if (!allChatGiftThemes.containsKey(giftTheme.gift.slug)) {
                EmojiThemes emojiThemes = new EmojiThemes(currentAccount, giftTheme);
                emojiThemes.initColors();
                allChatGiftThemes.put(giftTheme.gift.slug, emojiThemes);
                getMessagesStorage().putGiftChatTheme(theme);

            }
        }
    }

    private void preloadSticker(String emojicon) {
        ImageReceiver imageReceiver = new ImageReceiver();
        TLRPC.Document document = MediaDataController.getInstance(UserConfig.selectedAccount).getEmojiAnimatedSticker(emojicon);
        imageReceiver.setImage(ImageLocation.getForDocument(document), "50_50", null, null, null, 0);
        Emoji.preloadEmoji(emojicon);
    }

    public void requestAllChatThemes(final ResultCallback<List<EmojiThemes>> callback, boolean withDefault) {
        if (themesHash == 0 || lastReloadTimeMs == 0) {
            init();
        }

        boolean needReload = System.currentTimeMillis() - lastReloadTimeMs > reloadTimeoutMs;
        if (allChatThemes == null || allChatThemes.isEmpty() || needReload) {
            TLMethod_account_getChatThemes request = new TLMethod_account_getChatThemes();
            request.hash = themesHash;
            getConnectionsManager().sendRequestTyped(request, chatThemeQueue::postRunnable, (response, error) -> {
                boolean isError = false;
                final List<EmojiThemes> chatThemes;
                if (response instanceof TLGen_account_Themes_themes) {
                    TLGen_account_Themes_themes resp = (TLGen_account_Themes_themes) response;
                    themesHash = resp.hash;
                    lastReloadTimeMs = System.currentTimeMillis();

                    SharedPreferences.Editor editor = getSharedPreferences().edit();
                    editor.clear();
                    editor.putLong("userId", getUserConfig().getClientUserId());
                    editor.putLong("hash", themesHash);
                    editor.putLong("lastReload", lastReloadTimeMs);
                    editor.putInt("count", resp.themes.size());
                    chatThemes = new ArrayList<>(resp.themes.size());
                    for (int i = 0; i < resp.themes.size(); ++i) {
                        TLRPC.TL_theme tlChatTheme = resp.themes.get(i);
                        Emoji.preloadEmoji(tlChatTheme.emoticon);
                        SerializedData data = new SerializedData(tlChatTheme.getObjectSize());
                        tlChatTheme.serializeToStream(data);
                        editor.putString("theme_" + i, Utilities.bytesToHex(data.toByteArray()));
                        EmojiThemes chatTheme = new EmojiThemes(currentAccount, tlChatTheme, false);
                        chatTheme.preloadWallpaper();
                        chatThemes.add(chatTheme);
                    }
                    editor.apply();
                } else if (response instanceof TLGen_account_Themes_themesNotModified) {
                   // if (allChatThemes == null || allChatThemes.isEmpty()) {
                        chatThemes = getAllChatThemesFromPrefs();
//                    } else {
//                   //     return;
//                    }
                } else {
                    chatThemes = null;
                    isError = true;
                    AndroidUtilities.runOnUIThread(() -> callback.onError(error));
                }
                if (!isError) {
                    AndroidUtilities.runOnUIThread(() -> {
                        allChatThemes = new ArrayList<>(chatThemes);
                        callback.onComplete(getEmojiThemes((withDefault ? THEME_LIST_WITH_DEFAULT : 0) | THEME_LIST_WITH_EMOJI));
                    });
                }
            });
        }
        if (allChatThemes != null && !allChatThemes.isEmpty()) {
            callback.onComplete(getEmojiThemes((withDefault ? THEME_LIST_WITH_DEFAULT : 0) | THEME_LIST_WITH_EMOJI));
        }
    }

    public void loadNextChatThemes(ResultCallback<Void> callback) {
        requestNextChatThemes(callback);
    }

    private SharedPreferences getSharedPreferences() {
        return ApplicationLoader.applicationContext.getSharedPreferences("chatthemeconfig_" + currentAccount, Context.MODE_PRIVATE);
    }

    private SharedPreferences getEmojiSharedPreferences() {
        return ApplicationLoader.applicationContext.getSharedPreferences("chatthemeconfig_emoji", Context.MODE_PRIVATE);
    }

    private List<EmojiThemes> getAllChatThemesFromPrefs() {
        SharedPreferences preferences = getSharedPreferences();
        int count = preferences.getInt("count", 0);
        List<EmojiThemes> themes = new ArrayList<>(count);
        for (int i = 0; i < count; ++i) {
            String value = preferences.getString("theme_" + i, "");
            SerializedData serializedData = new SerializedData(Utilities.hexToBytes(value));
            try {
                TLRPC.TL_theme chatTheme = TLRPC.Theme.TLdeserialize(serializedData, serializedData.readInt32(true), true);
                if (chatTheme != null) {
                    themes.add(new EmojiThemes(currentAccount, chatTheme, false));
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        return themes;
    }

    public void requestChatTheme(final ThemeKey key, final ResultCallback<EmojiThemes> callback) {
        if (key == null || key.isEmpty()) {
            callback.onComplete(null);
            return;
        }

        if (!TextUtils.isEmpty(key.giftSlug)) {
            EmojiThemes theme = allChatGiftThemes.get(key.giftSlug);
            if (theme != null) {
                theme.initColors();
                callback.onComplete(theme);
            } else {
                callback.onComplete(null);
            }
            return;
        }

        requestAllChatThemes(new ResultCallback<List<EmojiThemes>>() {
            @Override
            public void onComplete(List<EmojiThemes> result) {
                for (EmojiThemes theme : result) {
                    if (key.equals(theme.getThemeKey())) {
                        theme.initColors();
                        callback.onComplete(theme);
                        return;
                    }
                }
                callback.onComplete(null);
            }
            @Override
            public void onError(TLRPC.TL_error error) {
                callback.onComplete(null);
            }
        }, false);
    }


    private static final ChatThemeController[] instances = new ChatThemeController[UserConfig.MAX_ACCOUNT_COUNT];

    public static ChatThemeController getInstance(int accountNum) {
        ChatThemeController local = instances[accountNum];
        if (local == null) {
            synchronized (ChatThemeController.class) {
                local = instances[accountNum];
                if (local == null) {
                    local = new ChatThemeController(accountNum);
                    instances[accountNum] = local;
                }
            }
        }
        return local;
    }


    private final LongSparseArray<ThemeKey> dialogEmoticonsMap = new LongSparseArray<>();

    public static boolean equals(TLGen_WallPaper wallPaper, TLGen_WallPaper oldWallpaper) {
        if (wallPaper == null && oldWallpaper == null) {
            return true;
        }
        if (wallPaper != null && oldWallpaper != null) {
            if (wallPaper.uploadingImage != null) {
                return TextUtils.equals(oldWallpaper.uploadingImage, wallPaper.uploadingImage);
            }
            return wallPaper.id == oldWallpaper.id && TextUtils.equals(ChatBackgroundDrawable.hash(wallPaper.settings), ChatBackgroundDrawable.hash(oldWallpaper.settings)) && TextUtils.equals(ChatThemeController.getWallpaperEmoticon(wallPaper), ChatThemeController.getWallpaperEmoticon(oldWallpaper));
        }
        return false;
    }

    public void setDialogTheme(final long dialogId, final @Nullable TLGen_ChatTheme theme, final boolean sendRequest) {
        final ThemeKey themeKey = ThemeKey.of(theme);
        setDialogTheme(dialogId, themeKey, theme, sendRequest);
    }

    public void setDialogTheme(final long dialogId, final @Nullable ThemeKey themeKey) {
        setDialogTheme(dialogId, themeKey, null, true);
    }

    private void setDialogTheme(final long dialogId, final @Nullable ThemeKey themeKey, final @Nullable TLGen_ChatTheme theme, final boolean sendRequest) {
        ThemeKey oldKey = dialogEmoticonsMap.get(dialogId);
        if (ThemeKey.equals(oldKey, themeKey)) {
            return;
        }

        if (themeKey == null) {
            dialogEmoticonsMap.delete(dialogId);
        } else {
            dialogEmoticonsMap.put(dialogId, themeKey);
        }

        setGiftThemeUser(themeKey != null ? themeKey.giftSlug: null, dialogId);

        if (dialogId >= 0) {
            TLGen_UserFull userFull = getMessagesController().getUserFull(dialogId);
            if (userFull != null) {
                if (themeKey == null || themeKey.isEmpty() || theme != null) {
                    userFull.theme = theme;
                    getMessagesStorage().updateUserInfo(userFull, true);
                }
            }
        } else {
            TLGen_ChatFull chatFull = getMessagesController().getChatFull(-dialogId);
            if (chatFull != null) {
                chatFull.theme_emoticon = themeKey != null ? themeKey.emoticon : null;
                getMessagesStorage().updateChatInfo(chatFull, true);
            }
        }

        getEmojiSharedPreferences().edit()
                .putString("chatTheme_" + currentAccount + "_" + dialogId, themeKey != null ? themeKey.toSavedString() : null)
                .apply();

        if (sendRequest) {
            TLMethod_messages_setChatTheme request = new TLMethod_messages_setChatTheme();
            request.theme = ThemeKey.toInputTheme(themeKey);
            request.peer = getMessagesController().getInputPeer(dialogId);
            getConnectionsManager().sendRequestTyped(request, null, (updates, error) -> {
                if (updates != null) {
                    getMessagesController().processUpdates(updates, false);
                }
            });
        }
    }

    public EmojiThemes getDialogTheme(long dialogId) {
        ThemeKey themeKey = dialogEmoticonsMap.get(dialogId);
        if (themeKey == null) {
            themeKey = ThemeKey.fromSavedString(getEmojiSharedPreferences().getString("chatTheme_" + currentAccount + "_" + dialogId, null));
            dialogEmoticonsMap.put(dialogId, themeKey);
        }
        return getTheme(themeKey);
    }

    public EmojiThemes getTheme(ThemeKey themeKey) {
        if (themeKey != null) {
            if (!TextUtils.isEmpty(themeKey.giftSlug)) {
                return allChatGiftThemes.get(themeKey.giftSlug);
            }
            for (EmojiThemes theme : allChatThemes) {
                if (themeKey.equals(theme.getThemeKey())) {
                    return theme;
                }
            }
        }
        return null;
    }

    public void saveChatWallpaper(long dialogId, TLGen_WallPaper wallPaper) {
        if (wallPaper != null) {
            if (wallPaper.document == null) {
                return;
            }
            SerializedData data = new SerializedData(wallPaper.getObjectSize());
            wallPaper.serializeToStream(data);
            String wallpaperString = Utilities.bytesToHex(data.toByteArray());

            getEmojiSharedPreferences().edit()
                    .putString("chatWallpaper_" + currentAccount + "_" + dialogId, wallpaperString)
                    .apply();
        } else {
            getEmojiSharedPreferences().edit()
                    .remove("chatWallpaper_" + currentAccount + "_" + dialogId)
                    .apply();
        }
    }

    public TLGen_WallPaper getDialogWallpaper(long dialogId) {
        if (dialogId >= 0) {
            TLGen_UserFull userFull = getMessagesController().getUserFull(dialogId);
            if (userFull != null) {
                return userFull.wallpaper;
            }
        } else {
            TLGen_ChatFull chatFull = getMessagesController().getChatFull(-dialogId);
            if (chatFull != null) {
                return chatFull.wallpaper;
            }
        }
        String wallpaperString = getEmojiSharedPreferences().getString("chatWallpaper_" + currentAccount + "_" + dialogId, null);
        if (wallpaperString != null) {
            SerializedData serializedData = new SerializedData(Utilities.hexToBytes(wallpaperString));
            try {
                return TLGen_WallPaper.TLdeserialize(serializedData, serializedData.readInt32(true), true);
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        return null;
    }

    public void preloadAllWallpaperImages(boolean isDark) {
        for (EmojiThemes chatTheme : allChatThemes) {
            long themeId = chatTheme.getThemeId(isDark ? 1 : 0);
            if (themeId == 0) {
                continue;
            }
            if (chatTheme.isWallpaperCached(isDark ? 1 : 0)) {
                continue;
            }
            chatTheme.loadWallpaper(isDark ? 1 : 0, null);
        }
    }

    public void preloadAllWallpaperThumbs(boolean isDark) {
        for (EmojiThemes chatTheme : allChatThemes) {
            long themeId = chatTheme.getThemeId(isDark ? 1 : 0);
            if (themeId == 0) {
                continue;
            }
            if (themeIdWallpaperThumbMap.containsKey(themeId)) {
                continue;
            }
            chatTheme.loadWallpaperThumb(isDark ? 1 : 0, result -> {
                if (result != null) {
                    themeIdWallpaperThumbMap.put(result.first, result.second);
                }
            });
        }
    }


    public void clearWallpaperThumbImages() {
        themeIdWallpaperThumbMap.clear();
    }

    public void saveWallpaperBitmap(WallpaperBitmapHolder wallpaper, long wallpaperId) {
        if (wallpaper.mode != WallpaperBitmapHolder.MODE_DEFAULT) {
            return;
        }
        final Bitmap bitmap = wallpaper.bitmap;
        chatThemeQueue.postRunnable(() -> WallpaperImageStore.save(WallpaperImageStore.photoName(wallpaperId), bitmap));
    }

    public void loadWallpaperBitmap(long wallpaperId, int mode, Utilities.Callback<WallpaperBitmapHolder> callback) {
        if (mode != WallpaperBitmapHolder.MODE_DEFAULT) {
            callback.run(null);
            return;
        }
        chatThemeQueue.postRunnable(() -> {
            final Bitmap bitmap = WallpaperImageStore.load(WallpaperImageStore.photoName(wallpaperId));
            AndroidUtilities.runOnUIThread(() -> callback.run(bitmap != null ? new WallpaperBitmapHolder(bitmap, WallpaperBitmapHolder.MODE_DEFAULT) : null));
        });
    }

    public Bitmap getWallpaperThumbBitmap(long themeId) {
        return themeIdWallpaperThumbMap.get(themeId);
    }

    public void clearCache() {
        themesHash = 0;
        lastReloadTimeMs = 0;
        getSharedPreferences().edit().clear().apply();
    }

    public void processUpdate(TLGen_Update_updatePeerWallpaper update) {
        if (update.peer instanceof TLGen_Peer_peerUser) {
            TLGen_UserFull userFull = getMessagesController().getUserFull(update.peer.user_id);
            if (userFull != null) {
                if (wallpaperEquals(userFull.wallpaper, update.wallpaper)) {
                    return;
                }
                final long dialogId = userFull.id;
                if (update.wallpaper != null) {
                    userFull.wallpaper_overridden = update.wallpaper_overridden;
                    userFull.wallpaper = update.wallpaper;
                    userFull.flags |= 16777216;
                } else {
                    userFull.wallpaper_overridden = false;
                    userFull.wallpaper = null;
                    userFull.flags &=~ 16777216;
                }
                getMessagesStorage().updateUserInfo(userFull, false);
                saveChatWallpaper(dialogId, userFull.wallpaper);
                AndroidUtilities.runOnUIThread(() -> {
                    NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.userInfoDidLoad, dialogId, userFull);
                });
            }
        } else {
            TLGen_ChatFull chatFull = getMessagesController().getChatFull(-DialogObject.getPeerDialogId(update.peer));
            if (chatFull != null) {
                if (wallpaperEquals(chatFull.wallpaper, update.wallpaper)) {
                    return;
                }
                final long dialogId = -chatFull.id;
                if (update.wallpaper != null) {
                    chatFull.wallpaper = update.wallpaper;
                    chatFull.flags2 |= 128;
                } else {
                    chatFull.wallpaper = null;
                    chatFull.flags2 &=~ 128;
                }
                getMessagesStorage().updateChatInfo(chatFull, false);
                saveChatWallpaper(dialogId, chatFull.wallpaper);
                AndroidUtilities.runOnUIThread(() -> {
                    NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.chatInfoDidLoad, chatFull, 0, false, false);
                });
            }
        }
    }

    public static boolean wallpaperEquals(TLGen_WallPaper a, TLGen_WallPaper b) {
        if (a == null && b == null) {
            return true;
        }
        if (a instanceof TLGen_WallPaper_wallPaper && b instanceof TLGen_WallPaper_wallPaper) {
            return a.id == b.id;
        }
        if (a instanceof TLGen_WallPaper_wallPaperNoFile && b instanceof TLGen_WallPaper_wallPaperNoFile) {
            if (a.settings != null && b.settings != null) {
                return TextUtils.equals(getWallpaperEmoticon(a), getWallpaperEmoticon(b));
            }
            return a.id == b.id;
        }
        return false;
    }

    public static String getWallpaperEmoticon(TLGen_WallPaper a) {
        if (a != null) {
            if (a.settings != null && !TextUtils.isEmpty(a.settings.emoticon)) {
                return a.settings.emoticon;
            }
            return "";
        }
        return null;
    }

    public static boolean isNotEmoticonWallpaper(TLGen_WallPaper a) {
        String emoticon = getWallpaperEmoticon(a);
        return emoticon != null && emoticon.length() == 0;
    }

    public void clearWallpaper(long dialogId, boolean notify) {
        clearWallpaper(dialogId, notify, false);
    }

    public void clearWallpaper(long dialogId, boolean notify, boolean onlyRevert) {
        TLMethod_messages_setChatWallPaper req = new TLMethod_messages_setChatWallPaper();
        if (dialogId >= 0) {
            TLGen_User user = MessagesController.getInstance(currentAccount).getUser(dialogId);
            req.peer = MessagesController.getInputPeer(user);
            req.revert = onlyRevert;
            if (!onlyRevert) {
                TLGen_UserFull userFull = getMessagesController().getUserFull(dialogId);
                if (userFull != null) {
                    userFull.wallpaper = null;
                    userFull.flags &= ~16777216;
                    getMessagesStorage().updateUserInfo(userFull, false);
                }
                saveChatWallpaper(dialogId, null);
                if (notify) {
                    NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.userInfoDidLoad, dialogId, userFull);
                }
            }
        } else {
            TLGen_Chat chat = MessagesController.getInstance(currentAccount).getChat(-dialogId);
            req.peer = MessagesController.getInputPeer(chat);
            TLGen_ChatFull chatFull = getMessagesController().getChatFull(-dialogId);
            if (chatFull != null) {
                chatFull.wallpaper = null;
                chatFull.flags2 &= ~128;
                getMessagesStorage().updateChatInfo(chatFull, false);
            }
            saveChatWallpaper(dialogId, null);
            if (notify) {
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.chatInfoDidLoad, chatFull, 0, false, false);
            }
        }

        getConnectionsManager().sendRequest(req, (response, error) -> {

        });
    }

    public int setWallpaperToPeer(long dialogId, String wallpaperLocalPath, Theme.OverrideWallpaperInfo wallpaperInfo, MessageObject serverWallpaper, Runnable callback) {
        TLMethod_messages_setChatWallPaper req = new TLMethod_messages_setChatWallPaper();
        if (dialogId >= 0) {
            TLGen_User user = MessagesController.getInstance(currentAccount).getUser(dialogId);
            req.peer = MessagesController.getInputPeer(user);
        } else {
            TLGen_Chat chat = MessagesController.getInstance(currentAccount).getChat(-dialogId);
            req.peer = MessagesController.getInputPeer(chat);
        }
        req.for_both = wallpaperInfo.forBoth;
        boolean applyOnRequest = true;
        if (serverWallpaper != null && serverWallpaper.messageOwner.action instanceof TLGen_MessageAction_messageActionSetChatWallPaper) {
            applyOnRequest = false;
            req.flags |= 2;
            req.id = serverWallpaper.getId();

            TLGen_UserFull userFull = null;
            TLGen_ChatFull chatFull = null;
            if (dialogId >= 0) {
                userFull = MessagesController.getInstance(currentAccount).getUserFull(dialogId);
            } else {
                chatFull = MessagesController.getInstance(currentAccount).getChatFull(-dialogId);
            }

            TLGen_MessageAction_messageActionSetChatWallPaper action = (TLGen_MessageAction_messageActionSetChatWallPaper) serverWallpaper.messageOwner.action;
            TLGen_WallPaper wallPaper = new TLGen_WallPaper_wallPaper();
            wallPaper.id = action.wallpaper.id;
            wallPaper.document = action.wallpaper.document;
            wallPaper.settings = new TLGen_WallPaperSettings_wallPaperSettings();
            wallPaper.settings.intensity = (int) (wallpaperInfo.intensity * 100);
            wallPaper.settings.motion = wallpaperInfo.isMotion;
            wallPaper.settings.blur = wallpaperInfo.isBlurred;
            wallPaper.settings.background_color = wallpaperInfo.color;
            wallPaper.settings.second_background_color = wallpaperInfo.gradientColor1;
            wallPaper.settings.third_background_color = wallpaperInfo.gradientColor2;
            wallPaper.settings.fourth_background_color = wallpaperInfo.gradientColor3;
            wallPaper.settings.rotation = wallpaperInfo.rotation;
            wallPaper.uploadingImage = wallpaperLocalPath;
            TLGen_WallPaper pastWallpaper = null;
            if (userFull != null) {
                pastWallpaper = userFull.wallpaper;
            } else if (chatFull != null) {
                pastWallpaper = chatFull.wallpaper;
            }
            if (pastWallpaper != null && pastWallpaper.uploadingImage != null && pastWallpaper.uploadingImage.equals(wallPaper.uploadingImage)) {
                wallPaper.stripedThumb = pastWallpaper.stripedThumb;
            }

            wallPaper.settings.flags |= 1;
            wallPaper.settings.flags |= 8;
            wallPaper.settings.flags |= 16;
            wallPaper.settings.flags |= 32;
            wallPaper.settings.flags |= 64;

            TLGen_WallPaper_wallPaper wallpaper = new TLGen_WallPaper_wallPaper();
            wallpaper.pattern = action.wallpaper.pattern;
            wallpaper.id = action.wallpaper.id;
            wallpaper.document = action.wallpaper.document;
            wallpaper.flags = action.wallpaper.flags;
            wallpaper.creator = action.wallpaper.creator;
            wallpaper.dark = action.wallpaper.dark;
            wallpaper.isDefault = action.wallpaper.isDefault;
            wallpaper.slug = action.wallpaper.slug;
            wallpaper.access_hash = action.wallpaper.access_hash;
            wallpaper.stripedThumb = action.wallpaper.stripedThumb;
            wallpaper.settings = wallPaper.settings;
            wallpaper.flags |= 4;
            if (userFull != null) {
                userFull.wallpaper = wallpaper;
                userFull.flags |= 16777216;
                getMessagesStorage().updateUserInfo(userFull, false);
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.userInfoDidLoad, dialogId, userFull);
            } else if (chatFull != null) {
                chatFull.wallpaper = wallpaper;
                chatFull.flags2 |= 128;
                getMessagesStorage().updateChatInfo(chatFull, false);
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.chatInfoDidLoad, chatFull, 0, false, false);
            }

            if (callback != null) {
                callback.run();
            }
        } else {
            req.flags |= 1;
            req.wallpaper = MessagesController.getInputWallpaper(wallpaperInfo);
        }
        req.flags |= 4;
        req.settings = MessagesController.getWallpaperSetting(wallpaperInfo);


        boolean finalApplyOnRequest = applyOnRequest;
        return ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (response instanceof TLGen_Updates) {
                TLGen_Updates res = (TLGen_Updates) response;
                TLGen_UserFull userFull = null;
                TLGen_ChatFull chatFull = null;
                if (dialogId >= 0) {
                    userFull = MessagesController.getInstance(currentAccount).getUserFull(dialogId);
                } else {
                    chatFull = MessagesController.getInstance(currentAccount).getChatFull(-dialogId);
                }
                TLGen_WallPaper pastWallpaper = null;
                if (userFull != null) {
                    pastWallpaper = userFull.wallpaper;
                } else if (chatFull != null) {
                    pastWallpaper = chatFull.wallpaper;
                }
                for (int i = 0; i < res.updates.size(); i++) {
                    if (res.updates.get(i) instanceof TLGen_Update_updateNewMessage) {
                        TLRPC.Message message = ((TLGen_Update_updateNewMessage) res.updates.get(i)).message;
                        if (message.action instanceof TLGen_MessageAction_messageActionSetChatWallPaper) {
                            if (finalApplyOnRequest) {
                                TLGen_MessageAction_messageActionSetChatWallPaper actionSetChatWallPaper = (TLGen_MessageAction_messageActionSetChatWallPaper) message.action;
                                actionSetChatWallPaper.wallpaper.uploadingImage = wallpaperLocalPath;
                                if (pastWallpaper != null && pastWallpaper.uploadingImage != null && pastWallpaper.uploadingImage.equals(actionSetChatWallPaper.wallpaper.uploadingImage)) {
                                    actionSetChatWallPaper.wallpaper.stripedThumb = pastWallpaper.stripedThumb;
                                }
                                if (userFull != null) {
                                    userFull.wallpaper = actionSetChatWallPaper.wallpaper;
                                    userFull.flags |= 16777216;
                                    saveChatWallpaper(dialogId, userFull.wallpaper);
                                    getMessagesStorage().updateUserInfo(userFull, false);
                                    NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.userInfoDidLoad, dialogId, userFull);
                                } else if (chatFull != null) {
                                    chatFull.wallpaper = actionSetChatWallPaper.wallpaper;
                                    chatFull.flags2 |= 128;
                                    saveChatWallpaper(dialogId, chatFull.wallpaper);
                                    getMessagesStorage().updateChatInfo(chatFull, false);
                                    NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.chatInfoDidLoad, chatFull, 0, false, false);
                                }
                            }
                            break;
                        }
                    }
                }
                MessagesController.getInstance(currentAccount).processUpdateArray(res.updates, res.users, res.chats, false, res.date);
                if (callback != null) {
                    callback.run();
                }
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.wallpaperSettedToUser);
            }
        }));
    }

    private final Map<Long, String> usedGiftThemesByUsers = new HashMap<>();
    private final Map<String, Long> usedGiftThemesBySlug = new HashMap<>();

    private void setGiftThemeUser(String slug, long dialogId) {
        if (TextUtils.isEmpty(slug)) {
            String oldSlug = usedGiftThemesByUsers.remove(dialogId);
            if (oldSlug != null) {
                usedGiftThemesBySlug.remove(oldSlug);
            }
            return;
        }

        if (dialogId == 0) {
            Long oldDialog = usedGiftThemesBySlug.remove(slug);
            if (oldDialog != null) {
                usedGiftThemesByUsers.remove(oldDialog);
            }
            return;
        }

        String oldSlug = usedGiftThemesByUsers.put(dialogId, slug);
        Long oldDialog = usedGiftThemesBySlug.put(slug, dialogId);

        if (oldSlug != null && !TextUtils.equals(slug, oldSlug)) {
            usedGiftThemesBySlug.remove(oldSlug);
        }
        if (oldDialog != null && oldDialog != dialogId) {
            usedGiftThemesByUsers.remove(oldDialog);
        }
    }

    public long getGiftThemeUser(String slug) {
        Long did = usedGiftThemesBySlug.get(slug);
        if (did != null) {
            return did;
        }
        return 0;
    }





    public static final int THEME_LIST_WITH_DEFAULT = 1;
    public static final int THEME_LIST_WITH_EMOJI = 1 << 1;
    public static final int THEME_LIST_WITH_GIFTS = 1 << 2;

    public List<EmojiThemes> getEmojiThemes(int flags) {
        final boolean withDefault = TLObject.hasFlag(flags, THEME_LIST_WITH_DEFAULT);
        final boolean withEmoji = TLObject.hasFlag(flags, THEME_LIST_WITH_EMOJI);
        final boolean withGifts = TLObject.hasFlag(flags, THEME_LIST_WITH_GIFTS);

        final List<EmojiThemes> result = new ArrayList<>();
        if (withGifts && giftsThemeList.themes != null) {
            result.addAll(giftsThemeList.themes);
        }

        if (withEmoji && allChatThemes != null) {
            result.addAll(allChatThemes);
        }

        if (withDefault && (result.isEmpty() || !result.get(0).showAsDefaultStub)) {
            result.add(0, EmojiThemes.createChatThemesDefault(currentAccount));
        }

        for (EmojiThemes theme : result) {
            theme.initColors();
        }
        return result;
    }

    public boolean isAllThemesFullyLoaded() {
        return isGiftThemesFullyLoaded() && allChatThemes != null && !allChatThemes.isEmpty();
    }

    public boolean isGiftThemesFullyLoaded() {
        return giftsThemeList.completed;
    }

    private void requestNextChatThemes(ResultCallback<Void> callback) {
        if (giftsThemeList.hash == 0 || giftsThemeList.lastReloadTimeMs == 0) {
            // init();
        }

        final boolean needReload = System.currentTimeMillis() - giftsThemeList.lastReloadTimeMs > reloadTimeoutMs;

        if (giftsThemeList.themes == null || !giftsThemeList.completed || needReload) {
            final TLMethod_account_getUniqueGiftChatThemes req = new TLMethod_account_getUniqueGiftChatThemes();
            req.offset = giftsThemeList.offset;
            req.hash = giftsThemeList.hash;
            req.limit = 50;

            getConnectionsManager().sendRequestTyped(req, chatThemeQueue::postRunnable, (response, error) -> {
                if (error != null) {
                    AndroidUtilities.runOnUIThread(() -> {
                        callback.onError(error);
                    });
                    return;
                }

                final List<TLGen_ChatTheme_chatThemeUniqueGift> themes = new ArrayList<>();
                if (response instanceof TLGen_account_ChatThemes_chatThemes) {
                    final TLGen_account_ChatThemes_chatThemes t = (TLGen_account_ChatThemes_chatThemes) response;

                    getMessagesStorage().putGiftChatThemes(t.themes);
                    getMessagesStorage().putUsersAndChats(t.users, t.chats, true, true);
                    getMessagesController().putUsers(t.users, false);
                    getMessagesController().putChats(t.chats, false);

                    for (TLGen_ChatTheme theme: t.themes) {
                        if (theme instanceof TLGen_ChatTheme_chatThemeUniqueGift) {
                            themes.add((TLGen_ChatTheme_chatThemeUniqueGift) theme);
                        }
                    }

                    final List<EmojiThemes> chatThemes = new ArrayList<>(themes.size());
                    for (int i = 0; i < themes.size(); ++i) {
                        TLGen_ChatTheme_chatThemeUniqueGift tlChatTheme = themes.get(i);
                        EmojiThemes chatTheme = new EmojiThemes(currentAccount, tlChatTheme);
                        chatTheme.preloadWallpaper();
                        chatThemes.add(chatTheme);
                    }

                    // todo save themes

                    AndroidUtilities.runOnUIThread(() -> {
                        giftsThemeList.offset = t.next_offset;
                        giftsThemeList.hash = t.hash;
                        giftsThemeList.lastReloadTimeMs = System.currentTimeMillis();
                        if (giftsThemeList.themes == null) {
                            giftsThemeList.themes = new ArrayList<>(chatThemes);
                        } else {
                            giftsThemeList.themes.addAll(chatThemes);
                        }
                        if (TextUtils.isEmpty(t.next_offset)) {
                            giftsThemeList.completed = true;
                        }

                        for (EmojiThemes emojiTheme: chatThemes) {
                            allChatGiftThemes.put(emojiTheme.getEmoticonOrSlug(), emojiTheme);
                        }
                        for (TLGen_ChatTheme_chatThemeUniqueGift theme: themes) {
                            long busyByDialogId = DialogObject.getPeerDialogId(theme.gift.theme_peer);
                            setGiftThemeUser(theme.gift.slug, busyByDialogId);
                        }

                        callback.onComplete(null);
                    });
                } else if (response instanceof TLGen_account_ChatThemes_chatThemesNotModified) {
                    AndroidUtilities.runOnUIThread(() -> {
                        giftsThemeList.lastReloadTimeMs = System.currentTimeMillis();
                        giftsThemeList.completed = true;
                        callback.onComplete(null);
                    });
                }
            });
        }
    }
}
