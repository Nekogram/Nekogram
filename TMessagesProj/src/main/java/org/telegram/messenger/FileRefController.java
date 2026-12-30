package org.telegram.messenger;

import android.os.SystemClock;
import android.util.Pair;

import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.TLMethod;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;
import org.telegram.tgnet.tl.TL_stories;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Stories.StoriesController;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;

public class FileRefController extends BaseController {

    private static class Requester {
        private TLGen_InputFileLocation location;
        private Object[] args;
        private String locationKey;
        private boolean completed;
    }

    private static class CachedResult {
        private TLObject response;
        private long firstQueryTime;
    }

    private static class Waiter {

        private String locationKey;
        private String parentKey;

        public Waiter(String loc, String parent) {
            locationKey = loc;
            parentKey = parent;
        }
    }

    private HashMap<String, ArrayList<Requester>> locationRequester = new HashMap<>();
    private HashMap<String, ArrayList<Requester>> parentRequester = new HashMap<>();
    private HashMap<String, CachedResult> responseCache = new HashMap<>();
    private HashMap<TLObject, Object[]> multiMediaCache = new HashMap<>();

    private long lastCleanupTime = SystemClock.elapsedRealtime();

    private ArrayList<Waiter> wallpaperWaiters = new ArrayList<>();
    private ArrayList<Waiter> savedGifsWaiters = new ArrayList<>();
    private ArrayList<Waiter> recentStickersWaiter = new ArrayList<>();
    private ArrayList<Waiter> favStickersWaiter = new ArrayList<>();

    private static volatile FileRefController[] Instance = new FileRefController[UserConfig.MAX_ACCOUNT_COUNT];

    public static FileRefController getInstance(int num) {
        FileRefController localInstance = Instance[num];
        if (localInstance == null) {
            synchronized (FileRefController.class) {
                localInstance = Instance[num];
                if (localInstance == null) {
                    Instance[num] = localInstance = new FileRefController(num);
                }
            }
        }
        return localInstance;
    }

    public FileRefController(int instance) {
        super(instance);
    }

    public static String getKeyForParentObject(Object parentObject) {
        if (parentObject instanceof StoriesController.BotPreview) {
            StoriesController.BotPreview storyItem = (StoriesController.BotPreview) parentObject;
            if (storyItem.list == null) {
                FileLog.d("failed request reference can't find list in botpreview");
                return null;
            }
            if (storyItem.media.document != null) {
                return "botstory_doc_" + storyItem.media.document.id;
            } else if (storyItem.media.photo != null) {
                return "botstory_photo_" + storyItem.media.photo.id;
            } else {
                return "botstory_" + storyItem.id;
            }
        } else if (parentObject instanceof TL_stories.StoryItem) {
            TL_stories.StoryItem storyItem = (TL_stories.StoryItem) parentObject;
            if (storyItem.dialogId == 0) {
                FileLog.d("failed request reference can't find dialogId");
                return null;
            }
            return "story_" + storyItem.dialogId + "_" + storyItem.id;
        } else if (parentObject instanceof TLRPC.TL_help_premiumPromo) {
            return "premium_promo";
        } else if (parentObject instanceof TLGen_AvailableReaction) {
            return "available_reaction_" + ((TLGen_AvailableReaction) parentObject).reaction;
        } else if (parentObject instanceof TLGen_BotInfo) {
            TLGen_BotInfo botInfo = (TLGen_BotInfo) parentObject;
            return "bot_info_" + botInfo.user_id;
        } else if (parentObject instanceof TLGen_AttachMenuBot_attachMenuBot) {
            TLGen_AttachMenuBot bot = (TLGen_AttachMenuBot) parentObject;
            long botId = bot.bot_id;
            return "attach_menu_bot_" + botId;
        } else if (parentObject instanceof MessageObject) {
            MessageObject messageObject = (MessageObject) parentObject;
            long channelId = messageObject.getChannelId();
            if (messageObject.type == MessageObject.TYPE_PAID_MEDIA && messageObject.messageOwner != null && messageObject.messageOwner.fwd_from != null && messageObject.messageOwner.fwd_from.from_id != null) {
                channelId = DialogObject.getPeerDialogId(messageObject.messageOwner.fwd_from.from_id);
            }
            return "message" + messageObject.getRealId() + "_" + channelId + "_" + messageObject.scheduled + "_" + messageObject.getQuickReplyId();
        } else if (parentObject instanceof TLRPC.Message) {
            TLRPC.Message message = (TLRPC.Message) parentObject;
            long channelId = message.peer_id != null ? message.peer_id.channel_id : 0;
            return "message" + message.id + "_" + channelId + "_" + message.from_scheduled;
        } else if (parentObject instanceof TLGen_WebPage) {
            TLGen_WebPage webPage = (TLGen_WebPage) parentObject;
            return "webpage" + webPage.id;
        } else if (parentObject instanceof TLGen_User) {
            TLGen_User user = (TLGen_User) parentObject;
            return "user" + user.id;
        } else if (parentObject instanceof TLGen_Chat) {
            TLGen_Chat chat = (TLGen_Chat) parentObject;
            return "chat" + chat.id;
        } else if (parentObject instanceof String) {
            String string = (String) parentObject;
            return "str" + string;
        } else if (parentObject instanceof TLRPC.TL_messages_stickerSet) {
            TLRPC.TL_messages_stickerSet stickerSet = (TLRPC.TL_messages_stickerSet) parentObject;
            return "set" + stickerSet.set.id;
        } else if (parentObject instanceof TLGen_StickerSetCovered) {
            TLGen_StickerSetCovered stickerSet = (TLGen_StickerSetCovered) parentObject;
            return "set" + stickerSet.set.id;
        } else if (parentObject instanceof TLGen_InputStickerSet) {
            TLGen_InputStickerSet inputStickerSet = (TLGen_InputStickerSet) parentObject;
            return "set" + inputStickerSet.id;
        } else if (parentObject instanceof TLGen_WallPaper_wallPaper) {
            TLGen_WallPaper_wallPaper wallPaper = (TLGen_WallPaper_wallPaper) parentObject;
            return "wallpaper" + wallPaper.id;
        } else if (parentObject instanceof TLRPC.TL_theme) {
            TLRPC.TL_theme theme = (TLRPC.TL_theme) parentObject;
            return "theme" + theme.id;
        }
        return parentObject != null ? "" + parentObject : null;
    }

