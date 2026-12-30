package org.telegram.messenger.utils;

import android.util.SparseIntArray;

import androidx.annotation.Nullable;
import androidx.collection.LongSparseArray;

import org.telegram.messenger.BaseController;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLMethod;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class EphemeralMessagesHelper extends BaseController {
    public static TLGen_EphemeralMessage convertFakeDefaultToEphemeral(TLRPC.Message message, int topicId) {
        TLGen_EphemeralMessage_ephemeralMessage ephemeralMessage = new TLGen_EphemeralMessage_ephemeralMessage();
        ephemeralMessage.out = message.out;
        ephemeralMessage.invert_media = message.invert_media;
        ephemeralMessage.noforwards = message.noforwards;
        ephemeralMessage.id = MessageObject.ephemeralMessageIdUnpack(message.id);
        ephemeralMessage.from_id = message.from_id;
        ephemeralMessage.peer_id = message.peer_id;
        ephemeralMessage.receiver_id = message.ephemeralReceiverBotId;
        if (topicId != 0) {
            ephemeralMessage.top_msg_id = topicId;
            ephemeralMessage.flags |= TLObject.FLAG_1;
        }
        ephemeralMessage.date = message.date;
        ephemeralMessage.message = message.message;
        ephemeralMessage.transcribed = message.transcribed;
        ephemeralMessage.transcription_timestamps = message.transcription_timestamps;
        ephemeralMessage.entities = message.entities;
        ephemeralMessage.media = message.media;
        ephemeralMessage.reply_markup = message.reply_markup;
        ephemeralMessage.reply_to = message.reply_to;
        ephemeralMessage.rich_message = message.rich_message;
        ephemeralMessage.via_bot_id = message.via_bot_id;
        ephemeralMessage.anchor_msg_id = message.ephemeralAnchorMsgId;
        return ephemeralMessage;
    }

    public static TLRPC.TL_message convertEphemeralToFakeDefault(TLGen_EphemeralMessage ephemeralMessage) {
        TLRPC.TL_message message = new TLRPC.TL_message();
        message.out = ephemeralMessage.out;
        message.id = MessageObject.ephemeralMessageIdPack(ephemeralMessage.id);

        if (ephemeralMessage.from_id != null) {
            message.from_id = ephemeralMessage.from_id;
            message.flags |= TLObject.FLAG_8;
        }
        message.peer_id = ephemeralMessage.peer_id;
        message.ephemeralAnchorMsgId = ephemeralMessage.anchor_msg_id;
        if (ephemeralMessage.welcome || ephemeralMessage.anchor_msg_id != 0) {
            message.ephemeralReceiverBotId = -1;
        } else {
            message.ephemeralReceiverBotId = ephemeralMessage.receiver_id;
        }
        message.date = ephemeralMessage.date;
        message.message = ephemeralMessage.message;
        message.transcribed = ephemeralMessage.transcribed;
        message.transcription_timestamps = ephemeralMessage.transcription_timestamps;

        if (ephemeralMessage.noforwards) {
            message.noforwards = true;
            message.flags |= TLObject.FLAG_26;
        }
        if (ephemeralMessage.invert_media) {
            message.invert_media = true;
            message.flags |= TLObject.FLAG_27;
        }
        if (ephemeralMessage.rich_message != null) {
            message.rich_message = ephemeralMessage.rich_message;
            message.flags2 |= TLObject.FLAG_13;
        }
        if (ephemeralMessage.entities != null && !ephemeralMessage.entities.isEmpty()) {
            message.entities = ephemeralMessage.entities;
            message.flags |= TLObject.FLAG_7;
        }
        if (ephemeralMessage.media != null && ephemeralMessage.rich_message == null) {
            message.media = ephemeralMessage.media;
            message.flags |= TLObject.FLAG_9;
        }
        if (ephemeralMessage.reply_markup != null) {
            message.reply_markup = ephemeralMessage.reply_markup;
            message.flags |= TLObject.FLAG_6;
        }
        if (ephemeralMessage.via_bot_id != 0) {
            message.via_bot_id = ephemeralMessage.via_bot_id;
            message.flags |= TLObject.FLAG_11;
        }
        if (ephemeralMessage.reply_to != null) {
            message.reply_to = TLObject.deepCopy(ephemeralMessage.reply_to, TLRPC.MessageReplyHeader::TLdeserialize);
            if (ephemeralMessage.reply_to.reply_to_ephemeral) {
                if (message.reply_to.reply_to_msg_id != 0) {
                    message.reply_to.reply_to_msg_id = MessageObject.ephemeralMessageIdPack(message.reply_to.reply_to_msg_id);
                    message.reply_to.reply_to_msg_id |= TLObject.FLAG_4;
                }
            }
            if (message.reply_to.reply_to_top_id == 0 && ephemeralMessage.top_msg_id != 0) {
                message.reply_to.reply_to_top_id = ephemeralMessage.top_msg_id;
                message.reply_to.forum_topic = true;
                message.reply_to.flags |= TLObject.FLAG_1;
            }
            message.flags |= TLObject.FLAG_3;
        } else if (ephemeralMessage.top_msg_id != 0) {
            message.reply_to = new TLRPC.TL_messageReplyHeader();
            message.reply_to.reply_to_top_id = ephemeralMessage.top_msg_id;
            message.reply_to.forum_topic = true;
            message.reply_to.flags |= TLObject.FLAG_1;
            message.flags |= TLObject.FLAG_3;
        }

        MessageObject.getDialogId(message);

        return message;
    }






    public boolean beforeSendingFinalRequest(TLMethod<?> req, MessageObject msg, Utilities.Callback<TLMethod<?>> send) {
        return beforeSendingFinalRequest(req, Collections.singletonList(msg), send);
    }

    public boolean beforeSendingFinalRequest(TLMethod<?> req, List<MessageObject> messages, Utilities.Callback<TLMethod<?>> send) {
        if (messages == null || messages.isEmpty()) return true;
        if (req instanceof TLMethod_ephemeral_sendMessage) {
            return true;
        }

        if (req instanceof TLRPC.TL_messages_sendMessage) {
            final TLRPC.TL_messages_sendMessage request = (TLRPC.TL_messages_sendMessage) req;
            if (request.ephemeralReceiverBotId != 0) {
                TLMethod_ephemeral_sendMessage newRequest = new TLMethod_ephemeral_sendMessage();
                newRequest.peer = request.peer;
                if (request.ephemeralReceiverBotId == -1) {
                    newRequest.receiver_id = new TLGen_InputUser_inputUserEmpty();
                    newRequest.welcome = true;
                } else {
                    newRequest.receiver_id = getMessagesController().getInputUser(request.ephemeralReceiverBotId);
                }
                newRequest.query_id = 0; // ?
                newRequest.message = request.message;
                newRequest.entities = request.entities;
                newRequest.media = null;
                newRequest.reply_markup = request.reply_markup;
                newRequest.rich_message = request.rich_message;
                newRequest.random_id = request.random_id;
                newRequest.reply_to = applyReplyTo(request.reply_to);
                newRequest.rich_message = request.rich_message;
                newRequest.invert_media = request.invert_media;

                send.run(newRequest);
                return false;
            } else {
                final long dialogId = DialogObject.getPeerDialogId(request.peer);
                if (dialogId < 0) {
                    TLGen_ChatFull chatFull = getMessagesController().getChatFull(-dialogId);
                    if (chatFull != null) {
                        final long ephemeralBotId = getEphemeralCommandBotId(request.message, chatFull.bot_info);
                        if (ephemeralBotId != 0) {
                            request.ephemeralReceiverBotId = ephemeralBotId;
                            return beforeSendingFinalRequest(req, messages, send);
                        }
                    } else {
                        // todo: request chat full ???
                    }
                }
            }
        }

        if (req instanceof TLRPC.TL_messages_sendMedia) {
            final TLRPC.TL_messages_sendMedia request = (TLRPC.TL_messages_sendMedia) req;
            if (request.ephemeralReceiverBotId != 0) {
                TLMethod_ephemeral_sendMessage newRequest = new TLMethod_ephemeral_sendMessage();
                newRequest.peer = request.peer;
                if (request.ephemeralReceiverBotId == -1) {
                    newRequest.receiver_id = new TLGen_InputUser_inputUserEmpty();
                    newRequest.welcome = true;
                } else {
                    newRequest.receiver_id = getMessagesController().getInputUser(request.ephemeralReceiverBotId);
                }
                newRequest.query_id = 0; // ?
                newRequest.message = request.message;
                newRequest.entities = request.entities;
                newRequest.media = request.media;
                if (request.transcribed && !newRequest.welcome) { // welcome templates don't support transcriptions
                    newRequest.transcribed = true;
                    newRequest.transcription_timestamps = request.transcription_timestamps;
                }
                newRequest.reply_markup = request.reply_markup;
                newRequest.rich_message = null;
                newRequest.random_id = request.random_id;
                newRequest.reply_to = applyReplyTo(request.reply_to);
                newRequest.invert_media = request.invert_media;

                send.run(newRequest);
                return false;
            } else {
                final long dialogId = DialogObject.getPeerDialogId(request.peer);
                if (dialogId < 0) {
                    TLGen_ChatFull chatFull = getMessagesController().getChatFull(-dialogId);
                    if (chatFull != null) {
                        final long ephemeralBotId = getEphemeralCommandBotId(request.message, chatFull.bot_info);
                        if (ephemeralBotId != 0) {
                            request.ephemeralReceiverBotId = ephemeralBotId;
                            return beforeSendingFinalRequest(req, messages, send);
                        }
                    } else {
                        // todo: request chat full ???
                    }
                }
            }
        }

        return true;
    }

    private static TLGen_InputReplyTo applyReplyTo(TLGen_InputReplyTo oldReplyToX) {
        if (oldReplyToX instanceof TLGen_InputReplyTo_inputReplyToMessage) {
            final TLGen_InputReplyTo_inputReplyToMessage oldReplyTo = (TLGen_InputReplyTo_inputReplyToMessage) oldReplyToX;
            if (MessageObject.isEphemeralMessageId(oldReplyTo.reply_to_msg_id)) {
                final TLGen_InputReplyTo_inputReplyToEphemeralMessage replyTo = new TLGen_InputReplyTo_inputReplyToEphemeralMessage();
                replyTo.id = MessageObject.ephemeralMessageIdUnpack(oldReplyTo.reply_to_msg_id);
                return replyTo;
            }
        }
        return oldReplyToX;
    }



    /* Utils */

    public boolean isEphemeralCommand(String text, LongSparseArray<TLGen_BotInfo> botInfo) {
        return getEphemeralCommandBotId(text, botInfo) > 0;
    }

    public long getEphemeralCommandBotId(String text, long dialogId) {
        if (dialogId < 0) {
            TLGen_ChatFull chatFull = getMessagesController().getChatFull(-dialogId);
            if (chatFull != null) {
                return getEphemeralCommandBotId(text, chatFull.bot_info);
            }
        }
        return 0;
    }

    public long getEphemeralCommandBotId(String text, List<TLGen_BotInfo> botInfo) {
        if (text == null || botInfo == null || botInfo.isEmpty() || !text.startsWith("/") || text.length() < 2) return 0;

        final LongSparseArray<TLGen_BotInfo> bots = new LongSparseArray<>(botInfo.size());
        for (TLGen_BotInfo bot : botInfo) {
            bots.put(bot.user_id, bot);
        }

        return getEphemeralCommandBotId(text, bots);
    }

    public long getEphemeralCommandBotId(String text, LongSparseArray<TLGen_BotInfo> botInfo) {
        if (text == null || botInfo == null || botInfo.isEmpty() || !text.startsWith("/") || text.length() < 2) return 0;

        final String body;
        int spaceIdx = text.indexOf(' ');
        if (spaceIdx != -1) {
            body = text.substring(1, spaceIdx);
        } else {
            body = text.substring(1);
        }

        final String command;
        final String botUsername;
        int atIdx = body.indexOf('@');
        if (atIdx != -1) {
            command = body.substring(0, atIdx);
            botUsername = body.substring(atIdx + 1);
        } else {
            command = body;
            botUsername = null;
        }

        if (command.isEmpty()) return 0;

        if (botUsername != null) {
            for (int i = 0; i < botInfo.size(); i++) {
                final TLGen_BotInfo info = botInfo.valueAt(i);
                final TLGen_User botUser = getMessagesController().getUser(info.user_id);
                if (!UserObject.hasPublicUsername(botUser, botUsername)) continue;
                for (TLGen_BotCommand cmd : info.commands) {
                    if (cmd.command.equalsIgnoreCase(command)) {
                        return cmd.ephemeral ? info.user_id : 0;
                    }
                }
            }
        } else {
            long foundId = 0;
            boolean foundEphemeral = false;
            for (int i = 0; i < botInfo.size(); i++) {
                final TLGen_BotInfo info = botInfo.valueAt(i);
                for (TLGen_BotCommand cmd : info.commands) {
                    if (cmd.command.equalsIgnoreCase(command)) {
                        if (foundId != 0) return 0;
                        foundId = info.user_id;
                        foundEphemeral = cmd.ephemeral;
                    }
                }
            }
            return foundEphemeral ? foundId : 0;
        }

        return 0;
    }

    public static class EphemeralUpdates {
        public final Struct welcomeMessagesToAdd = new Struct();
        public final Struct welcomeMessagesToEdit = new Struct();

        public final StructBuilder ephemeralMessagesToAdd = new StructBuilder();
        public final StructBuilder ephemeralMessagesToEdit = new StructBuilder();
        public final StructBuilder welcomeMessagesAnchor = new StructBuilder();

        public static class StructBuilder extends Struct {
            public void put(TLGen_EphemeralMessage ephemeralMessage) {
                messages.add(ephemeralMessage);
            }

            public void build(int currentAccount, AbstractMap<Long, TLGen_User> usersDict, AbstractMap<Long, TLGen_Chat> chatsDict, int editDate) {
                for (TLGen_EphemeralMessage ephemeralMessage : messages) {
                    final TLRPC.Message convertedMessage = convertEphemeralToFakeDefault(ephemeralMessage);
                    final MessageObject messageObject = new MessageObject(currentAccount, convertedMessage, usersDict, chatsDict, true, true);
                    final long dialogId = MessageObject.getDialogId(convertedMessage);

                    if (editDate != 0) {
                        convertedMessage.edit_date = editDate;
                        convertedMessage.flags |= TLObject.FLAG_15;
                    }

                    TLGen_messages_Messages_messages res = convertedByDialog.get(dialogId);
                    if (res == null) {
                        res = new TLGen_messages_Messages_messages();
                        convertedByDialog.put(dialogId, res);
                    }
                    res.messages.add(convertedMessage);

                    ArrayList<MessageObject> messageObjects = objectsByDialog.get(dialogId);
                    if (messageObjects == null) {
                        messageObjects = new ArrayList<>();
                        objectsByDialog.put(dialogId, messageObjects);
                    }
                    messageObjects.add(messageObject);
                }
            }

            public boolean isEmpty() {
                return messages.isEmpty();
            }
        }

        public static class Struct {
            public final ArrayList<TLGen_EphemeralMessage> messages = new ArrayList<>();
            public final LongSparseArray<TLGen_messages_Messages_messages> convertedByDialog = new LongSparseArray<>();
            public final LongSparseArray<ArrayList<MessageObject>> objectsByDialog = new LongSparseArray<>();

            private void put(TLGen_EphemeralMessage ephemeralMessage, TLRPC.Message convertedMessage, MessageObject messageObject) {
                final long dialogId = MessageObject.getDialogId(convertedMessage);

                messages.add(ephemeralMessage);

                TLGen_messages_Messages_messages res = convertedByDialog.get(dialogId);
                if (res == null) {
                    res = new TLGen_messages_Messages_messages();
                    convertedByDialog.put(dialogId, res);
                }
                res.messages.add(convertedMessage);

                ArrayList<MessageObject> messageObjects = objectsByDialog.get(dialogId);
                if (messageObjects == null) {
                    messageObjects = new ArrayList<>();
                    objectsByDialog.put(dialogId, messageObjects);
                }
                messageObjects.add(messageObject);
            }
        }

        public void apply(TLGen_Update_updateNewEphemeralMessage update, int currentAccount, AbstractMap<Long, TLGen_User> usersDict, AbstractMap<Long, TLGen_Chat> chatsDict) {
            final TLGen_EphemeralMessage ephemeralMessage = update.message;
            if (ephemeralMessage.anchor_msg_id != 0) {
                welcomeMessagesAnchor.put(ephemeralMessage);
                return;
            }

            final boolean isWelcome = ephemeralMessage.welcome;
            if (isWelcome) {
                final TLRPC.Message convertedMessage = convertEphemeralToFakeDefault(ephemeralMessage);
                final MessageObject messageObject = new MessageObject(currentAccount, convertedMessage, usersDict, chatsDict, true, true);
                welcomeMessagesToAdd.put(ephemeralMessage, convertedMessage, messageObject);
            } else {
                ephemeralMessagesToAdd.put(ephemeralMessage);
            }
        }

        public void apply(TLGen_Update_updateEditEphemeralMessage update, int currentAccount, AbstractMap<Long, TLGen_User> usersDict, AbstractMap<Long, TLGen_Chat> chatsDict) {
            final TLGen_EphemeralMessage ephemeralMessage = update.message;
            if (ephemeralMessage.anchor_msg_id != 0) {
                welcomeMessagesAnchor.put(ephemeralMessage);
                return;
            }

            final boolean isWelcome = ephemeralMessage.welcome;
            if (isWelcome) {
                final TLRPC.Message convertedMessage = convertEphemeralToFakeDefault(ephemeralMessage);
                final MessageObject messageObject = new MessageObject(currentAccount, convertedMessage, usersDict, chatsDict, true, true);
                convertedMessage.edit_date = ConnectionsManager.getInstance(currentAccount).getCurrentTime();
                convertedMessage.flags |= TLObject.FLAG_15;
                welcomeMessagesToEdit.put(ephemeralMessage, convertedMessage, messageObject);
            } else {
                ephemeralMessagesToEdit.put(ephemeralMessage);
            }
        }

        public void apply(TLGen_Update_updateDeleteEphemeralMessages update) {
            final long dialogId = DialogObject.getPeerDialogId(update.peer);
            final ArrayList<Integer> ids = update.ids;
        }
    }


    public static class WelcomeAnchorsState {
        private final LongSparseArray<SparseIntArray> state = new LongSparseArray<>();

        public void put(long dialogId, int messageId, int ephemeralMessageId) {
            SparseIntArray array = state.get(dialogId);
            if (array == null) {
                array = new SparseIntArray();
                state.put(dialogId, array);
            }
            array.put(messageId, ephemeralMessageId);
        }

        public void remove(long dialogId, int messageId, int ephemeralMessageId) {
            SparseIntArray array = state.get(dialogId);
            if (array == null) {
                return;
            }
            if (array.get(messageId, -1) != ephemeralMessageId) {
                return;
            }
            array.delete(messageId);
            if (array.size() == 0) {
                state.remove(dialogId);
            }
        }

        @Nullable
        public SparseIntArray getAnchorBindings(long dialogId) {
            return state.get(dialogId);
        }
    }




    /* Instance */

    private EphemeralMessagesHelper(int currentAccount) {
        super(currentAccount);
    }

    private static volatile EphemeralMessagesHelper[] Instance = new EphemeralMessagesHelper[UserConfig.MAX_ACCOUNT_COUNT];
    public static EphemeralMessagesHelper getInstance(final int num) {
        EphemeralMessagesHelper localInstance = Instance[num];
        if (localInstance == null) {
            synchronized (EphemeralMessagesHelper.class) {
                localInstance = Instance[num];
                if (localInstance == null) {
                    Instance[num] = localInstance = new EphemeralMessagesHelper(num);
                }
            }
        }
        return localInstance;
    }
}