    public Pair<TLGen_InputFileLocation, String> getLocationAndKey(Object parentObject, Object... args) {
        if (args[0] instanceof TLMethod_messages_sendMultiMedia) {
            return null;
        } else if (args[0] instanceof TLRPC.TL_messages_sendMedia && ((TLRPC.TL_messages_sendMedia) args[0]).media instanceof TLRPC.TL_inputMediaPaidMedia && parentObject instanceof ArrayList) {
            return null;
        } else if (args[0] instanceof TLRPC.TL_messages_sendMedia && ((TLRPC.TL_messages_sendMedia) args[0]).media instanceof TLRPC.TL_inputMediaPoll && parentObject instanceof ArrayList) {
            return null;
        } else if (args[0] instanceof TLMethod_ephemeral_sendMessage && ((TLMethod_ephemeral_sendMessage) args[0]).media instanceof TLRPC.TL_inputMediaPaidMedia && parentObject instanceof ArrayList) {
            return null;
        } else if (args[0] instanceof TLMethod_ephemeral_sendMessage && ((TLMethod_ephemeral_sendMessage) args[0]).media instanceof TLRPC.TL_inputMediaPoll && parentObject instanceof ArrayList) {
            return null;
        }
        if (args[0] instanceof StoriesController.BotPreview) {
            StoriesController.BotPreview storyItem = (StoriesController.BotPreview) args[0];
            if (storyItem.media.document != null) {
                final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputDocumentFileLocation();
                location.id = storyItem.media.document.id;
                return new Pair<>(location, "botstory_doc_" + storyItem.media.document.id);
            } else if (storyItem.media.photo != null) {
                final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputPhotoFileLocation();
                location.id = storyItem.media.photo.id;
                return new Pair<>(location, "botstory_photo_" + storyItem.media.photo.id);
            } else {
                final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputDocumentFileLocation();
                return new Pair<>(location, "botstory_" + storyItem.id);
            }
        } else if (args[0] instanceof TL_stories.TL_storyItem) {
            TL_stories.TL_storyItem storyItem = (TL_stories.TL_storyItem) args[0];
            final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputDocumentFileLocation();
            location.id = storyItem.media.document.id;
            return new Pair<>(location, "story_" + storyItem.id);
        } else if (args[0] instanceof TLGen_InputSingleMedia) {
            TLGen_InputSingleMedia req = (TLGen_InputSingleMedia) args[0];
            if (req.media instanceof TLRPC.TL_inputMediaDocument) {
                TLRPC.TL_inputMediaDocument mediaDocument = (TLRPC.TL_inputMediaDocument) req.media;
                final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputDocumentFileLocation();
                location.id = mediaDocument.id.id;
                return new Pair<>(location, "file_" + mediaDocument.id.id);
            } else if (req.media instanceof TLRPC.TL_inputMediaPhoto) {
                TLRPC.TL_inputMediaPhoto mediaPhoto = (TLRPC.TL_inputMediaPhoto) req.media;
                final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputPhotoFileLocation();
                location.id = mediaPhoto.id.id;
                return new Pair<>(location, "photo_" + mediaPhoto.id.id);
            }
        } else if (args[0] instanceof TLRPC.TL_inputMediaDocument) {
            TLRPC.TL_inputMediaDocument mediaDocument = (TLRPC.TL_inputMediaDocument) args[0];
            final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputDocumentFileLocation();
            location.id = mediaDocument.id.id;
            return new Pair<>(location, "file_" + mediaDocument.id.id);
        } else if (args[0] instanceof TLRPC.TL_inputMediaPhoto) {
            TLRPC.TL_inputMediaPhoto mediaPhoto = (TLRPC.TL_inputMediaPhoto) args[0];
            final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputPhotoFileLocation();
            location.id = mediaPhoto.id.id;
            return new Pair<>(location, "photo_" + mediaPhoto.id.id);
        } else if (args[0] instanceof TLRPC.TL_messages_sendMedia) {
            TLRPC.TL_messages_sendMedia req = (TLRPC.TL_messages_sendMedia) args[0];
            if (req.media instanceof TLRPC.TL_inputMediaDocument) {
                TLRPC.TL_inputMediaDocument mediaDocument = (TLRPC.TL_inputMediaDocument) req.media;
                final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputDocumentFileLocation();
                location.id = mediaDocument.id.id;
                return new Pair<>(location, "file_" + mediaDocument.id.id);
            } else if (req.media instanceof TLRPC.TL_inputMediaPhoto) {
                TLRPC.TL_inputMediaPhoto mediaPhoto = (TLRPC.TL_inputMediaPhoto) req.media;
                final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputPhotoFileLocation();
                location.id = mediaPhoto.id.id;
                return new Pair<>(location, "photo_" + mediaPhoto.id.id);
            } else if (req.media instanceof TLRPC.TL_inputMediaPaidMedia) {
                TLRPC.TL_inputMediaPaidMedia paidMedia = (TLRPC.TL_inputMediaPaidMedia) req.media;
                if (parentObject instanceof ArrayList) {
                    /* processed earlier */
                } else if (paidMedia.extended_media.size() == 1) {
                    TLRPC.InputMedia inputMedia = paidMedia.extended_media.get(0);
                    if (inputMedia instanceof TLRPC.TL_inputMediaDocument) {
                        TLRPC.TL_inputMediaDocument mediaDocument = (TLRPC.TL_inputMediaDocument) inputMedia;
                        final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputDocumentFileLocation();
                        location.id = mediaDocument.id.id;
                        return new Pair<>(location, "file_" + mediaDocument.id.id);
                    } else if (inputMedia instanceof TLRPC.TL_inputMediaPhoto) {
                        TLRPC.TL_inputMediaPhoto mediaPhoto = (TLRPC.TL_inputMediaPhoto) inputMedia;
                        final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputPhotoFileLocation();
                        location.id = mediaPhoto.id.id;
                        return new Pair<>(location, "photo_" + mediaPhoto.id.id);
                    }
                }
            }
        } else if (args[0] instanceof TLMethod_ephemeral_sendMessage) {
            TLMethod_ephemeral_sendMessage req = (TLMethod_ephemeral_sendMessage) args[0];
            if (req.media instanceof TLRPC.TL_inputMediaDocument) {
                TLRPC.TL_inputMediaDocument mediaDocument = (TLRPC.TL_inputMediaDocument) req.media;
                final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputDocumentFileLocation();
                location.id = mediaDocument.id.id;
                return new Pair<>(location, "file_" + mediaDocument.id.id);
            } else if (req.media instanceof TLRPC.TL_inputMediaPhoto) {
                TLRPC.TL_inputMediaPhoto mediaPhoto = (TLRPC.TL_inputMediaPhoto) req.media;
                final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputPhotoFileLocation();
                location.id = mediaPhoto.id.id;
                return new Pair<>(location, "photo_" + mediaPhoto.id.id);
            } else if (req.media instanceof TLRPC.TL_inputMediaPaidMedia) {
                TLRPC.TL_inputMediaPaidMedia paidMedia = (TLRPC.TL_inputMediaPaidMedia) req.media;
                if (parentObject instanceof ArrayList) {
                    /* processed earlier */
                } else if (paidMedia.extended_media.size() == 1) {
                    TLRPC.InputMedia inputMedia = paidMedia.extended_media.get(0);
                    if (inputMedia instanceof TLRPC.TL_inputMediaDocument) {
                        TLRPC.TL_inputMediaDocument mediaDocument = (TLRPC.TL_inputMediaDocument) inputMedia;
                        final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputDocumentFileLocation();
                        location.id = mediaDocument.id.id;
                        return new Pair<>(location, "file_" + mediaDocument.id.id);
                    } else if (inputMedia instanceof TLRPC.TL_inputMediaPhoto) {
                        TLRPC.TL_inputMediaPhoto mediaPhoto = (TLRPC.TL_inputMediaPhoto) inputMedia;
                        final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputPhotoFileLocation();
                        location.id = mediaPhoto.id.id;
                        return new Pair<>(location, "photo_" + mediaPhoto.id.id);
                    }
                }
            }
        } else if (args[0] instanceof TLMethod_messages_editMessage) {
            TLMethod_messages_editMessage req = (TLMethod_messages_editMessage) args[0];
            if (req.media instanceof TLRPC.TL_inputMediaDocument) {
                TLRPC.TL_inputMediaDocument mediaDocument = (TLRPC.TL_inputMediaDocument) req.media;
                final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputDocumentFileLocation();
                location.id = mediaDocument.id.id;
                return new Pair<>(location, "file_" + mediaDocument.id.id);
            } else if (req.media instanceof TLRPC.TL_inputMediaPhoto) {
                TLRPC.TL_inputMediaPhoto mediaPhoto = (TLRPC.TL_inputMediaPhoto) req.media;
                final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputPhotoFileLocation();
                location.id = mediaPhoto.id.id;
                return new Pair<>(location, "photo_" + mediaPhoto.id.id);
            }
        } else if (args[0] instanceof TLGen_InputPhoto) {
            TLGen_InputPhoto photo = (TLGen_InputPhoto) args[0];
            final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputPhotoFileLocation();
            location.id = photo.id;
            return new Pair<>(location, "photo_" + photo.id);
        } else if (args[0] instanceof TLGen_InputDocument) {
            TLGen_InputDocument document = (TLGen_InputDocument) args[0];
            final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputDocumentFileLocation();
            location.id = document.id;
            return new Pair<>(location, "file_" + document.id);
        } else if (args[0] instanceof TLMethod_messages_addPollAnswer) {
            TLMethod_messages_addPollAnswer req = (TLMethod_messages_addPollAnswer) args[0];
            if (req.answer.input_media instanceof TLRPC.TL_inputMediaDocument) {
                TLRPC.TL_inputMediaDocument mediaDocument = (TLRPC.TL_inputMediaDocument) req.answer.input_media;
                final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputDocumentFileLocation();
                location.id = mediaDocument.id.id;
                return new Pair<>(location, "file_" + mediaDocument.id.id);
            } else if (req.answer.input_media instanceof TLRPC.TL_inputMediaPhoto) {
                TLRPC.TL_inputMediaPhoto mediaPhoto = (TLRPC.TL_inputMediaPhoto) req.answer.input_media;
                final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputPhotoFileLocation();
                location.id = mediaPhoto.id.id;
                return new Pair<>(location, "photo_" + mediaPhoto.id.id);
            }
        } else if (args[0] instanceof TLMethod_messages_saveGif) {
            TLMethod_messages_saveGif req = (TLMethod_messages_saveGif) args[0];
            final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputDocumentFileLocation();
            location.id = req.id.id;
            return new Pair<>(location, "file_" + req.id.id);
        } else if (args[0] instanceof TLMethod_messages_saveRecentSticker) {
            TLMethod_messages_saveRecentSticker req = (TLMethod_messages_saveRecentSticker) args[0];
            final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputDocumentFileLocation();
            location.id = req.id.id;
            return new Pair<>(location, "file_" + req.id.id);
        } else if (args[0] instanceof TLMethod_stickers_addStickerToSet) {
            TLMethod_stickers_addStickerToSet req = (TLMethod_stickers_addStickerToSet) args[0];
            final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputDocumentFileLocation();
            location.id = req.sticker.document.id;
            return new Pair<>(location, "file_" + req.sticker.document.id);
        } else if (args[0] instanceof TLMethod_messages_faveSticker) {
            TLMethod_messages_faveSticker req = (TLMethod_messages_faveSticker) args[0];
            final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputDocumentFileLocation();
            location.id = req.id.id;
            return new Pair<>(location, "file_" + req.id.id);
        } else if (args[0] instanceof TLMethod_messages_getAttachedStickers) {
            TLMethod_messages_getAttachedStickers req = (TLMethod_messages_getAttachedStickers) args[0];
            if (req.media instanceof TLGen_InputStickeredMedia_inputStickeredMediaDocument) {
                TLGen_InputStickeredMedia_inputStickeredMediaDocument mediaDocument = (TLGen_InputStickeredMedia_inputStickeredMediaDocument) req.media;
                final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputDocumentFileLocation();
                location.id = mediaDocument.id.id;
                return new Pair<>(location, "file_" + mediaDocument.id.id);
            } else if (req.media instanceof TLGen_InputStickeredMedia_inputStickeredMediaPhoto) {
                TLGen_InputStickeredMedia_inputStickeredMediaPhoto mediaPhoto = (TLGen_InputStickeredMedia_inputStickeredMediaPhoto) req.media;
                final TLGen_InputFileLocation location = new TLGen_InputFileLocation_inputPhotoFileLocation();
                location.id = mediaPhoto.id.id;
                return new Pair<>(location, "photo_" + mediaPhoto.id.id);
            }
        } else if (args[0] instanceof TLGen_InputFileLocation_inputFileLocation) {
            final TLGen_InputFileLocation location = (TLGen_InputFileLocation_inputFileLocation) args[0];
            return new Pair<>(location, "loc_" + location.local_id + "_" + location.volume_id);
        } else if (args[0] instanceof TLGen_InputFileLocation_inputDocumentFileLocation) {
            final TLGen_InputFileLocation location = (TLGen_InputFileLocation_inputDocumentFileLocation) args[0];
            return new Pair<>(location, "file_" + location.id);
        } else if (args[0] instanceof TLGen_InputFileLocation_inputPhotoFileLocation) {
            final TLGen_InputFileLocation location = (TLGen_InputFileLocation_inputPhotoFileLocation) args[0];
            return new Pair<>(location, "photo_" + location.id);
        } else if (args[0] instanceof TLGen_InputFileLocation_inputPeerPhotoFileLocation) {
            final TLGen_InputFileLocation location = (TLGen_InputFileLocation_inputPeerPhotoFileLocation) args[0];
            return new Pair<>(location, "avatar_" + location.id);
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    public void requestReference(Object parentObject, Object... args) {
        if (BuildVars.LOGS_ENABLED) {
            FileLog.d("start loading request reference parent " + getObjectString(parentObject) + " args = " + args[0]);
        }
        if (args[0] instanceof TLMethod_messages_sendMultiMedia) {
            TLMethod_messages_sendMultiMedia req = (TLMethod_messages_sendMultiMedia) args[0];
            ArrayList<Object> parentObjects = (ArrayList<Object>) parentObject;
            multiMediaCache.put(req, args);
            for (int a = 0, size = req.multi_media.size(); a < size; a++) {
                TLGen_InputSingleMedia media = req.multi_media.get(a);
                parentObject = parentObjects.get(a);
                if (parentObject == null) {
                    continue;
                }
                requestReference(parentObject, media, req);
            }
            return;
        } else if (args[0] instanceof TLRPC.TL_messages_sendMedia && ((TLRPC.TL_messages_sendMedia) args[0]).media instanceof TLRPC.TL_inputMediaPaidMedia && parentObject instanceof ArrayList) {
            TLRPC.TL_messages_sendMedia req = (TLRPC.TL_messages_sendMedia) args[0];
            TLRPC.TL_inputMediaPaidMedia paidMedia = (TLRPC.TL_inputMediaPaidMedia) req.media;
            ArrayList<Object> parentObjects = (ArrayList<Object>) parentObject;
            multiMediaCache.put(req, args);
            for (int a = 0, size = paidMedia.extended_media.size(); a < size; a++) {
                TLRPC.InputMedia media = paidMedia.extended_media.get(a);
                parentObject = parentObjects.get(a);
                if (parentObject == null) {
                    continue;
                }
                requestReference(parentObject, media, req);
            }
            return;
        } else if (args[0] instanceof TLMethod_ephemeral_sendMessage && ((TLMethod_ephemeral_sendMessage) args[0]).media instanceof TLRPC.TL_inputMediaPaidMedia && parentObject instanceof ArrayList) {
            TLMethod_ephemeral_sendMessage req = (TLMethod_ephemeral_sendMessage) args[0];
            TLRPC.TL_inputMediaPaidMedia paidMedia = (TLRPC.TL_inputMediaPaidMedia) req.media;
            ArrayList<Object> parentObjects = (ArrayList<Object>) parentObject;
            multiMediaCache.put(req, args);
            for (int a = 0, size = paidMedia.extended_media.size(); a < size; a++) {
                TLRPC.InputMedia media = paidMedia.extended_media.get(a);
                parentObject = parentObjects.get(a);
                if (parentObject == null) {
                    continue;
                }
                requestReference(parentObject, media, req);
            }
            return;
        }
        Pair<TLGen_InputFileLocation, String> locationAndKey = getLocationAndKey(parentObject, args);
        if (locationAndKey == null) {
            sendErrorToObject(args, 0);
            return;
        }
        TLGen_InputFileLocation location = locationAndKey.first;
        String locationKey = locationAndKey.second;

        if (parentObject instanceof MessageObject) {
            MessageObject messageObject = (MessageObject) parentObject;
            if (messageObject.getRealId() < 0 && messageObject.messageOwner != null && messageObject.messageOwner.media != null && messageObject.messageOwner.media.webpage != null) {
                parentObject = messageObject.messageOwner.media.webpage;
            }
        }
        String parentKey = getKeyForParentObject(parentObject);

        if (parentKey == null) {
            sendErrorToObject(args, 0);
            return;
        }

        Requester requester = new Requester();
        requester.args = args;
        requester.location = location;
        requester.locationKey = locationKey;

        int added = 0;
        ArrayList<Requester> arrayList = locationRequester.get(locationKey);
        if (arrayList == null) {
            arrayList = new ArrayList<>();
            locationRequester.put(locationKey, arrayList);
            added++;
        }
        arrayList.add(requester);

        arrayList = parentRequester.get(parentKey);
        if (arrayList == null) {
            arrayList = new ArrayList<>();
            parentRequester.put(parentKey, arrayList);
            added++;
        }
        arrayList.add(requester);
        if (added != 2) {
            return;
        }

        String cacheKey = locationKey;
        if (parentObject instanceof String) {
            String string = (String) parentObject;
            if ("wallpaper".equals(string)) {
                cacheKey = "wallpaper";
            } else if (string.startsWith("gif")) {
                cacheKey = "gif";
            } else if ("recent".equals(string)) {
                cacheKey = "recent";
            } else if ("fav".equals(string)) {
                cacheKey = "fav";
            } else if ("update".equals(string)) {
                cacheKey = "update";
            } else if ("speech_model".equals(string)) { // [DICTATION] the speech models' list
                cacheKey = "speech_model";
            }
        }

        cleanupCache();
        CachedResult cachedResult = getCachedResponse(cacheKey);
        if (cachedResult != null) {
            if (!onRequestComplete(locationKey, parentKey, cachedResult.response, null,false, true)) {
                responseCache.remove(locationKey);
            } else {
                return;
            }
        } else {
            cachedResult = getCachedResponse(parentKey);
            if (cachedResult != null) {
                if (!onRequestComplete(locationKey, parentKey, cachedResult.response, null, false, true)) {
                    responseCache.remove(parentKey);
                } else {
                    return;
                }
            }
        }
        requestReferenceFromServer(parentObject, locationKey, parentKey, args);
    }

    private String getObjectString(Object parentObject) {
        if (parentObject instanceof String) {
            return (String) parentObject;
        }
        if (parentObject instanceof TL_stories.StoryItem) {
            TL_stories.StoryItem storyItem = (TL_stories.StoryItem) parentObject;
            return "story(dialogId=" + storyItem.dialogId + " id=" + storyItem.id + ")";
        }
        if (parentObject instanceof MessageObject) {
            MessageObject messageObject = (MessageObject) parentObject;
            return "message(dialogId=" + messageObject.getDialogId() + "messageId" + messageObject.getId() + ")";
        }
        if (parentObject == null) {
            return null;
        }
        return parentObject.getClass().getSimpleName();
    }

    private void broadcastWaitersData(ArrayList<Waiter> waiters, TLObject response, TLRPC.TL_error error) {
        for (int a = 0, N = waiters.size(); a < N; a++) {
            Waiter waiter = waiters.get(a);
            onRequestComplete(waiter.locationKey, waiter.parentKey, response, error, a == N - 1, false);
        }
        waiters.clear();
    }

    private void requestReferenceFromServer(Object parentObject, String locationKey, String parentKey, Object[] args) {
        if (parentObject instanceof StoriesController.BotPreview) {
            StoriesController.BotPreview storyItem = (StoriesController.BotPreview) parentObject;
            if (storyItem.list == null) {
                sendErrorToObject(args, 0);
                return;
            }
            storyItem.list.requestReference(storyItem, newStoryItem -> {
                Utilities.stageQueue.postRunnable(() -> {
                    onRequestComplete(locationKey, parentKey, newStoryItem, null, true, false);
                });
            });
        } else if (parentObject instanceof TL_stories.StoryItem) {
            TL_stories.StoryItem storyItem = (TL_stories.StoryItem) parentObject;
            TLMethod_stories_getStoriesByID req = new TLMethod_stories_getStoriesByID();
            req.peer = getMessagesController().getInputPeer(storyItem.dialogId);
            req.id.add(storyItem.id);
            getConnectionsManager().sendRequest(req, (response, error) -> {
                onRequestComplete(locationKey, parentKey, response, error, true, false);
            });
        } else if (parentObject instanceof TLRPC.TL_help_premiumPromo) {
            TLMethod_help_getPremiumPromo req = new TLMethod_help_getPremiumPromo();
            getConnectionsManager().sendRequest(req, (response, error) -> {
                int date = (int) (System.currentTimeMillis() / 1000);
                if (response instanceof TLRPC.TL_help_premiumPromo) {
                    TLRPC.TL_help_premiumPromo r = (TLRPC.TL_help_premiumPromo) response;
                    getMediaDataController().processLoadedPremiumPromo(r, date, false);
                }

                onRequestComplete(locationKey, parentKey, response, error, true, false);
            });
        } else if (parentObject instanceof TLGen_AvailableReaction) {
            TLMethod_messages_getAvailableReactions req = new TLMethod_messages_getAvailableReactions();
            req.hash = 0;
            getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
        } else if (parentObject instanceof TLGen_BotInfo) {
            TLGen_BotInfo botInfo = (TLGen_BotInfo) parentObject;
            TLMethod_users_getFullUser req = new TLMethod_users_getFullUser();
            req.id = getMessagesController().getInputUser(botInfo.user_id);
            getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
        } else if (parentObject instanceof TLGen_AttachMenuBot_attachMenuBot) {
            TLGen_AttachMenuBot bot = (TLGen_AttachMenuBot) parentObject;
            TLMethod_messages_getAttachMenuBot req = new TLMethod_messages_getAttachMenuBot();
            req.bot = getMessagesController().getInputUser(bot.bot_id);
            getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
        } else if (parentObject instanceof MessageObject) {
            MessageObject messageObject = (MessageObject) parentObject;
            long channelId = messageObject.getChannelId();
            TLGen_InputPeer richMessagePeer = getMessagesController().getInputPeer(messageObject.getDialogId());
            if (messageObject.scheduled) {
                TLMethod_messages_getScheduledMessages req = new TLMethod_messages_getScheduledMessages();
                req.peer = getMessagesController().getInputPeer(messageObject.getDialogId());
                req.id.add(messageObject.getRealId());
                getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
            } else if (messageObject.isQuickReply()) {
                TLMethod_messages_getQuickReplyMessages req = new TLMethod_messages_getQuickReplyMessages();
                req.shortcut_id = messageObject.getQuickReplyId();
                req.flags |= 1;
                req.id.add(messageObject.getRealId());
                getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
            } else if (messageObject.messageOwner != null && messageObject.messageOwner.rich_message != null && richMessagePeer != null) {
                TLMethod_messages_getRichMessage req = new TLMethod_messages_getRichMessage();
                req.peer = richMessagePeer;
                req.id = messageObject.getRealId();
                getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
            } else if (channelId != 0) {
                TLMethod_channels_getMessages req = new TLMethod_channels_getMessages();
                req.channel = getMessagesController().getInputChannel(channelId);
                req.id.add(MessagesController.getInputMessage(messageObject.getRealId()));
                getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
            } else {
                TLMethod_messages_getMessages req = new TLMethod_messages_getMessages();
                req.id.add(MessagesController.getInputMessage(messageObject.getRealId()));
                getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
            }
        } else if (parentObject instanceof TLGen_WallPaper_wallPaper) {
            TLGen_WallPaper_wallPaper wallPaper = (TLGen_WallPaper_wallPaper) parentObject;
            TLMethod_account_getWallPaper req = new TLMethod_account_getWallPaper();
            TLGen_InputWallPaper_inputWallPaper inputWallPaper = new TLGen_InputWallPaper_inputWallPaper();
            inputWallPaper.id = wallPaper.id;
            inputWallPaper.access_hash = wallPaper.access_hash;
            req.wallpaper = inputWallPaper;
            getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
        } else if (parentObject instanceof TLRPC.TL_theme) {
            TLRPC.TL_theme theme = (TLRPC.TL_theme) parentObject;
            TLMethod_account_getTheme req = new TLMethod_account_getTheme();
            TLGen_InputTheme_inputTheme inputTheme = new TLGen_InputTheme_inputTheme();
            inputTheme.id = theme.id;
            inputTheme.access_hash = theme.access_hash;
            req.theme = inputTheme;
            req.format = "android";
            getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
        } else if (parentObject instanceof TLGen_WebPage) {
            TLGen_WebPage webPage = (TLGen_WebPage) parentObject;
            TLMethod_messages_getWebPage req = new TLMethod_messages_getWebPage();
            req.url = webPage.url;
            req.hash = 0;
            getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
        } else if (parentObject instanceof TLGen_User) {
            TLGen_User user = (TLGen_User) parentObject;
            TLMethod_users_getUsers req = new TLMethod_users_getUsers();
            req.id.add(getMessagesController().getInputUser(user));
            getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
        } else if (parentObject instanceof TLGen_Chat) {
            TLGen_Chat chat = (TLGen_Chat) parentObject;
            if (chat instanceof TLGen_Chat_chat) {
                TLMethod_messages_getChats req = new TLMethod_messages_getChats();
                req.id.add(chat.id);
                getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
            } else if (chat instanceof TLGen_Chat_channel || chat instanceof TLGen_Chat_community) {
                TLMethod_channels_getChannels req = new TLMethod_channels_getChannels();
                req.id.add(MessagesController.getInputChannel(chat));
                getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
            }
        } else if (parentObject instanceof String) {
            String string = (String) parentObject;
            if ("wallpaper".equals(string)) {
                if (wallpaperWaiters.isEmpty()) {
                    TLMethod_account_getWallPapers req = new TLMethod_account_getWallPapers();
                    getConnectionsManager().sendRequest(req, (response, error) -> broadcastWaitersData(wallpaperWaiters, response, error));
                }
                wallpaperWaiters.add(new Waiter(locationKey, parentKey));
            } else if (string.startsWith("gif")) {
                if (savedGifsWaiters.isEmpty()) {
                    TLMethod_messages_getSavedGifs req = new TLMethod_messages_getSavedGifs();
                    getConnectionsManager().sendRequest(req, (response, error) -> broadcastWaitersData(savedGifsWaiters, response, error));
                }
                savedGifsWaiters.add(new Waiter(locationKey, parentKey));
            } else if ("recent".equals(string)) {
                if (recentStickersWaiter.isEmpty()) {
                    TLMethod_messages_getRecentStickers req = new TLMethod_messages_getRecentStickers();
                    getConnectionsManager().sendRequest(req, (response, error) -> broadcastWaitersData(recentStickersWaiter, response, error));
                }
                recentStickersWaiter.add(new Waiter(locationKey, parentKey));
            } else if ("fav".equals(string)) {
                if (favStickersWaiter.isEmpty()) {
                    TLMethod_messages_getFavedStickers req = new TLMethod_messages_getFavedStickers();
                    getConnectionsManager().sendRequest(req, (response, error) -> broadcastWaitersData(favStickersWaiter, response, error));
                }
                favStickersWaiter.add(new Waiter(locationKey, parentKey));
            } else if ("update".equals(string)) {
                TLMethod_help_getAppUpdate req = new TLMethod_help_getAppUpdate();
                try {
                    req.source = ApplicationLoader.applicationContext.getPackageManager().getInstallerPackageName(ApplicationLoader.applicationContext.getPackageName());
                } catch (Exception ignore) {

                }
                if (req.source == null) {
                    req.source = "";
                }
                getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
            } else if ("speech_model".equals(string)) {
                // [DICTATION] a speech model (or the VAD) from messages.getTranscriptionModels: the list again, fresh references
                TLMethod_messages_getTranscriptionModels req = new TLMethod_messages_getTranscriptionModels();
                req.version = org.telegram.ui.Dictation.DictationAsr.version();
                getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
            } else if (string.startsWith("avatar_")) {
                long id = Utilities.parseLong(string);
                if (id > 0) {
                    TLMethod_photos_getUserPhotos req = new TLMethod_photos_getUserPhotos();
                    req.limit = 80;
                    req.offset = 0;
                    req.max_id = 0;
                    req.user_id = getMessagesController().getInputUser(id);
                    getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
                } else {
                    TLMethod_messages_search req = new TLMethod_messages_search();
                    req.filter = new TLGen_MessagesFilter_inputMessagesFilterChatPhotos();
                    req.limit = 80;
                    req.offset_id = 0;
                    req.q = "";
                    req.peer = getMessagesController().getInputPeer(id);
                    getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
                }
            } else if (string.startsWith("sent_")) {
                String[] params = string.split("_");
                if (params.length >= 3) {
                    long channelId = Utilities.parseLong(params[1]);
                    if (channelId != 0) {
                        TLMethod_channels_getMessages req = new TLMethod_channels_getMessages();
                        req.channel = getMessagesController().getInputChannel(channelId);
                        req.id.add(MessagesController.getInputMessage(Utilities.parseInt(params[2])));
                        getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, false, false));
                    } else {
                        TLMethod_messages_getMessages req = new TLMethod_messages_getMessages();
                        req.id.add(MessagesController.getInputMessage(Utilities.parseInt(params[2])));
                        getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, false, false));
                    }
                } else {
                    sendErrorToObject(args, 0);
                }
            } else {
                sendErrorToObject(args, 0);
            }
        } else if (parentObject instanceof TLRPC.TL_messages_stickerSet) {
            TLRPC.TL_messages_stickerSet stickerSet = (TLRPC.TL_messages_stickerSet) parentObject;
            TLMethod_messages_getStickerSet req = new TLMethod_messages_getStickerSet();
            req.stickerset = new TLGen_InputStickerSet_inputStickerSetID();
            req.stickerset.id = stickerSet.set.id;
            req.stickerset.access_hash = stickerSet.set.access_hash;
            getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
        } else if (parentObject instanceof TLGen_StickerSetCovered) {
            TLGen_StickerSetCovered stickerSet = (TLGen_StickerSetCovered) parentObject;
            TLMethod_messages_getStickerSet req = new TLMethod_messages_getStickerSet();
            req.stickerset = new TLGen_InputStickerSet_inputStickerSetID();
            req.stickerset.id = stickerSet.set.id;
            req.stickerset.access_hash = stickerSet.set.access_hash;
            getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
        } else if (parentObject instanceof TLGen_InputStickerSet) {
            TLMethod_messages_getStickerSet req = new TLMethod_messages_getStickerSet();
            req.stickerset = (TLGen_InputStickerSet) parentObject;
            getConnectionsManager().sendRequest(req, (response, error) -> onRequestComplete(locationKey, parentKey, response, error, true, false));
        } else {
            sendErrorToObject(args, 0);
        }
    }

    private boolean isSameReference(byte[] oldRef, byte[] newRef) {
        return Arrays.equals(oldRef, newRef);
    }

    @SuppressWarnings("unchecked")
    private boolean onUpdateObjectReference(Requester requester, byte[] file_reference, TLGen_InputFileLocation locationReplacement, boolean fromCache) {
        if (BuildVars.DEBUG_VERSION) {
            FileLog.d("fileref updated for " + requester.args[0] + " " + requester.locationKey);
        }
        if (requester.args[0] instanceof TL_stories.TL_storyItem) {
            TL_stories.TL_storyItem storyItem = (TL_stories.TL_storyItem) requester.args[0];
            storyItem.media.document.file_reference = file_reference;
            return true;
        } else if (requester.args[0] instanceof TLGen_InputSingleMedia) {
            TLMethod_messages_sendMultiMedia multiMedia = (TLMethod_messages_sendMultiMedia) requester.args[1];
            Object[] objects = multiMediaCache.get(multiMedia);
            if (objects == null) {
                return true;
            }

            TLGen_InputSingleMedia req = (TLGen_InputSingleMedia) requester.args[0];
            if (req.media instanceof TLRPC.TL_inputMediaDocument) {
                TLRPC.TL_inputMediaDocument mediaDocument = (TLRPC.TL_inputMediaDocument) req.media;
                if (fromCache && isSameReference(mediaDocument.id.file_reference, file_reference)) {
                    return false;
                }
                mediaDocument.id.file_reference = file_reference;
            } else if (req.media instanceof TLRPC.TL_inputMediaPhoto) {
                TLRPC.TL_inputMediaPhoto mediaPhoto = (TLRPC.TL_inputMediaPhoto) req.media;
                if (fromCache && isSameReference(mediaPhoto.id.file_reference, file_reference)) {
                    return false;
                }
                mediaPhoto.id.file_reference = file_reference;
            }

            int index = multiMedia.multi_media.indexOf(req);
            if (index < 0) {
                return true;
            }
            ArrayList<Object> parentObjects = (ArrayList<Object>) objects[3];
            parentObjects.set(index, null);

            boolean done = true;
            for (int a = 0, size; a < parentObjects.size(); a++) {
                if (parentObjects.get(a) != null) {
                    done = false;
                }
            }
            if (done) {
                multiMediaCache.remove(multiMedia);
                AndroidUtilities.runOnUIThread(() -> getSendMessagesHelper().performSendMessageRequestMulti(multiMedia, (ArrayList<MessageObject>) objects[1], (ArrayList<String>) objects[2], null, (SendMessagesHelper.DelayedMessage) objects[4], (Boolean) objects[5]));
            }
        } else if (requester.args.length >= 2 && requester.args[1] instanceof TLRPC.TL_messages_sendMedia && ((TLRPC.TL_messages_sendMedia) requester.args[1]).media instanceof TLRPC.TL_inputMediaPaidMedia && (requester.args[0] instanceof TLRPC.TL_inputMediaPhoto || requester.args[0] instanceof TLRPC.TL_inputMediaDocument)) {
            TLRPC.TL_messages_sendMedia sendMedia = (TLRPC.TL_messages_sendMedia) requester.args[1];
            Object[] objects = multiMediaCache.get(sendMedia);
            if (objects == null) {
                return true;
            }

            TLRPC.InputMedia inputMedia = null;
            if (requester.args[0] instanceof TLRPC.TL_inputMediaDocument) {
                TLRPC.TL_inputMediaDocument mediaDocument = (TLRPC.TL_inputMediaDocument) requester.args[0];
                inputMedia = mediaDocument;
                if (fromCache && isSameReference(mediaDocument.id.file_reference, file_reference)) {
                    return false;
                }
                mediaDocument.id.file_reference = file_reference;
            } else if (requester.args[0] instanceof TLRPC.TL_inputMediaPhoto) {
                TLRPC.TL_inputMediaPhoto mediaPhoto = (TLRPC.TL_inputMediaPhoto) requester.args[0];
                inputMedia = mediaPhoto;
                if (fromCache && isSameReference(mediaPhoto.id.file_reference, file_reference)) {
                    return false;
                }
                mediaPhoto.id.file_reference = file_reference;
            }

            TLRPC.TL_inputMediaPaidMedia paidMedia = (TLRPC.TL_inputMediaPaidMedia) sendMedia.media;

            int index = paidMedia.extended_media.indexOf(inputMedia);
            if (index < 0) {
                return true;
            }
            ArrayList<Object> parentObjects = (ArrayList<Object>) objects[3];
            parentObjects.set(index, null);

            boolean done = true;
            for (int a = 0, size; a < parentObjects.size(); a++) {
                if (parentObjects.get(a) != null) {
                    done = false;
                }
            }
            if (done) {
                multiMediaCache.remove(sendMedia);
                AndroidUtilities.runOnUIThread(() -> getSendMessagesHelper().performSendMessageRequestMulti(sendMedia, (ArrayList<MessageObject>) objects[1], (ArrayList<String>) objects[2], null, (SendMessagesHelper.DelayedMessage) objects[4], (Boolean) objects[5]));
            }
        } else if (requester.args.length >= 2 && requester.args[1] instanceof TLMethod_ephemeral_sendMessage && ((TLMethod_ephemeral_sendMessage) requester.args[1]).media instanceof TLRPC.TL_inputMediaPaidMedia && (requester.args[0] instanceof TLRPC.TL_inputMediaPhoto || requester.args[0] instanceof TLRPC.TL_inputMediaDocument)) {
            TLMethod_ephemeral_sendMessage sendMedia = (TLMethod_ephemeral_sendMessage) requester.args[1];
            Object[] objects = multiMediaCache.get(sendMedia);
            if (objects == null) {
                return true;
            }

            TLRPC.InputMedia inputMedia = null;
            if (requester.args[0] instanceof TLRPC.TL_inputMediaDocument) {
                TLRPC.TL_inputMediaDocument mediaDocument = (TLRPC.TL_inputMediaDocument) requester.args[0];
                inputMedia = mediaDocument;
                if (fromCache && isSameReference(mediaDocument.id.file_reference, file_reference)) {
                    return false;
                }
                mediaDocument.id.file_reference = file_reference;
            } else if (requester.args[0] instanceof TLRPC.TL_inputMediaPhoto) {
                TLRPC.TL_inputMediaPhoto mediaPhoto = (TLRPC.TL_inputMediaPhoto) requester.args[0];
                inputMedia = mediaPhoto;
                if (fromCache && isSameReference(mediaPhoto.id.file_reference, file_reference)) {
                    return false;
                }
                mediaPhoto.id.file_reference = file_reference;
            }

            TLRPC.TL_inputMediaPaidMedia paidMedia = (TLRPC.TL_inputMediaPaidMedia) sendMedia.media;

            int index = paidMedia.extended_media.indexOf(inputMedia);
            if (index < 0) {
                return true;
            }
            ArrayList<Object> parentObjects = (ArrayList<Object>) objects[3];
            parentObjects.set(index, null);

            boolean done = true;
            for (int a = 0, size; a < parentObjects.size(); a++) {
                if (parentObjects.get(a) != null) {
                    done = false;
                }
            }
            if (done) {
                multiMediaCache.remove(sendMedia);
                AndroidUtilities.runOnUIThread(() -> getSendMessagesHelper().performSendMessageRequestMulti(sendMedia, (ArrayList<MessageObject>) objects[1], (ArrayList<String>) objects[2], null, (SendMessagesHelper.DelayedMessage) objects[4], (Boolean) objects[5]));
            }
        } else if (requester.args[0] instanceof TLRPC.TL_messages_sendMedia) {
            TLRPC.TL_messages_sendMedia req = (TLRPC.TL_messages_sendMedia) requester.args[0];
            if (req.media instanceof TLRPC.TL_inputMediaDocument) {
                TLRPC.TL_inputMediaDocument mediaDocument = (TLRPC.TL_inputMediaDocument) req.media;
                if (fromCache && isSameReference(mediaDocument.id.file_reference, file_reference)) {
                    return false;
                }
                mediaDocument.id.file_reference = file_reference;
            } else if (req.media instanceof TLRPC.TL_inputMediaPhoto) {
                TLRPC.TL_inputMediaPhoto mediaPhoto = (TLRPC.TL_inputMediaPhoto) req.media;
                if (fromCache && isSameReference(mediaPhoto.id.file_reference, file_reference)) {
                    return false;
                }
                mediaPhoto.id.file_reference = file_reference;
            }
            AndroidUtilities.runOnUIThread(() -> getSendMessagesHelper().performSendMessageRequest((TLMethod<?>) requester.args[0], (MessageObject) requester.args[1], (String) requester.args[2], (SendMessagesHelper.DelayedMessage) requester.args[3], (Boolean) requester.args[4], (SendMessagesHelper.DelayedMessage) requester.args[5], null, null, (Boolean) requester.args[6]));
        } else if (requester.args[0] instanceof TLMethod_ephemeral_sendMessage) {
            TLMethod_ephemeral_sendMessage req = (TLMethod_ephemeral_sendMessage) requester.args[0];
            if (req.media instanceof TLRPC.TL_inputMediaDocument) {
                TLRPC.TL_inputMediaDocument mediaDocument = (TLRPC.TL_inputMediaDocument) req.media;
                if (fromCache && isSameReference(mediaDocument.id.file_reference, file_reference)) {
                    return false;
                }
                mediaDocument.id.file_reference = file_reference;
            } else if (req.media instanceof TLRPC.TL_inputMediaPhoto) {
                TLRPC.TL_inputMediaPhoto mediaPhoto = (TLRPC.TL_inputMediaPhoto) req.media;
                if (fromCache && isSameReference(mediaPhoto.id.file_reference, file_reference)) {
                    return false;
                }
                mediaPhoto.id.file_reference = file_reference;
            }
            AndroidUtilities.runOnUIThread(() -> getSendMessagesHelper().performSendMessageRequest((TLMethod<?>) requester.args[0], (MessageObject) requester.args[1], (String) requester.args[2], (SendMessagesHelper.DelayedMessage) requester.args[3], (Boolean) requester.args[4], (SendMessagesHelper.DelayedMessage) requester.args[5], null, null, (Boolean) requester.args[6]));
        } else if (requester.args[0] instanceof TLMethod_messages_editMessage) {
            TLMethod_messages_editMessage req = (TLMethod_messages_editMessage) requester.args[0];
            if (req.media instanceof TLRPC.TL_inputMediaDocument) {
                TLRPC.TL_inputMediaDocument mediaDocument = (TLRPC.TL_inputMediaDocument) req.media;
                if (fromCache && isSameReference(mediaDocument.id.file_reference, file_reference)) {
                    return false;
                }
                mediaDocument.id.file_reference = file_reference;
            } else if (req.media instanceof TLRPC.TL_inputMediaPhoto) {
                TLRPC.TL_inputMediaPhoto mediaPhoto = (TLRPC.TL_inputMediaPhoto) req.media;
                if (fromCache && isSameReference(mediaPhoto.id.file_reference, file_reference)) {
                    return false;
                }
                mediaPhoto.id.file_reference = file_reference;
            }
            AndroidUtilities.runOnUIThread(() -> getSendMessagesHelper().performSendMessageRequest((TLMethod<?>) requester.args[0], (MessageObject) requester.args[1], (String) requester.args[2], (SendMessagesHelper.DelayedMessage) requester.args[3], (Boolean) requester.args[4], (SendMessagesHelper.DelayedMessage) requester.args[5], null, null, (Boolean) requester.args[6]));
        } else if (requester.args[0] instanceof TLGen_InputPhoto || requester.args[0] instanceof TLGen_InputDocument) {
            // refreshed reference for a single rich message photo/document; patch it and re-run the edit
            if (requester.args[0] instanceof TLGen_InputPhoto) {
                TLGen_InputPhoto photo = (TLGen_InputPhoto) requester.args[0];
                if (fromCache && isSameReference(photo.file_reference, file_reference)) {
                    return false;
                }
                photo.file_reference = file_reference;
            } else {
                TLGen_InputDocument document = (TLGen_InputDocument) requester.args[0];
                if (fromCache && isSameReference(document.file_reference, file_reference)) {
                    return false;
                }
                document.file_reference = file_reference;
            }
            if (requester.args.length > 1 && requester.args[1] instanceof Runnable) {
                AndroidUtilities.runOnUIThread((Runnable) requester.args[1]);
            }
        } else if (requester.args[0] instanceof TLMethod_messages_addPollAnswer) {
            TLMethod_messages_addPollAnswer req = (TLMethod_messages_addPollAnswer) requester.args[0];
            if (req.answer.input_media instanceof TLRPC.TL_inputMediaDocument) {
                TLRPC.TL_inputMediaDocument mediaDocument = (TLRPC.TL_inputMediaDocument) req.answer.input_media;
                if (fromCache && isSameReference(mediaDocument.id.file_reference, file_reference)) {
                    return false;
                }
                mediaDocument.id.file_reference = file_reference;
            } else if (req.answer.input_media instanceof TLRPC.TL_inputMediaPhoto) {
                TLRPC.TL_inputMediaPhoto mediaPhoto = (TLRPC.TL_inputMediaPhoto) req.answer.input_media;
                if (fromCache && isSameReference(mediaPhoto.id.file_reference, file_reference)) {
                    return false;
                }
                mediaPhoto.id.file_reference = file_reference;
            }
            AndroidUtilities.runOnUIThread(() -> getSendMessagesHelper().performSendMessageRequest((TLMethod<?>) requester.args[0], (MessageObject) requester.args[1], (String) requester.args[2], (SendMessagesHelper.DelayedMessage) requester.args[3], (Boolean) requester.args[4], (SendMessagesHelper.DelayedMessage) requester.args[5], null, null, (Boolean) requester.args[6]));
        } else if (requester.args[0] instanceof TLMethod_messages_saveGif) {
            TLMethod_messages_saveGif req = (TLMethod_messages_saveGif) requester.args[0];
            if (fromCache && isSameReference(req.id.file_reference, file_reference)) {
                return false;
            }
            req.id.file_reference = file_reference;
            getConnectionsManager().sendRequest(req, (response, error) -> {

            });
        } else if (requester.args[0] instanceof TLMethod_messages_saveRecentSticker) {
            TLMethod_messages_saveRecentSticker req = (TLMethod_messages_saveRecentSticker) requester.args[0];
            if (fromCache && isSameReference(req.id.file_reference, file_reference)) {
                return false;
            }
            req.id.file_reference = file_reference;
            getConnectionsManager().sendRequest(req, (response, error) -> {

            });
        } else if (requester.args[0] instanceof TLMethod_stickers_addStickerToSet) {
            TLMethod_stickers_addStickerToSet req = (TLMethod_stickers_addStickerToSet) requester.args[0];
            if (fromCache && isSameReference(req.sticker.document.file_reference, file_reference)) {
                return false;
            }
            req.sticker.document.file_reference = file_reference;
            getConnectionsManager().sendRequest(req, (response, error) -> {

            });
        } else if (requester.args[0] instanceof TLMethod_messages_faveSticker) {
            TLMethod_messages_faveSticker req = (TLMethod_messages_faveSticker) requester.args[0];
            if (fromCache && isSameReference(req.id.file_reference, file_reference)) {
                return false;
            }
            req.id.file_reference = file_reference;
            getConnectionsManager().sendRequest(req, (response, error) -> {

            });
        } else if (requester.args[0] instanceof TLMethod_messages_getAttachedStickers) {
            TLMethod_messages_getAttachedStickers req = (TLMethod_messages_getAttachedStickers) requester.args[0];
            if (req.media instanceof TLGen_InputStickeredMedia_inputStickeredMediaDocument) {
                TLGen_InputStickeredMedia_inputStickeredMediaDocument mediaDocument = (TLGen_InputStickeredMedia_inputStickeredMediaDocument) req.media;
                if (fromCache && isSameReference(mediaDocument.id.file_reference, file_reference)) {
                    return false;
                }
                mediaDocument.id.file_reference = file_reference;
            } else if (req.media instanceof TLGen_InputStickeredMedia_inputStickeredMediaPhoto) {
                TLGen_InputStickeredMedia_inputStickeredMediaPhoto mediaPhoto = (TLGen_InputStickeredMedia_inputStickeredMediaPhoto) req.media;
                if (fromCache && isSameReference(mediaPhoto.id.file_reference, file_reference)) {
                    return false;
                }
                mediaPhoto.id.file_reference = file_reference;
            }
            getConnectionsManager().sendRequest(req, (RequestDelegate) requester.args[1]);
        } else if (requester.args[1] instanceof FileLoadOperation) {
            FileLoadOperation fileLoadOperation = (FileLoadOperation) requester.args[1];
            String oldRef = null;
            String newRef = null;
            if (locationReplacement != null) {
                if (fromCache && isSameReference(fileLoadOperation.location.file_reference, locationReplacement.file_reference)) {
                    return false;
                }
                if (BuildVars.LOGS_ENABLED) {
                    oldRef = Utilities.bytesToHex(fileLoadOperation.location.file_reference);
                }
                fileLoadOperation.location = locationReplacement;
                if (BuildVars.LOGS_ENABLED) {
                    newRef = Utilities.bytesToHex(fileLoadOperation.location.file_reference);
                }
            } else {
                if (fromCache && isSameReference(requester.location.file_reference, file_reference)) {
                    return false;
                }
                if (BuildVars.LOGS_ENABLED) {
                    oldRef = Utilities.bytesToHex(fileLoadOperation.location.file_reference);
                }
                fileLoadOperation.location.file_reference = requester.location.file_reference = file_reference;
                if (BuildVars.LOGS_ENABLED) {
                    newRef = Utilities.bytesToHex(fileLoadOperation.location.file_reference);
                }
            }
            fileLoadOperation.requestingReference = false;
            if (BuildVars.LOGS_ENABLED) {
                FileLog.d("debug_loading: " + fileLoadOperation.getCacheFileFinal().getName() + " " + oldRef + " " + newRef + " reference updated resume download");
            }
            fileLoadOperation.startDownloadRequest(-1);
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private void sendErrorToObject(Object[] args, int reason) {
        if (args[0] instanceof TLGen_InputSingleMedia) {
            TLMethod_messages_sendMultiMedia req = (TLMethod_messages_sendMultiMedia) args[1];
            Object[] objects = multiMediaCache.get(req);
            if (objects != null) {
                multiMediaCache.remove(req);
                AndroidUtilities.runOnUIThread(() -> getSendMessagesHelper().performSendMessageRequestMulti(req, (ArrayList<MessageObject>) objects[1], (ArrayList<String>) objects[2], null, (SendMessagesHelper.DelayedMessage) objects[4], (Boolean) objects[5]));
            }
        } else if ((args[0] instanceof TLRPC.TL_inputMediaDocument || args[0] instanceof TLRPC.TL_inputMediaPhoto) && args[1] instanceof TLRPC.TL_messages_sendMedia) {
            TLRPC.TL_messages_sendMedia req = (TLRPC.TL_messages_sendMedia) args[1];
            Object[] objects = multiMediaCache.get(req);
            if (objects != null) {
                multiMediaCache.remove(req);
                AndroidUtilities.runOnUIThread(() -> getSendMessagesHelper().performSendMessageRequestMulti(req, (ArrayList<MessageObject>) objects[1], (ArrayList<String>) objects[2], null, (SendMessagesHelper.DelayedMessage) objects[4], (Boolean) objects[5]));
            }
        } else if ((args[0] instanceof TLRPC.TL_inputMediaDocument || args[0] instanceof TLRPC.TL_inputMediaPhoto) && args[1] instanceof TLMethod_ephemeral_sendMessage) {
            TLMethod_ephemeral_sendMessage req = (TLMethod_ephemeral_sendMessage) args[1];
            Object[] objects = multiMediaCache.get(req);
            if (objects != null) {
                multiMediaCache.remove(req);
                AndroidUtilities.runOnUIThread(() -> getSendMessagesHelper().performSendMessageRequestMulti(req, (ArrayList<MessageObject>) objects[1], (ArrayList<String>) objects[2], null, (SendMessagesHelper.DelayedMessage) objects[4], (Boolean) objects[5]));
            }
        } else if (args[0] instanceof TLRPC.TL_messages_sendMedia && !(((TLRPC.TL_messages_sendMedia) args[0]).media instanceof TLRPC.TL_inputMediaPaidMedia) && !(((TLRPC.TL_messages_sendMedia) args[0]).media instanceof TLRPC.TL_inputMediaPoll) || args[0] instanceof TLMethod_messages_editMessage || args[0] instanceof TLMethod_messages_addPollAnswer) {
            AndroidUtilities.runOnUIThread(() -> getSendMessagesHelper().performSendMessageRequest((TLMethod<?>) args[0], (MessageObject) args[1], (String) args[2], (SendMessagesHelper.DelayedMessage) args[3], (Boolean) args[4], (SendMessagesHelper.DelayedMessage) args[5], null, null, (Boolean) args[6]));
        } else if (args[0] instanceof TLMethod_ephemeral_sendMessage && !(((TLMethod_ephemeral_sendMessage) args[0]).media instanceof TLRPC.TL_inputMediaPaidMedia) && !(((TLMethod_ephemeral_sendMessage) args[0]).media instanceof TLRPC.TL_inputMediaPoll) || args[0] instanceof TLMethod_messages_editMessage || args[0] instanceof TLMethod_messages_addPollAnswer) {
            AndroidUtilities.runOnUIThread(() -> getSendMessagesHelper().performSendMessageRequest((TLMethod<?>) args[0], (MessageObject) args[1], (String) args[2], (SendMessagesHelper.DelayedMessage) args[3], (Boolean) args[4], (SendMessagesHelper.DelayedMessage) args[5], null, null, (Boolean) args[6]));
        } else if (args[0] instanceof TLMethod_messages_saveGif) {
            TLMethod_messages_saveGif req = (TLMethod_messages_saveGif) args[0];
            //do nothing
        } else if (args[0] instanceof TLMethod_messages_saveRecentSticker) {
            TLMethod_messages_saveRecentSticker req = (TLMethod_messages_saveRecentSticker) args[0];
            //do nothing
        } else if (args[0] instanceof TLMethod_stickers_addStickerToSet) {
            TLMethod_stickers_addStickerToSet req = (TLMethod_stickers_addStickerToSet) args[0];
            //do nothing
        } else if (args[0] instanceof TLMethod_messages_faveSticker) {
            TLMethod_messages_faveSticker req = (TLMethod_messages_faveSticker) args[0];
            //do nothing
        } else if (args[0] instanceof TLMethod_messages_getAttachedStickers) {
            TLMethod_messages_getAttachedStickers req = (TLMethod_messages_getAttachedStickers) args[0];
            getConnectionsManager().sendRequest(req, (RequestDelegate) args[1]);
        } else {
            if (args[1] instanceof FileLoadOperation) {
                FileLoadOperation fileLoadOperation = (FileLoadOperation) args[1];
                fileLoadOperation.requestingReference = false;
                FileLog.e("debug_loading: " + fileLoadOperation.getCacheFileFinal().getName() + " reference can't update: fail operation ");
                fileLoadOperation.onFail(false, 0);
            }
        }
    }

    private boolean onRequestComplete(String locationKey, String parentKey, TLObject response, TLRPC.TL_error error, boolean cache, boolean fromCache) {
        boolean found = false;
        String cacheKey = parentKey;
        if (response instanceof TLRPC.TL_help_premiumPromo) {
            cacheKey = "premium_promo";
        } else if (response instanceof TLGen_account_WallPapers_wallPapers) {
            cacheKey = "wallpaper";
        } else if (response instanceof TLGen_messages_SavedGifs_savedGifs) {
            cacheKey = "gif";
        } else if (response instanceof TLGen_messages_RecentStickers_recentStickers) {
            cacheKey = "recent";
        } else if (response instanceof TLGen_messages_FavedStickers_favedStickers) {
            cacheKey = "fav";
        }
        if (parentKey != null) {
            ArrayList<Requester> arrayList = parentRequester.get(parentKey);
            if (arrayList != null) {
                for (int q = 0, N = arrayList.size(); q < N; q++) {
                    Requester requester = arrayList.get(q);
                    if (requester.completed) {
                        continue;
                    }
                    if (onRequestComplete(requester.locationKey, null, response, error, cache && !found, fromCache)) {
                        found = true;
                    }
                }
                if (found) {
                    putReponseToCache(cacheKey, response);
                }
                parentRequester.remove(parentKey);
            }
        }
        byte[] result = null;
        TLGen_InputFileLocation[] locationReplacement = null;
        boolean[] needReplacement = null;
        ArrayList<Requester> arrayList = locationRequester.get(locationKey);
        if (arrayList == null) {
            return found;
        }
        cacheKey = locationKey;
        for (int q = 0, N = arrayList.size(); q < N; q++) {
            Requester requester = arrayList.get(q);
            if (requester.completed) {
                continue;
            }
            if (error != null && BuildVars.LOGS_ENABLED) {
                if (requester.args.length > 1 && requester.args[1] instanceof FileLoadOperation) {
                    FileLoadOperation operation = (FileLoadOperation) requester.args[1];
                    FileLog.e("debug_loading: " + operation.getCacheFileFinal().getName() + " can't update file reference: " + error.code + " " + error.text);
                }
            }
            if (requester.location instanceof TLGen_InputFileLocation_inputFileLocation || requester.location instanceof TLGen_InputFileLocation_inputPeerPhotoFileLocation || requester.location instanceof TLGen_InputFileLocation_inputDocumentFileLocation) {
                locationReplacement = new TLGen_InputFileLocation[1];
                needReplacement = new boolean[1];
            }
            requester.completed = true;
            if (response instanceof StoriesController.BotPreview) {
                StoriesController.BotPreview newStoryItem = (StoriesController.BotPreview) response;
                if (newStoryItem.media.document != null) {
                    result = getFileReference(newStoryItem.media.document, newStoryItem.media.alt_documents, requester.location, needReplacement, locationReplacement);
                } else if (newStoryItem.media.photo != null) {
                    result = getFileReference(newStoryItem.media.photo, requester.location, needReplacement, locationReplacement);
                }
            } else if (response instanceof TLGen_messages_Messages) {
                TLGen_messages_Messages res = (TLGen_messages_Messages) response;
                if (!res.messages.isEmpty()) {
                    for (int i = 0, size3 = res.messages.size(); i < size3; i++) {
                        TLRPC.Message message = res.messages.get(i);
                        if (message.media instanceof TLRPC.TL_messageMediaPaidMedia) {
                            TLRPC.TL_messageMediaPaidMedia paidMedia = (TLRPC.TL_messageMediaPaidMedia) message.media;
                            for (int j = 0; j < paidMedia.extended_media.size(); ++j) {
                                TLGen_MessageExtendedMedia extendedMedia = paidMedia.extended_media.get(j);
                                if (extendedMedia instanceof TLGen_MessageExtendedMedia_messageExtendedMedia) {
                                    TLRPC.MessageMedia media = ((TLGen_MessageExtendedMedia_messageExtendedMedia) extendedMedia).media;
                                    result = getFileReferenceForMediaImpl(media, requester.location, needReplacement, locationReplacement);
                                }
                                if (result != null) {
                                    break;
                                }
                            }
                        } else if (message.rich_message != null) {
                            result = getFileReferenceForRichMessage(message.rich_message, requester.location, needReplacement, locationReplacement);
                        } else if (message.media instanceof TLRPC.TL_messageMediaPoll) {
                            result = getFileReferenceForPoll((TLRPC.TL_messageMediaPoll) message.media, requester.location, needReplacement, locationReplacement);
                        } else if (message.media != null) {
                            result = getFileReferenceForMediaImpl(message.media, requester.location, needReplacement, locationReplacement);
                        } else if (message.action instanceof TLGen_MessageAction_messageActionChatEditPhoto || message.action instanceof TLGen_MessageAction_messageActionSuggestProfilePhoto) {
                            result = getFileReference(message.action.photo, requester.location, needReplacement, locationReplacement);
                        }
                        if (result != null) {
                            if (cache) {
                                getMessagesStorage().replaceMessageIfExists(message, res.users, res.chats, false);
                            }
                            break;
                        }
                    }
                    if (result == null) {
                        getMessagesStorage().replaceMessageIfExists(res.messages.get(0), res.users, res.chats, true);
                        if (BuildVars.DEBUG_VERSION) {
                            FileLog.d("file ref not found in messages, replacing message");
                        }
                    }
                } else {
                    if (BuildVars.DEBUG_VERSION) {
                        FileLog.d("empty messages, file ref not found");
                    }
                }
            } else if (response instanceof TLRPC.TL_help_premiumPromo) {
                TLRPC.TL_help_premiumPromo premiumPromo = (TLRPC.TL_help_premiumPromo) response;
                for (TLRPC.Document document : premiumPromo.videos) {
                    result = getFileReference(document, null, requester.location, needReplacement, locationReplacement);
                    if (result != null) {
                        break;
                    }
                }
            } else if (response instanceof TLGen_messages_AvailableReactions_availableReactions) {
                TLGen_messages_AvailableReactions_availableReactions availableReactions = (TLGen_messages_AvailableReactions_availableReactions) response;
                getMediaDataController().processLoadedReactions(availableReactions.reactions, availableReactions.hash, (int) (System.currentTimeMillis() / 1000), false);

                for (TLGen_AvailableReaction reaction : availableReactions.reactions) {
                    result = getFileReference(reaction.static_icon, null, requester.location, needReplacement, locationReplacement);
                    if (result != null) {
                        break;
                    }
                    result = getFileReference(reaction.appear_animation, null, requester.location, needReplacement, locationReplacement);
                    if (result != null) {
                        break;
                    }
                    result = getFileReference(reaction.select_animation, null, requester.location, needReplacement, locationReplacement);
                    if (result != null) {
                        break;
                    }
                    result = getFileReference(reaction.activate_animation, null, requester.location, needReplacement, locationReplacement);
                    if (result != null) {
                        break;
                    }
                    result = getFileReference(reaction.effect_animation, null, requester.location, needReplacement, locationReplacement);
                    if (result != null) {
                        break;
                    }
                    result = getFileReference(reaction.around_animation, null, requester.location, needReplacement, locationReplacement);
                    if (result != null) {
                        break;
                    }
                    result = getFileReference(reaction.center_icon, null, requester.location, needReplacement, locationReplacement);
                    if (result != null) {
                        break;
                    }
                }
            } else if (response instanceof TLGen_users_UserFull) {
                TLGen_users_UserFull usersFull = (TLGen_users_UserFull) response;
                getMessagesController().putUsers(usersFull.users, false);
                getMessagesController().putChats(usersFull.chats, false);
                TLGen_UserFull userFull = usersFull.full_user;
                TLGen_BotInfo botInfo = userFull.bot_info;
                if (botInfo != null) {
                    getMessagesStorage().updateUserInfo(userFull, true);

                    result = getFileReference(botInfo.description_document, null, requester.location, needReplacement, locationReplacement);

                    if (result != null) {
                        continue;
                    }

                    result = getFileReference(botInfo.description_photo, requester.location, needReplacement, locationReplacement);
                }
            } else if (response instanceof TLGen_AttachMenuBotsBot) {
                TLGen_AttachMenuBot bot = ((TLGen_AttachMenuBotsBot) response).bot;
                for (TLGen_AttachMenuBotIcon icon : bot.icons) {
                    result = getFileReference(icon.icon, null, requester.location, needReplacement, locationReplacement);
                    if (result != null) {
                        break;
                    }
                }
                if (cache) {
                    TLGen_AttachMenuBots_attachMenuBots bots = getMediaDataController().getAttachMenuBots();
                    ArrayList<TLGen_AttachMenuBot> newBotsList = new ArrayList<>(bots.bots);
                    for (int i = 0; i < newBotsList.size(); i++) {
                        TLGen_AttachMenuBot wasBot = newBotsList.get(i);
                        if (wasBot.bot_id == bot.bot_id) {
                            newBotsList.set(i, bot);
                            break;
                        }
                    }
                    bots.bots = newBotsList;
                    getMediaDataController().processLoadedMenuBots(bots, bots.hash, (int) (System.currentTimeMillis() / 1000), false);
                }
            } else if (response instanceof TLGen_help_AppUpdate_appUpdate) {
                TLGen_help_AppUpdate_appUpdate appUpdate = (TLGen_help_AppUpdate_appUpdate) response;
                try {
                    SharedConfig.pendingAppUpdate = appUpdate;
                    SharedConfig.saveConfig();
                } catch (Exception e) {
                    FileLog.e(e);
                }
                try {
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateAvailable);
                } catch (Exception e) {
                    FileLog.e(e);
                }
                try {
                    if (appUpdate.document != null) {
                        result = appUpdate.document.file_reference;
                        TLGen_InputFileLocation_inputDocumentFileLocation location = new TLGen_InputFileLocation_inputDocumentFileLocation();
                        location.id = appUpdate.document.id;
                        location.access_hash = appUpdate.document.access_hash;
                        location.file_reference = appUpdate.document.file_reference;
                        location.thumb_size = "";
                        locationReplacement = new TLGen_InputFileLocation[1];
                        locationReplacement[0] = location;
                    }
                } catch (Exception e) {
                    result = null;
                    FileLog.e(e);
                }
                if (result == null) {
                    result = getFileReference(appUpdate.document, null, requester.location, needReplacement, locationReplacement);
                }
                if (result == null) {
                    result = getFileReference(appUpdate.sticker, null, requester.location, needReplacement, locationReplacement);
                }
            } else if (response instanceof TLGen_messages_WebPage) {
                TLGen_messages_WebPage res = (TLGen_messages_WebPage) response;
                getMessagesController().putChats(res.chats, false);
                getMessagesController().putUsers(res.users, false);
                result = getFileReference(res.webpage, requester.location, needReplacement, locationReplacement);
            } else if (response instanceof TLGen_WebPage) {
                result = getFileReference((TLGen_WebPage) response, requester.location, needReplacement, locationReplacement);
            } else if (response instanceof TLGen_account_WallPapers_wallPapers) {
                TLGen_account_WallPapers_wallPapers accountWallPapers = (TLGen_account_WallPapers_wallPapers) response;
                for (int i = 0, size10 = accountWallPapers.wallpapers.size(); i < size10; i++) {
                    result = getFileReference(((TLGen_WallPaper) accountWallPapers.wallpapers.get(i)).document, null, requester.location, needReplacement, locationReplacement);
                    if (result != null) {
                        break;
                    }
                }
                if (result != null && cache) {
                    getMessagesStorage().putWallpapers(accountWallPapers.wallpapers, 1);
                }
            } else if (response instanceof TLGen_WallPaper_wallPaper) {
                TLGen_WallPaper_wallPaper wallPaper = (TLGen_WallPaper_wallPaper) response;
                result = getFileReference(wallPaper.document, null, requester.location, needReplacement, locationReplacement);
                if (result != null && cache) {
                    ArrayList<TLGen_WallPaper> wallpapers = new ArrayList<>();
                    wallpapers.add(wallPaper);
                    getMessagesStorage().putWallpapers(wallpapers, 0);
                }
            } else if (response instanceof TLRPC.TL_theme) {
                TLRPC.TL_theme theme = (TLRPC.TL_theme) response;
                result = getFileReference(theme.document, null, requester.location, needReplacement, locationReplacement);
                if (result != null && cache) {
                    AndroidUtilities.runOnUIThread(() -> Theme.setThemeFileReference(theme));
                }
            } else if (response instanceof Vector) {
                Vector vector = (Vector) response;
                if (!vector.objects.isEmpty()) {
                    for (int i = 0, size10 = vector.objects.size(); i < size10; i++) {
                        Object object = vector.objects.get(i);
                        if (object instanceof TLGen_TranscriptionModel) { // [DICTATION]
                            result = getFileReference(((TLGen_TranscriptionModel) object).document, null, requester.location, needReplacement, locationReplacement);
                        } else if (object instanceof TLGen_User) {
                            TLGen_User user = (TLGen_User) object;
                            result = getFileReference(user, requester.location, needReplacement, locationReplacement);
                            if (cache && result != null) {
                                ArrayList<TLGen_User> arrayList1 = new ArrayList<>();
                                arrayList1.add(user);
                                getMessagesStorage().putUsersAndChats(arrayList1, null, true, true);
                                AndroidUtilities.runOnUIThread(() -> getMessagesController().putUser(user, false));
                            }
                        } else if (object instanceof TLGen_Chat) {
                            TLGen_Chat chat = (TLGen_Chat) object;
                            result = getFileReference(chat, requester.location, needReplacement, locationReplacement);
                            if (cache && result != null) {
                                ArrayList<TLGen_Chat> arrayList1 = new ArrayList<>();
                                arrayList1.add(chat);
                                getMessagesStorage().putUsersAndChats(null, arrayList1, true, true);
                                AndroidUtilities.runOnUIThread(() -> getMessagesController().putChat(chat, false));
                            }
                        }
                        if (result != null) {
                            break;
                        }
                    }
                }
            } else if (response instanceof TLGen_messages_Chats_chats) {
                TLGen_messages_Chats_chats res = (TLGen_messages_Chats_chats) response;
                if (!res.chats.isEmpty()) {
                    for (int i = 0, size10 = res.chats.size(); i < size10; i++) {
                        TLGen_Chat chat = res.chats.get(i);
                        result = getFileReference(chat, requester.location, needReplacement, locationReplacement);
                        if (result != null) {
                            if (cache) {
                                ArrayList<TLGen_Chat> arrayList1 = new ArrayList<>();
                                arrayList1.add(chat);
                                getMessagesStorage().putUsersAndChats(null, arrayList1, true, true);
                                AndroidUtilities.runOnUIThread(() -> getMessagesController().putChat(chat, false));
                            }
                            break;
                        }
                    }
                }
            } else if (response instanceof TLGen_messages_SavedGifs_savedGifs) {
                TLGen_messages_SavedGifs_savedGifs savedGifs = (TLGen_messages_SavedGifs_savedGifs) response;
                for (int b = 0, size2 = savedGifs.gifs.size(); b < size2; b++) {
                    result = getFileReference(savedGifs.gifs.get(b), null, requester.location, needReplacement, locationReplacement);
                    if (result != null) {
                        break;
                    }
                }
                if (cache) {
                    getMediaDataController().processLoadedRecentDocuments(MediaDataController.TYPE_IMAGE, savedGifs.gifs, true, 0, true);
                }
            } else if (response instanceof TLRPC.TL_messages_stickerSet) {
                TLRPC.TL_messages_stickerSet stickerSet = (TLRPC.TL_messages_stickerSet) response;
                if (result == null) {
                    for (int b = 0, size2 = stickerSet.documents.size(); b < size2; b++) {
                        result = getFileReference(stickerSet.documents.get(b), null, requester.location, needReplacement, locationReplacement);
                        if (result != null) {
                            break;
                        }
                    }
                }
                if (cache) {
                    AndroidUtilities.runOnUIThread(() -> getMediaDataController().replaceStickerSet(stickerSet));
                }
            } else if (response instanceof TLGen_messages_RecentStickers_recentStickers) {
                TLGen_messages_RecentStickers_recentStickers recentStickers = (TLGen_messages_RecentStickers_recentStickers) response;
                for (int b = 0, size2 = recentStickers.stickers.size(); b < size2; b++) {
                    result = getFileReference(recentStickers.stickers.get(b), null, requester.location, needReplacement, locationReplacement);
                    if (result != null) {
                        break;
                    }
                }
                if (cache) {
                    getMediaDataController().processLoadedRecentDocuments(MediaDataController.TYPE_IMAGE, recentStickers.stickers, false, 0, true);
                }
            } else if (response instanceof TLGen_messages_FavedStickers_favedStickers) {
                TLGen_messages_FavedStickers_favedStickers favedStickers = (TLGen_messages_FavedStickers_favedStickers) response;
                for (int b = 0, size2 = favedStickers.stickers.size(); b < size2; b++) {
                    result = getFileReference(favedStickers.stickers.get(b), null, requester.location, needReplacement, locationReplacement);
                    if (result != null) {
                        break;
                    }
                }
                if (cache) {
                    getMediaDataController().processLoadedRecentDocuments(MediaDataController.TYPE_FAVE, favedStickers.stickers, false, 0, true);
                }
            } else if (response instanceof TLGen_photos_Photos) {
                TLGen_photos_Photos res = (TLGen_photos_Photos) response;
                for (int b = 0, size = res.photos.size(); b < size; b++) {
                    result = getFileReference(res.photos.get(b), requester.location, needReplacement, locationReplacement);
                    if (result != null) {
                        break;
                    }
                }
            } else if (response instanceof TLGen_stories_Stories) {
                TLGen_stories_Stories stories = (TLGen_stories_Stories) response;
                TL_stories.StoryItem newStoryItem = null;
                if (!stories.stories.isEmpty()) {
                    TL_stories.StoryItem storyItem = stories.stories.get(0);
                    if (result == null && storyItem.music != null) {
                        result = getFileReference(storyItem.music, null, requester.location, needReplacement, locationReplacement);
                    }
                    if (storyItem.media != null) {
                        newStoryItem = storyItem;
                        if (result == null && storyItem.media.photo != null) {
                            result = getFileReference(storyItem.media.photo, requester.location, needReplacement, locationReplacement);
                        }
                        if (result == null && storyItem.media.video_cover != null) {
                            result = getFileReference(storyItem.media.video_cover, requester.location, needReplacement, locationReplacement);
                        }
                        if (result == null && storyItem.media.document != null) {
                            result = getFileReference(storyItem.media.document, storyItem.media.alt_documents, requester.location, needReplacement, locationReplacement);
                        }
                    }
                }
                Object arg = requester.args[1];
                if (arg instanceof FileLoadOperation) {
                    FileLoadOperation operation = (FileLoadOperation) requester.args[1];
                    if (operation.parentObject instanceof TL_stories.StoryItem) {
                        TL_stories.StoryItem storyItem = (TL_stories.StoryItem) operation.parentObject;
                        if (newStoryItem == null) {
                            TLGen_Update_updateStory story = new TLGen_Update_updateStory();
                            story.peer = getMessagesController().getPeer(storyItem.dialogId);
                            story.story = new TL_stories.TL_storyItemDeleted();
                            story.story.id = storyItem.id;
                            ArrayList<TLGen_Update> updates = new ArrayList<>();
                            updates.add(story);
                            getMessagesController().processUpdateArray(updates, null, null, false, 0);
                        } else {
                            TLGen_User user = getMessagesController().getUser(storyItem.dialogId);
                            if (user != null && user.contact) {
                                MessagesController.getInstance(currentAccount).getStoriesController().getStoriesStorage().updateStoryItem(storyItem.dialogId, newStoryItem);
                            }
                        }
                        if (newStoryItem != null && result == null) {
                            TLGen_Update_updateStory updateStory = new TLGen_Update_updateStory();
                            updateStory.peer = MessagesController.getInstance(currentAccount).getPeer(storyItem.dialogId);
                            updateStory.story = newStoryItem;
                            ArrayList<TLGen_Update> updates = new ArrayList<>();
                            updates.add(updateStory);
                            MessagesController.getInstance(currentAccount).processUpdateArray(updates, null, null, false, 0);
                        }
                    }
                }
            }
            if (result != null) {
                if (onUpdateObjectReference(requester, result, locationReplacement != null ? locationReplacement[0] : null, fromCache)) {
                    found = true;
                }
            } else {
                sendErrorToObject(requester.args, 1);
            }
        }
        locationRequester.remove(locationKey);
        if (found) {
            putReponseToCache(cacheKey, response);
        }
        return found;
    }

    private Pair<byte[], TLGen_InputFileLocation> getFileReferenceFromResponse(TLGen_InputFileLocation location, String locationKey, String parentKey, TLObject response, Object... args) {
        byte[] result = null;
        TLGen_InputFileLocation[] locationReplacement = null;
        boolean[] needReplacement = null;
        if (location instanceof TLGen_InputFileLocation_inputFileLocation || location instanceof TLGen_InputFileLocation_inputPeerPhotoFileLocation || location instanceof TLGen_InputFileLocation_inputDocumentFileLocation) {
            locationReplacement = new TLGen_InputFileLocation[1];
            needReplacement = new boolean[1];
        }
        if (parentKey != null) {
            Pair<byte[], TLGen_InputFileLocation> pair = getFileReferenceFromResponse(location, locationKey, null, response, args);
            if (pair != null) {
                result = pair.first;
                if (pair.second != null && locationReplacement != null) {
                    locationReplacement[0] = pair.second;
                }
            }
        }
        if (response instanceof StoriesController.BotPreview) {
            StoriesController.BotPreview newStoryItem = (StoriesController.BotPreview) response;
            if (newStoryItem.media.document != null) {
                result = getFileReference(newStoryItem.media.document, newStoryItem.media.alt_documents, location, needReplacement, locationReplacement);
            } else if (newStoryItem.media.photo != null) {
                result = getFileReference(newStoryItem.media.photo, location, needReplacement, locationReplacement);
            }
        } else if (response instanceof TLGen_messages_Messages) {
            TLGen_messages_Messages res = (TLGen_messages_Messages) response;
            if (!res.messages.isEmpty()) {
                for (int i = 0, size3 = res.messages.size(); i < size3; i++) {
                    TLRPC.Message message = res.messages.get(i);
                    if (message.media instanceof TLRPC.TL_messageMediaPaidMedia) {
                        TLRPC.TL_messageMediaPaidMedia paidMedia = (TLRPC.TL_messageMediaPaidMedia) message.media;
                        for (int j = 0; j < paidMedia.extended_media.size(); ++j) {
                            TLGen_MessageExtendedMedia extendedMedia = paidMedia.extended_media.get(j);
                            if (extendedMedia instanceof TLGen_MessageExtendedMedia_messageExtendedMedia) {
                                TLRPC.MessageMedia media = ((TLGen_MessageExtendedMedia_messageExtendedMedia) extendedMedia).media;
                                result = getFileReferenceForMediaImpl(media, location, needReplacement, locationReplacement);
                            }
                            if (result != null) {
                                break;
                            }
                        }
                    } else if (message.rich_message != null) {
                        result = getFileReferenceForRichMessage(message.rich_message, location, needReplacement, locationReplacement);
                    } else if (message.media instanceof TLRPC.TL_messageMediaPoll) {
                        result = getFileReferenceForPoll((TLRPC.TL_messageMediaPoll) message.media, location, needReplacement, locationReplacement);
                    } else if (message.media != null) {
                        result = getFileReferenceForMediaImpl(message.media, location, needReplacement, locationReplacement);
                    } else if (message.action instanceof TLGen_MessageAction_messageActionChatEditPhoto || message.action instanceof TLGen_MessageAction_messageActionSuggestProfilePhoto) {
                        result = getFileReference(message.action.photo, location, needReplacement, locationReplacement);
                    }
                }
                if (result == null) {
                    getMessagesStorage().replaceMessageIfExists(res.messages.get(0), res.users, res.chats, true);
                    if (BuildVars.DEBUG_VERSION) {
                        FileLog.d("file ref not found in messages, replacing message");
                    }
                }
            } else {
                if (BuildVars.DEBUG_VERSION) {
                    FileLog.d("empty messages, file ref not found");
                }
            }
        } else if (response instanceof TLRPC.TL_help_premiumPromo) {
            TLRPC.TL_help_premiumPromo premiumPromo = (TLRPC.TL_help_premiumPromo) response;
            for (TLRPC.Document document : premiumPromo.videos) {
                result = getFileReference(document, null, location, needReplacement, locationReplacement);
                if (result != null) {
                    break;
                }
            }
        } else if (response instanceof TLGen_messages_AvailableReactions_availableReactions) {
            TLGen_messages_AvailableReactions_availableReactions availableReactions = (TLGen_messages_AvailableReactions_availableReactions) response;
            getMediaDataController().processLoadedReactions(availableReactions.reactions, availableReactions.hash, (int) (System.currentTimeMillis() / 1000), false);

            for (TLGen_AvailableReaction reaction : availableReactions.reactions) {
                result = getFileReference(reaction.static_icon, null, location, needReplacement, locationReplacement);
                if (result != null) {
                    break;
                }
                result = getFileReference(reaction.appear_animation, null, location, needReplacement, locationReplacement);
                if (result != null) {
                    break;
                }
                result = getFileReference(reaction.select_animation, null, location, needReplacement, locationReplacement);
                if (result != null) {
                    break;
                }
                result = getFileReference(reaction.activate_animation, null, location, needReplacement, locationReplacement);
                if (result != null) {
                    break;
                }
                result = getFileReference(reaction.effect_animation, null, location, needReplacement, locationReplacement);
                if (result != null) {
                    break;
                }
                result = getFileReference(reaction.around_animation, null, location, needReplacement, locationReplacement);
                if (result != null) {
                    break;
                }
                result = getFileReference(reaction.center_icon, null, location, needReplacement, locationReplacement);
                if (result != null) {
                    break;
                }
            }
        } else if (response instanceof TLGen_users_UserFull) {
            TLGen_users_UserFull usersFull = (TLGen_users_UserFull) response;
            getMessagesController().putUsers(usersFull.users, false);
            getMessagesController().putChats(usersFull.chats, false);
            TLGen_UserFull userFull = usersFull.full_user;
            TLGen_BotInfo botInfo = userFull.bot_info;
            if (botInfo != null) {
                getMessagesStorage().updateUserInfo(userFull, true);
                if (result == null) {
                    result = getFileReference(botInfo.description_document, null, location, needReplacement, locationReplacement);
                }
                if (result == null) {
                    result = getFileReference(botInfo.description_photo, location, needReplacement, locationReplacement);
                }
            }
        } else if (response instanceof TLGen_AttachMenuBotsBot) {
            TLGen_AttachMenuBot bot = ((TLGen_AttachMenuBotsBot) response).bot;
            for (TLGen_AttachMenuBotIcon icon : bot.icons) {
                result = getFileReference(icon.icon, null, location, needReplacement, locationReplacement);
                if (result != null) {
                    break;
                }
            }
        } else if (response instanceof TLGen_help_AppUpdate_appUpdate) {
            TLGen_help_AppUpdate_appUpdate appUpdate = (TLGen_help_AppUpdate_appUpdate) response;
            try {
                SharedConfig.pendingAppUpdate = appUpdate;
                SharedConfig.saveConfig();
            } catch (Exception e) {
                FileLog.e(e);
            }
            try {
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateAvailable);
            } catch (Exception e) {
                FileLog.e(e);
            }
            try {
                if (appUpdate.document != null) {
                    result = appUpdate.document.file_reference;
                    TLGen_InputFileLocation_inputDocumentFileLocation location2 = new TLGen_InputFileLocation_inputDocumentFileLocation();
                    location2.id = appUpdate.document.id;
                    location2.access_hash = appUpdate.document.access_hash;
                    location2.file_reference = appUpdate.document.file_reference;
                    location2.thumb_size = "";
                    locationReplacement = new TLGen_InputFileLocation[1];
                    locationReplacement[0] = location2;
                }
            } catch (Exception e) {
                result = null;
                FileLog.e(e);
            }
            if (result == null) {
                result = getFileReference(appUpdate.document, null, location, needReplacement, locationReplacement);
            }
            if (result == null) {
                result = getFileReference(appUpdate.sticker, null, location, needReplacement, locationReplacement);
            }
        } else if (response instanceof TLGen_messages_WebPage) {
            TLGen_messages_WebPage res = (TLGen_messages_WebPage) response;
            getMessagesController().putChats(res.chats, false);
            getMessagesController().putUsers(res.users, false);
            result = getFileReference(res.webpage, location, needReplacement, locationReplacement);
        } else if (response instanceof TLGen_WebPage) {
            result = getFileReference((TLGen_WebPage) response, location, needReplacement, locationReplacement);
        } else if (response instanceof TLGen_account_WallPapers_wallPapers) {
            TLGen_account_WallPapers_wallPapers accountWallPapers = (TLGen_account_WallPapers_wallPapers) response;
            for (int i = 0, size10 = accountWallPapers.wallpapers.size(); i < size10; i++) {
                result = getFileReference(((TLGen_WallPaper) accountWallPapers.wallpapers.get(i)).document, null, location, needReplacement, locationReplacement);
                if (result != null) {
                    break;
                }
            }
        } else if (response instanceof TLGen_WallPaper_wallPaper) {
            TLGen_WallPaper_wallPaper wallPaper = (TLGen_WallPaper_wallPaper) response;
            result = getFileReference(wallPaper.document, null, location, needReplacement, locationReplacement);
        } else if (response instanceof TLRPC.TL_theme) {
            TLRPC.TL_theme theme = (TLRPC.TL_theme) response;
            result = getFileReference(theme.document, null, location, needReplacement, locationReplacement);
        } else if (response instanceof Vector) {
            Vector vector = (Vector) response;
            if (!vector.objects.isEmpty()) {
                for (int i = 0, size10 = vector.objects.size(); i < size10; i++) {
                    Object object = vector.objects.get(i);
                    if (object instanceof TLGen_TranscriptionModel) { // [DICTATION]
                        result = getFileReference(((TLGen_TranscriptionModel) object).document, null, location, needReplacement, locationReplacement);
                    } else if (object instanceof TLGen_User) {
                        TLGen_User user = (TLGen_User) object;
                        result = getFileReference(user, location, needReplacement, locationReplacement);
                    } else if (object instanceof TLGen_Chat) {
                        TLGen_Chat chat = (TLGen_Chat) object;
                        result = getFileReference(chat, location, needReplacement, locationReplacement);
                    }
                    if (result != null) {
                        break;
                    }
                }
            }
        } else if (response instanceof TLGen_messages_Chats_chats) {
            TLGen_messages_Chats_chats res = (TLGen_messages_Chats_chats) response;
            if (!res.chats.isEmpty()) {
                for (int i = 0, size10 = res.chats.size(); i < size10; i++) {
                    TLGen_Chat chat = res.chats.get(i);
                    result = getFileReference(chat, location, needReplacement, locationReplacement);
                    if (result != null) {
                        break;
                    }
                }
            }
        } else if (response instanceof TLGen_messages_SavedGifs_savedGifs) {
            TLGen_messages_SavedGifs_savedGifs savedGifs = (TLGen_messages_SavedGifs_savedGifs) response;
            for (int b = 0, size2 = savedGifs.gifs.size(); b < size2; b++) {
                result = getFileReference(savedGifs.gifs.get(b), null, location, needReplacement, locationReplacement);
                if (result != null) {
                    break;
                }
            }
        } else if (response instanceof TLRPC.TL_messages_stickerSet) {
            TLRPC.TL_messages_stickerSet stickerSet = (TLRPC.TL_messages_stickerSet) response;
            if (result == null) {
                for (int b = 0, size2 = stickerSet.documents.size(); b < size2; b++) {
                    result = getFileReference(stickerSet.documents.get(b), null, location, needReplacement, locationReplacement);
                    if (result != null) {
                        break;
                    }
                }
            }
        } else if (response instanceof TLGen_messages_RecentStickers_recentStickers) {
            TLGen_messages_RecentStickers_recentStickers recentStickers = (TLGen_messages_RecentStickers_recentStickers) response;
            for (int b = 0, size2 = recentStickers.stickers.size(); b < size2; b++) {
                result = getFileReference(recentStickers.stickers.get(b), null, location, needReplacement, locationReplacement);
                if (result != null) {
                    break;
                }
            }
        } else if (response instanceof TLGen_messages_FavedStickers_favedStickers) {
            TLGen_messages_FavedStickers_favedStickers favedStickers = (TLGen_messages_FavedStickers_favedStickers) response;
            for (int b = 0, size2 = favedStickers.stickers.size(); b < size2; b++) {
                result = getFileReference(favedStickers.stickers.get(b), null, location, needReplacement, locationReplacement);
                if (result != null) {
                    break;
                }
            }
        } else if (response instanceof TLGen_photos_Photos) {
            TLGen_photos_Photos res = (TLGen_photos_Photos) response;
            for (int b = 0, size = res.photos.size(); b < size; b++) {
                result = getFileReference(res.photos.get(b), location, needReplacement, locationReplacement);
                if (result != null) {
                    break;
                }
            }
        } else if (response instanceof TLGen_stories_Stories) {
            TLGen_stories_Stories stories = (TLGen_stories_Stories) response;
            TL_stories.StoryItem newStoryItem = null;
            if (!stories.stories.isEmpty()) {
                TL_stories.StoryItem storyItem = stories.stories.get(0);
                if (storyItem.media != null) {
                    newStoryItem = storyItem;
                    if (result == null && storyItem.media.photo != null) {
                        result = getFileReference(storyItem.media.photo, location, needReplacement, locationReplacement);
                    }
                    if (result == null && storyItem.media.video_cover != null) {
                        result = getFileReference(storyItem.media.video_cover, location, needReplacement, locationReplacement);
                    }
                    if (result == null && storyItem.media.document != null) {
                        result = getFileReference(storyItem.media.document, storyItem.media.alt_documents, location, needReplacement, locationReplacement);
                    }
                }
            }
            Object arg = args[1];
            if (arg instanceof FileLoadOperation) {
                FileLoadOperation operation = (FileLoadOperation) args[1];
                if (operation.parentObject instanceof TL_stories.StoryItem) {
                    TL_stories.StoryItem storyItem = (TL_stories.StoryItem) operation.parentObject;
                    if (newStoryItem == null) {
                        TLGen_Update_updateStory story = new TLGen_Update_updateStory();
                        story.peer = getMessagesController().getPeer(storyItem.dialogId);
                        story.story = new TL_stories.TL_storyItemDeleted();
                        story.story.id = storyItem.id;
                        ArrayList<TLGen_Update> updates = new ArrayList<>();
                        updates.add(story);
                        getMessagesController().processUpdateArray(updates, null, null, false, 0);
                    } else {
                        TLGen_User user = getMessagesController().getUser(storyItem.dialogId);
                        if (user != null && user.contact) {
                            MessagesController.getInstance(currentAccount).getStoriesController().getStoriesStorage().updateStoryItem(storyItem.dialogId, newStoryItem);
                        }
                    }
                    if (newStoryItem != null && result == null) {
                        TLGen_Update_updateStory updateStory = new TLGen_Update_updateStory();
                        updateStory.peer = MessagesController.getInstance(currentAccount).getPeer(storyItem.dialogId);
                        updateStory.story = newStoryItem;
                        ArrayList<TLGen_Update> updates = new ArrayList<>();
                        updates.add(updateStory);
                        MessagesController.getInstance(currentAccount).processUpdateArray(updates, null, null, false, 0);
                    }
                }
            }
        }
        if (result == null) {
            return null;
        }
        return new Pair<>(result, locationReplacement == null || locationReplacement[0] == null ? null : locationReplacement[0]);
    }

    private byte[] getFileReferenceForPoll(TLRPC.TL_messageMediaPoll mediaPoll, TLGen_InputFileLocation location, boolean[] needReplacement, TLGen_InputFileLocation[] locationReplacement) {
        if (mediaPoll == null) {
            return null;
        }

        byte[] result = getFileReferenceForMediaImpl(mediaPoll.attached_media, location, needReplacement, locationReplacement);
        if (result == null && mediaPoll.results != null && mediaPoll.results.solution_media != null) {
            result = getFileReferenceForMediaImpl(mediaPoll.results.solution_media, location, needReplacement, locationReplacement);
        }
        if (result == null && mediaPoll.poll.answers != null) {
            for (TLRPC.PollAnswer answer : mediaPoll.poll.answers) {
                result = getFileReferenceForMediaImpl(answer.media, location, needReplacement, locationReplacement);
                if (result != null) {
                    break;
                }
            }
        }

        return result;
    }

    private byte[] getFileReferenceForRichMessage(TLGen_RichMessage richMessage, TLGen_InputFileLocation location, boolean[] needReplacement, TLGen_InputFileLocation[] locationReplacement) {
        if (richMessage == null) return null;
        byte[] result = null;
        for (TLRPC.Photo photo : richMessage.photos) {
            result = getFileReference(photo, location, needReplacement, locationReplacement);
            if (result != null) return result;
        }
        for (TLRPC.Document document : richMessage.documents) {
            result = getFileReference(document, null, location, needReplacement, locationReplacement);
            if (result != null) return result;
        }
        return result;
    }

    private byte[] getFileReferenceForMediaImpl(TLRPC.MessageMedia media, TLGen_InputFileLocation location, boolean[] needReplacement, TLGen_InputFileLocation[] locationReplacement) {
        if (media == null) {
            return null;
        }

        byte[] result = null;
        if (media.document != null) {
            result = getFileReference(media.document, media.alt_documents, location, needReplacement, locationReplacement);
        } else if (media.game != null) {
            result = getFileReference(media.game.document, null, location, needReplacement, locationReplacement);
            if (result == null) {
                result = getFileReference(media.game.photo, location, needReplacement, locationReplacement);
            }
        } else if (media.photo != null) {
            result = getFileReference(media.photo, location, needReplacement, locationReplacement);
        } else if (media.webpage != null) {
            result = getFileReference(media.webpage, location, needReplacement, locationReplacement);
        }
        if (result == null && media.video_cover != null) {
            result = getFileReference(media.video_cover, location, needReplacement, locationReplacement);
        }

        return result;
    }

    @SuppressWarnings("unchecked")
    private boolean updateFileReferenceFromCache(byte[] file_reference, TLGen_InputFileLocation locationReplacement, TLGen_InputFileLocation location, String locationKey, Object... args) {
        if (args[0] instanceof TL_stories.TL_storyItem) {
            TL_stories.TL_storyItem storyItem = (TL_stories.TL_storyItem) args[0];
            storyItem.media.document.file_reference = file_reference;
            return true;
        } else if (args[0] instanceof TLGen_InputSingleMedia) {
            return false;
        } else if (args.length >= 2 && args[1] instanceof TLRPC.TL_messages_sendMedia && ((TLRPC.TL_messages_sendMedia) args[1]).media instanceof TLRPC.TL_inputMediaPaidMedia && (args[0] instanceof TLRPC.TL_inputMediaPhoto || args[0] instanceof TLRPC.TL_inputMediaDocument)) {
            return false;
        } else if (args.length >= 2 && args[1] instanceof TLRPC.TL_messages_sendMedia && ((TLRPC.TL_messages_sendMedia) args[1]).media instanceof TLRPC.TL_inputMediaPoll && (args[0] instanceof TLRPC.TL_inputMediaPhoto || args[0] instanceof TLRPC.TL_inputMediaDocument)) {
            return false;
        } else if (args.length >= 2 && args[1] instanceof TLMethod_ephemeral_sendMessage && ((TLMethod_ephemeral_sendMessage) args[1]).media instanceof TLRPC.TL_inputMediaPaidMedia && (args[0] instanceof TLRPC.TL_inputMediaPhoto || args[0] instanceof TLRPC.TL_inputMediaDocument)) {
            return false;
        } else if (args.length >= 2 && args[1] instanceof TLMethod_ephemeral_sendMessage && ((TLMethod_ephemeral_sendMessage) args[1]).media instanceof TLRPC.TL_inputMediaPoll && (args[0] instanceof TLRPC.TL_inputMediaPhoto || args[0] instanceof TLRPC.TL_inputMediaDocument)) {
            return false;
        } else if (args[0] instanceof TLRPC.TL_messages_sendMedia) {
            TLRPC.TL_messages_sendMedia req = (TLRPC.TL_messages_sendMedia) args[0];
            if (req.media instanceof TLRPC.TL_inputMediaDocument) {
                TLRPC.TL_inputMediaDocument mediaDocument = (TLRPC.TL_inputMediaDocument) req.media;
                if (isSameReference(mediaDocument.id.file_reference, file_reference)) {
                    return false;
                }
                mediaDocument.id.file_reference = file_reference;
            } else if (req.media instanceof TLRPC.TL_inputMediaPhoto) {
                TLRPC.TL_inputMediaPhoto mediaPhoto = (TLRPC.TL_inputMediaPhoto) req.media;
                if (isSameReference(mediaPhoto.id.file_reference, file_reference)) {
                    return false;
                }
                mediaPhoto.id.file_reference = file_reference;
            }
        } else if (args[0] instanceof TLMethod_ephemeral_sendMessage) {
            TLMethod_ephemeral_sendMessage req = (TLMethod_ephemeral_sendMessage) args[0];
            if (req.media instanceof TLRPC.TL_inputMediaDocument) {
                TLRPC.TL_inputMediaDocument mediaDocument = (TLRPC.TL_inputMediaDocument) req.media;
                if (isSameReference(mediaDocument.id.file_reference, file_reference)) {
                    return false;
                }
                mediaDocument.id.file_reference = file_reference;
            } else if (req.media instanceof TLRPC.TL_inputMediaPhoto) {
                TLRPC.TL_inputMediaPhoto mediaPhoto = (TLRPC.TL_inputMediaPhoto) req.media;
                if (isSameReference(mediaPhoto.id.file_reference, file_reference)) {
                    return false;
                }
                mediaPhoto.id.file_reference = file_reference;
            }
        } else if (args[0] instanceof TLMethod_messages_editMessage) {
            TLMethod_messages_editMessage req = (TLMethod_messages_editMessage) args[0];
            if (req.media instanceof TLRPC.TL_inputMediaDocument) {
                TLRPC.TL_inputMediaDocument mediaDocument = (TLRPC.TL_inputMediaDocument) req.media;
                if (isSameReference(mediaDocument.id.file_reference, file_reference)) {
                    return false;
                }
                mediaDocument.id.file_reference = file_reference;
            } else if (req.media instanceof TLRPC.TL_inputMediaPhoto) {
                TLRPC.TL_inputMediaPhoto mediaPhoto = (TLRPC.TL_inputMediaPhoto) req.media;
                if (isSameReference(mediaPhoto.id.file_reference, file_reference)) {
                    return false;
                }
                mediaPhoto.id.file_reference = file_reference;
            }
        } else if (args[0] instanceof TLMethod_messages_addPollAnswer) {
            TLMethod_messages_addPollAnswer req = (TLMethod_messages_addPollAnswer) args[0];
            if (req.answer.input_media instanceof TLRPC.TL_inputMediaDocument) {
                TLRPC.TL_inputMediaDocument mediaDocument = (TLRPC.TL_inputMediaDocument) req.answer.input_media;
                if (isSameReference(mediaDocument.id.file_reference, file_reference)) {
                    return false;
                }
                mediaDocument.id.file_reference = file_reference;
            } else if (req.answer.input_media instanceof TLRPC.TL_inputMediaPhoto) {
                TLRPC.TL_inputMediaPhoto mediaPhoto = (TLRPC.TL_inputMediaPhoto) req.answer.input_media;
                if (isSameReference(mediaPhoto.id.file_reference, file_reference)) {
                    return false;
                }
                mediaPhoto.id.file_reference = file_reference;
            }
        } else if (args[0] instanceof TLMethod_messages_saveGif) {
            TLMethod_messages_saveGif req = (TLMethod_messages_saveGif) args[0];
            if (isSameReference(req.id.file_reference, file_reference)) {
                return false;
            }
            req.id.file_reference = file_reference;
        } else if (args[0] instanceof TLMethod_messages_saveRecentSticker) {
            TLMethod_messages_saveRecentSticker req = (TLMethod_messages_saveRecentSticker) args[0];
            if (isSameReference(req.id.file_reference, file_reference)) {
                return false;
            }
            req.id.file_reference = file_reference;
        } else if (args[0] instanceof TLMethod_stickers_addStickerToSet) {
            TLMethod_stickers_addStickerToSet req = (TLMethod_stickers_addStickerToSet) args[0];
            if (isSameReference(req.sticker.document.file_reference, file_reference)) {
                return false;
            }
            req.sticker.document.file_reference = file_reference;
        } else if (args[0] instanceof TLMethod_messages_faveSticker) {
            TLMethod_messages_faveSticker req = (TLMethod_messages_faveSticker) args[0];
            if (isSameReference(req.id.file_reference, file_reference)) {
                return false;
            }
            req.id.file_reference = file_reference;
        } else if (args[0] instanceof TLMethod_messages_getAttachedStickers) {
            TLMethod_messages_getAttachedStickers req = (TLMethod_messages_getAttachedStickers) args[0];
            if (req.media instanceof TLGen_InputStickeredMedia_inputStickeredMediaDocument) {
                TLGen_InputStickeredMedia_inputStickeredMediaDocument mediaDocument = (TLGen_InputStickeredMedia_inputStickeredMediaDocument) req.media;
                if (isSameReference(mediaDocument.id.file_reference, file_reference)) {
                    return false;
                }
                mediaDocument.id.file_reference = file_reference;
            } else if (req.media instanceof TLGen_InputStickeredMedia_inputStickeredMediaPhoto) {
                TLGen_InputStickeredMedia_inputStickeredMediaPhoto mediaPhoto = (TLGen_InputStickeredMedia_inputStickeredMediaPhoto) req.media;
                if (isSameReference(mediaPhoto.id.file_reference, file_reference)) {
                    return false;
                }
                mediaPhoto.id.file_reference = file_reference;
            }
        } else if (args[1] instanceof FileLoadOperation) {
            FileLoadOperation fileLoadOperation = (FileLoadOperation) args[1];
            String oldRef = null;
            String newRef = null;
            if (locationReplacement != null) {
                if (isSameReference(fileLoadOperation.location.file_reference, locationReplacement.file_reference)) {
                    return false;
                }
                if (BuildVars.LOGS_ENABLED) {
                    oldRef = Utilities.bytesToHex(fileLoadOperation.location.file_reference);
                }
                fileLoadOperation.location = locationReplacement;
                if (BuildVars.LOGS_ENABLED) {
                    newRef = Utilities.bytesToHex(fileLoadOperation.location.file_reference);
                }
            } else {
                if (isSameReference(location.file_reference, file_reference)) {
                    return false;
                }
                if (BuildVars.LOGS_ENABLED) {
                    oldRef = Utilities.bytesToHex(fileLoadOperation.location.file_reference);
                }
                fileLoadOperation.location.file_reference = location.file_reference = file_reference;
                if (BuildVars.LOGS_ENABLED) {
                    newRef = Utilities.bytesToHex(fileLoadOperation.location.file_reference);
                }
            }
            if (BuildVars.LOGS_ENABLED) {
                FileLog.d("debug_loading: from fileref cache updated fileref from " + oldRef + " to " + newRef);
            }
        }
        return true;
    }

    private void cleanupCache() {
        if (Math.abs(SystemClock.elapsedRealtime() - lastCleanupTime) < 60 * 10 * 1000) {
            return;
        }
        lastCleanupTime = SystemClock.elapsedRealtime();

        ArrayList<String> keysToDelete = null;
        for (HashMap.Entry<String, CachedResult> entry : responseCache.entrySet()) {
            CachedResult cachedResult = entry.getValue();
            if (Math.abs(System.currentTimeMillis() - cachedResult.firstQueryTime) >= 60 * 1000) {
                if (keysToDelete == null) {
                    keysToDelete = new ArrayList<>();
                }
                keysToDelete.add(entry.getKey());
            }
        }
        if (keysToDelete != null) {
            for (int a = 0, size = keysToDelete.size(); a < size; a++) {
                responseCache.remove(keysToDelete.get(a));
            }
        }
    }

    public boolean applyCachedFileReference(Object parentObject, Object... args) {
        final Pair<TLGen_InputFileLocation, String> locationAndKey = getLocationAndKey(parentObject, args);
        if (locationAndKey == null) {
            return false;
        }
        final TLGen_InputFileLocation location = locationAndKey.first;
        final String locationKey = locationAndKey.second;
        final String parentKey = getKeyForParentObject(parentObject);
        if (parentKey == null) {
            return false;
        }

        String cacheKey = locationKey;
        if (parentObject instanceof String) {
            String string = (String) parentObject;
            if ("wallpaper".equals(string)) {
                cacheKey = "wallpaper";
            } else if (string.startsWith("gif")) {
                cacheKey = "gif";
            } else if ("recent".equals(string)) {
                cacheKey = "recent";
            } else if ("fav".equals(string)) {
                cacheKey = "fav";
            } else if ("update".equals(string)) {
                cacheKey = "update";
            } else if ("speech_model".equals(string)) { // [DICTATION] the speech models' list
                cacheKey = "speech_model";
            }
        }

        CachedResult cachedResult = getCachedResponse(cacheKey);
        if (cachedResult != null) {
            Pair<byte[], TLGen_InputFileLocation> result = getFileReferenceFromResponse(location, locationKey, parentKey, cachedResult.response, args);
            if (result != null) {
                return updateFileReferenceFromCache(result.first, result.second, location, locationKey, args);
            }
        }

        cachedResult = getCachedResponse(parentKey);
        if (cachedResult != null) {
            Pair<byte[], TLGen_InputFileLocation> result = getFileReferenceFromResponse(location, parentKey, null, cachedResult.response, args);
            if (result != null) {
                return updateFileReferenceFromCache(result.first, result.second, location, parentKey, args);
            }
        }

        return false;
    }

    private CachedResult getCachedResponse(String key) {
        CachedResult cachedResult = responseCache.get(key);
        if (cachedResult != null && Math.abs(System.currentTimeMillis() - cachedResult.firstQueryTime) >= 60 * 1000) {
            responseCache.remove(key);
            cachedResult = null;
        }
        return cachedResult;
    }

    private void putReponseToCache(String key, TLObject response) {
        CachedResult cachedResult = responseCache.get(key);
        if (cachedResult == null) {
            cachedResult = new CachedResult();
            cachedResult.response = response;
            cachedResult.firstQueryTime = System.currentTimeMillis();
            responseCache.put(key, cachedResult);
        }
    }

    private byte[] getFileReference(TLRPC.Document document, ArrayList<TLRPC.Document> alt_documents, TLGen_InputFileLocation location, boolean[] needReplacement, TLGen_InputFileLocation[] replacement) {
        if (document == null || location == null) {
            return null;
        }
        if (location instanceof TLGen_InputFileLocation_inputDocumentFileLocation) {
            if (document.id == location.id) {
                if (needReplacement != null && replacement != null && document.access_hash != location.access_hash) {
                    // a file reference only works with the access hash it was issued for: when the refreshed document
                    // has another one (the old location came from a stale cache), the whole location is replaced
                    final TLGen_InputFileLocation_inputDocumentFileLocation newLocation = new TLGen_InputFileLocation_inputDocumentFileLocation();
                    newLocation.id = document.id;
                    newLocation.access_hash = document.access_hash;
                    newLocation.file_reference = document.file_reference;
                    newLocation.thumb_size = location.thumb_size;
                    replacement[0] = newLocation;
                    needReplacement[0] = true;
                }
                return document.file_reference;
            }
        } else {
            for (int a = 0, size = document.thumbs.size(); a < size; a++) {
                TLRPC.PhotoSize photoSize = document.thumbs.get(a);
                byte[] result = getFileReference(photoSize, location, needReplacement);
                if (needReplacement != null && needReplacement[0]) {
                    replacement[0] = new TLGen_InputFileLocation_inputDocumentFileLocation();
                    replacement[0].id = document.id;
                    replacement[0].volume_id = location.volume_id;
                    replacement[0].local_id = location.local_id;
                    replacement[0].access_hash = document.access_hash;
                    replacement[0].file_reference = document.file_reference;
                    replacement[0].thumb_size = photoSize.type;
                    return document.file_reference;
                }
                if (result != null) {
                    return result;
                }
            }
        }
        if (alt_documents != null) {
            byte[] result = null;
            for (int i = 0; i < alt_documents.size(); ++i) {
                if ((result = getFileReference(alt_documents.get(i), null, location, needReplacement, replacement)) != null) {
                    return result;
                }
            }
        }
        return null;
    }

    private boolean getPeerReferenceReplacement(TLGen_User user, TLGen_Chat chat, boolean big, TLGen_InputFileLocation location, TLGen_InputFileLocation[] replacement, boolean[] needReplacement) {
        if (needReplacement != null && needReplacement[0]) {
            final TLGen_InputFileLocation_inputPeerPhotoFileLocation inputPeerPhotoFileLocation = new TLGen_InputFileLocation_inputPeerPhotoFileLocation();
            inputPeerPhotoFileLocation.id = location.volume_id;
            inputPeerPhotoFileLocation.volume_id = location.volume_id;
            inputPeerPhotoFileLocation.local_id = location.local_id;
            inputPeerPhotoFileLocation.big = big;
            final TLGen_InputPeer peer;
            if (user != null) {
                if (user.access_hash == 0 && user.fromMessageId != 0 && user.fromMessageDialogId != 0) {
                    final TLGen_InputPeer_inputPeerUserFromMessage inputPeerUserFromMessage = new TLGen_InputPeer_inputPeerUserFromMessage();
                    inputPeerUserFromMessage.user_id = user.id;
                    inputPeerUserFromMessage.peer = getMessagesController().getInputPeer(user.fromMessageDialogId);
                    inputPeerUserFromMessage.msg_id = user.fromMessageId;
                    inputPeerPhotoFileLocation.photo_id = user.photo.photo_id;
                    peer = inputPeerUserFromMessage;
                } else {
                    final TLGen_InputPeer_inputPeerUser inputPeerUser = new TLGen_InputPeer_inputPeerUser();
                    inputPeerUser.user_id = user.id;
                    inputPeerUser.access_hash = user.access_hash;
                    inputPeerPhotoFileLocation.photo_id = user.photo.photo_id;
                    peer = inputPeerUser;
                }
            } else {
                if (ChatObject.isChannel(chat)) {
                    if (chat.access_hash == 0 && chat.fromMessageDialogId != 0 && chat.fromMessageId != 0) {
                        final TLGen_InputPeer_inputPeerChannelFromMessage inputPeerChannelFromMessage = new TLGen_InputPeer_inputPeerChannelFromMessage();
                        inputPeerChannelFromMessage.channel_id = chat.id;
                        inputPeerChannelFromMessage.peer = getMessagesController().getInputPeer(chat.fromMessageDialogId);
                        inputPeerChannelFromMessage.msg_id = chat.fromMessageId;
                        peer = inputPeerChannelFromMessage;
                    } else {
                        final TLGen_InputPeer_inputPeerChannel inputPeerChannel = new TLGen_InputPeer_inputPeerChannel();
                        inputPeerChannel.channel_id = chat.id;
                        inputPeerChannel.access_hash = chat.access_hash;
                        peer = inputPeerChannel;
                    }
                } else {
                    final TLGen_InputPeer_inputPeerChat inputPeerChat = new TLGen_InputPeer_inputPeerChat();
                    inputPeerChat.chat_id = chat.id;
                    peer = inputPeerChat;
                }
                inputPeerPhotoFileLocation.photo_id = chat.photo.photo_id;
            }
            inputPeerPhotoFileLocation.peer = peer;
            replacement[0] = inputPeerPhotoFileLocation;
            return true;
        }
        return false;
    }

    private byte[] getFileReference(TLGen_User user, TLGen_InputFileLocation location, boolean[] needReplacement, TLGen_InputFileLocation[] replacement) {
        if (user == null || user.photo == null || !(location instanceof TLGen_InputFileLocation_inputFileLocation)) {
            return null;
        }
        byte[] result = getFileReference(user.photo.photo_small, location, needReplacement);
        if (getPeerReferenceReplacement(user, null, false, location, replacement, needReplacement)) {
            return new byte[0];
        }
        if (result == null) {
            result = getFileReference(user.photo.photo_big, location, needReplacement);
            if (getPeerReferenceReplacement(user, null, true, location, replacement, needReplacement)) {
                return new byte[0];
            }
        }
        return result;
    }

    private byte[] getFileReference(TLGen_Chat chat, TLGen_InputFileLocation location, boolean[] needReplacement, TLGen_InputFileLocation[] replacement) {
        if (chat == null || chat.photo == null || !(location instanceof TLGen_InputFileLocation_inputFileLocation) && !(location instanceof TLGen_InputFileLocation_inputPeerPhotoFileLocation)) {
            return null;
        }
        if (location instanceof TLGen_InputFileLocation_inputPeerPhotoFileLocation) {
            needReplacement[0] = true;
            if (getPeerReferenceReplacement(null, chat, false, location, replacement, needReplacement)) {
                return new byte[0];
            }
            return null;
        } else {
            byte[] result = getFileReference(chat.photo.photo_small, location, needReplacement);
            if (getPeerReferenceReplacement(null, chat, false, location, replacement, needReplacement)) {
                return new byte[0];
            }
            if (result == null) {
                result = getFileReference(chat.photo.photo_big, location, needReplacement);
                if (getPeerReferenceReplacement(null, chat, true, location, replacement, needReplacement)) {
                    return new byte[0];
                }
            }
            return result;
        }
    }

    private byte[] getFileReference(TLRPC.Photo photo, TLGen_InputFileLocation location, boolean[] needReplacement, TLGen_InputFileLocation[] replacement) {
        if (photo == null) {
            return null;
        }
        if (location instanceof TLGen_InputFileLocation_inputPhotoFileLocation) {
            return photo.id == location.id ? photo.file_reference : null;
        } else if (location instanceof TLGen_InputFileLocation_inputFileLocation) {
            for (int a = 0, size = photo.sizes.size(); a < size; a++) {
                TLRPC.PhotoSize photoSize = photo.sizes.get(a);
                byte[] result = getFileReference(photoSize, location, needReplacement);
                if (needReplacement != null && needReplacement[0]) {
                    replacement[0] = new TLGen_InputFileLocation_inputPhotoFileLocation();
                    replacement[0].id = photo.id;
                    replacement[0].volume_id = location.volume_id;
                    replacement[0].local_id = location.local_id;
                    replacement[0].access_hash = photo.access_hash;
                    replacement[0].file_reference = photo.file_reference;
                    replacement[0].thumb_size = photoSize.type;
                    return photo.file_reference;
                }
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }

    private byte[] getFileReference(TLRPC.PhotoSize photoSize, TLGen_InputFileLocation location, boolean[] needReplacement) {
        if (photoSize == null || !(location instanceof TLGen_InputFileLocation_inputFileLocation)) {
            return null;
        }
        return getFileReference(photoSize.location, location, needReplacement);
    }

    private byte[] getFileReference(TLRPC.FileLocation fileLocation, TLGen_InputFileLocation location, boolean[] needReplacement) {
        if (fileLocation == null || !(location instanceof TLGen_InputFileLocation_inputFileLocation)) {
            return null;
        }
        if (fileLocation.local_id == location.local_id && fileLocation.volume_id == location.volume_id) {
            if (fileLocation.file_reference == null && needReplacement != null) {
                needReplacement[0] = true;
            }
            return fileLocation.file_reference;
        }
        return null;
    }

    private byte[] getFileReference(TLGen_WebPage webpage, TLGen_InputFileLocation location, boolean[] needReplacement, TLGen_InputFileLocation[] replacement) {
        byte[] result = getFileReference(webpage.document, null, location, needReplacement, replacement);
        if (result != null) {
            return result;
        }
        result = getFileReference(webpage.photo, location, needReplacement, replacement);
        if (result != null) {
            return result;
        }
        if (!webpage.attributes.isEmpty()) {
            for (int a = 0, size1 = webpage.attributes.size(); a < size1; a++) {
                TLRPC.WebPageAttribute attribute_ = webpage.attributes.get(a);
                if (!(attribute_ instanceof TLRPC.TL_webPageAttributeTheme)) {
                    continue;
                }
                TLRPC.TL_webPageAttributeTheme attribute = (TLRPC.TL_webPageAttributeTheme) attribute_;
                for (int b = 0, size2 = attribute.documents.size(); b < size2; b++) {
                    result = getFileReference(attribute.documents.get(b), null, location, needReplacement, replacement);
                    if (result != null) {
                        return result;
                    }
                }
            }
        }
        if (webpage.cached_page != null) {
            for (int b = 0, size2 = webpage.cached_page.documents.size(); b < size2; b++) {
                result = getFileReference(webpage.cached_page.documents.get(b), null, location, needReplacement, replacement);
                if (result != null) {
                    return result;
                }
            }
            for (int b = 0, size2 = webpage.cached_page.photos.size(); b < size2; b++) {
                result = getFileReference(webpage.cached_page.photos.get(b), location, needReplacement, replacement);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }

    public static boolean isFileRefError(String error) {
        return (
            "FILEREF_EXPIRED".equals(error) ||
            "FILE_REFERENCE_EXPIRED".equals(error) ||
            "FILE_REFERENCE_EMPTY".equals(error) ||
            error != null && error.startsWith("FILE_REFERENCE_")
        );
    }

    public static int getFileRefErrorIndex(String error) {
        if (error == null) return -1;
        if (!error.startsWith("FILE_REFERENCE_") || !error.endsWith("_EXPIRED")) return -1;
        try {
            return Integer.parseInt(error.substring("FILE_REFERENCE_".length(), error.length() - "_EXPIRED".length()));
        } catch (Exception e) {
            return -1;
        }
    }

    public static boolean isFileRefErrorCover(String error) {
        return error != null && isFileRefError(error) && error.endsWith("COVER_EXPIRED");
    }
}
