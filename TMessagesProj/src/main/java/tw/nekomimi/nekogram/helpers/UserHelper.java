package tw.nekomimi.nekogram.helpers;

import android.app.Activity;
import android.os.Bundle;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BaseController;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.tlgen.TLGen_Chat;
import org.telegram.tlgen.TLGen_Chat_chat;
import org.telegram.tlgen.TLGen_InputUser_inputUser;
import org.telegram.tlgen.TLGen_User;
import org.telegram.tlgen.TLGen_User_user;
import org.telegram.tlgen.TLMethod_contacts_resolveUsername;
import org.telegram.tlgen.TLMethod_users_getUsers;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.ProfileActivity;
import org.telegram.ui.TopicsFragment;

import java.util.Locale;
import java.util.function.Consumer;

public class UserHelper extends BaseController {

    private static final UserHelper[] Instance = new UserHelper[UserConfig.MAX_ACCOUNT_COUNT];

    public UserHelper(int num) {
        super(num);
    }

    public static UserHelper getInstance(int num) {
        UserHelper localInstance = Instance[num];
        if (localInstance == null) {
            synchronized (UserHelper.class) {
                localInstance = Instance[num];
                if (localInstance == null) {
                    Instance[num] = localInstance = new UserHelper(num);
                }
            }
        }
        return localInstance;
    }

    public void openByDialogId(long dialogId, Activity activity, Consumer<BaseFragment> callback, Browser.Progress progress) {
        if (dialogId == 0 || activity == null) {
            return;
        }
        AlertDialog progressDialog = progress != null ? null : new AlertDialog(activity, AlertDialog.ALERT_TYPE_SPINNER);
        searchPeer(dialogId, (peer) -> {
            if (progress != null) {
                progress.end();
            }
            if (progressDialog != null) {
                try {
                    progressDialog.dismiss();
                } catch (Exception ignored) {

                }
            }
            Bundle args = new Bundle();
            if (peer instanceof TLGen_User user) {
                args.putLong("user_id", user.id);
                callback.accept(new ProfileActivity(args));
            } else if (peer instanceof TLGen_Chat chat) {
                args.putLong("chat_id", chat.id);
                if (ChatObject.isForum(chat)) {
                    callback.accept(new TopicsFragment(args));
                } else {
                    callback.accept(new ChatActivity(args));
                }
            }
        });
        if (progress != null) {
            progress.init();
        } else {
            try {
                progressDialog.showDelayed(300);
            } catch (Exception ignore) {

            }
        }
    }

    public void searchPeer(long dialogId, Consumer<Object> callback) {
        if (dialogId < 0) {
            searchChat(-dialogId, callback::accept);
        } else {
            searchUser(dialogId, callback::accept);
        }
    }

    public void searchUser(long userId, Consumer<TLGen_User> callback) {
        var user = getMessagesController().getUser(userId);
        if (user != null) {
            callback.accept(user);
            return;
        }
        searchDatabaseUser(userId, callback);
    }

    private void searchDatabaseUser(long userId, Consumer<TLGen_User> callback) {
        getMessagesStorage().getStorageQueue().postRunnable(() -> {
            var dbUser = getMessagesStorage().getUser(userId);
            AndroidUtilities.runOnUIThread(() -> {
                if (dbUser == null) {
                    searchUser(userId, callback, null, false);
                    return;
                }
                validateUserAccessHash(userId, dbUser.access_hash, success -> {
                    if (success) {
                        callback.accept(getMessagesController().getUser(userId));
                        return;
                    }
                    var username = UserObject.getPublicUsername(dbUser);
                    if (username == null) {
                        searchUserFallback(userId, dbUser, callback);
                        return;
                    }
                    resolvePeer(username, resolved -> {
                        var user = getMessagesController().getUser(userId);
                        if (user != null) {
                            callback.accept(user);
                            return;
                        }
                        dbUser.username = null;
                        searchUserFallback(userId, dbUser, callback);
                    });
                });
            });
        });
    }

    private void validateUserAccessHash(long userId, long accessHash, Consumer<Boolean> callback) {
        var req = new TLMethod_users_getUsers();
        var inputUser = new TLGen_InputUser_inputUser();
        inputUser.user_id = userId;
        inputUser.access_hash = accessHash;
        req.id.add(inputUser);
        getConnectionsManager().sendRequestTyped(req, AndroidUtilities::runOnUIThread, (res, error) -> {
            if (!res.objects.isEmpty()) {
                var users = res.objects;
                getMessagesController().putUsers(users, false);
                getMessagesStorage().putUsersAndChats(users, null, true, true);
                callback.accept(true);
            } else {
                callback.accept(false);
            }
        });
    }

    private void searchUserFallback(long userId, TLGen_User fallback, Consumer<TLGen_User> callback) {
        searchUser(userId, user -> {
            if (user == null) {
                callback.accept(fallback);
            } else {
                callback.accept(user);
            }
        }, null, false);
    }

    public void searchChat(long chatId, Consumer<TLGen_Chat> callback) {
        var chat = getMessagesController().getChat(chatId);
        if (chat != null) {
            callback.accept(chat);
            return;
        }
        searchChat(chatId, callback, null, false);
    }

    void resolveUser(String username, long userId, Consumer<TLGen_User> callback) {
        resolvePeer(username, resolved -> callback.accept(getMessagesController().getUser(userId)));
    }

    private void resolvePeer(String username, Consumer<Boolean> callback) {
        var req = new TLMethod_contacts_resolveUsername();
        req.username = username;
        getConnectionsManager().sendRequestTyped(req, AndroidUtilities::runOnUIThread, (res, error) -> {
            if (error == null) {
                getMessagesController().putUsers(res.users, false);
                getMessagesController().putChats(res.chats, false);
                getMessagesStorage().putUsersAndChats(res.users, res.chats, true, true);
                callback.accept(true);
            } else {
                callback.accept(false);
            }
        });
    }

    private void searchUser(long userId, Consumer<TLGen_User> callback, ParsedPeer parsedPeer, boolean fallback) {
        searchPeer(getUserInfoBot(fallback), userId, String.valueOf(userId), fakeUser -> {
            var user = getMessagesController().getUser(userId);
            if (user != null) {
                callback.accept(user);
            } else if (parsedPeer != null) {
                callback.accept(parsedPeer.toUser());
            } else if (!fallback) {
                searchUser(userId, callback, fakeUser, true);
            } else if (fakeUser != null) {
                callback.accept(fakeUser.toUser());
            } else {
                callback.accept(null);
            }
        });
    }

    private void searchChat(long chatId, Consumer<TLGen_Chat> callback, ParsedPeer parsedPeer, boolean fallback) {
        searchPeer(getUserInfoBot(fallback), chatId, String.valueOf(-1000000000000L - chatId), fakeChat -> {
            var chat = getMessagesController().getChat(chatId);
            if (chat != null) {
                callback.accept(chat);
            } else if (parsedPeer != null) {
                callback.accept(parsedPeer.toChat());
            } else if (!fallback) {
                searchChat(chatId, callback, fakeChat, true);
            } else if (fakeChat != null) {
                callback.accept(fakeChat.toChat());
            } else {
                callback.accept(null);
            }
        });
    }

    private void searchPeer(UserInfoBot botInfo, long id, String query, Consumer<ParsedPeer> callback) {
        getInlineBotHelper().query(botInfo, query, (results, error) -> {
            if (results == null || results.isEmpty()) {
                callback.accept(null);
                return;
            }
            var result = results.get(0);
            if (result.send_message == null || TextUtils.isEmpty(result.send_message.message)) {
                callback.accept(null);
                return;
            }
            var lines = result.send_message.message.split("\n");
            if (lines.length < 3) {
                callback.accept(null);
                return;
            }
            var peer = botInfo.parsePeer(lines);
            if (peer == null || peer.id != id) {
                callback.accept(null);
                return;
            }
            if (peer.username != null) {
                resolvePeer(peer.username, resolved -> {
                    if (!resolved) {
                        peer.username = null;
                    }
                    callback.accept(peer);
                });
            } else {
                callback.accept(peer);
            }
        });
    }

    private static class USInfoBot extends UserHelper.UserInfoBot {

        @Override
        public long getId() {
            return 189165596;
        }

        @Override
        public String getUsername() {
            return "usinfobot";
        }

        @Override
        public UserHelper.ParsedPeer parsePeer(String[] lines) {
            var peer = new UserHelper.ParsedPeer();
            for (var line : lines) {
                line = line.replaceAll("\\p{C}", "").trim();
                if (line.startsWith("\uD83D\uDC64")) {
                    var id = Utilities.parseLong(line.replace("\uD83D\uDC64", "").trim());
                    if (id > 0) {
                        peer.id = id;
                    }
                } else if (line.startsWith("\uD83D\uDC66\uD83C\uDFFB")) {
                    peer.first_name = line.replace("\uD83D\uDC66\uD83C\uDFFB", "").trim();
                } else if (line.startsWith("\uD83D\uDC6A")) {
                    peer.last_name = line.replace("\uD83D\uDC6A", "").trim();
                } else if (line.startsWith("\uD83C\uDF10")) {
                    peer.username = line.replace("\uD83C\uDF10", "").replace("@", "").trim();
                } else if (line.startsWith("\uD83D\uDC65")) {
                    var id = Utilities.parseLong(line.replace("\uD83D\uDC65", "").trim());
                    if (id < 0) {
                        if (id < -1000000000000L) {
                            peer.id = -1000000000000L - id;
                        } else {
                            peer.id = -id;
                        }
                    }
                } else if (line.startsWith("\uD83C\uDFF7")) {
                    peer.title = line.replace("\uD83C\uDFF7", "").trim();
                }
            }
            return peer;
        }
    }

    private static class TGDBBot extends UserHelper.UserInfoBot {

        @Override
        public long getId() {
            return 7424190611L;
        }

        @Override
        public String getUsername() {
            return "tgdb_search_bot";
        }

        @Override
        public UserHelper.ParsedPeer parsePeer(String[] lines) {
            var peer = new UserHelper.ParsedPeer();
            for (var line : lines) {
                line = line.replaceAll("\\p{C}", "").trim();
                if (line.startsWith("\uD83C\uDD94 ID:")) {
                    var id = Utilities.parseLong(line.replace("\uD83C\uDD94 ID:", "").trim());
                    if (id != 0) {
                        peer.id = id;
                    }
                } else if (line.startsWith("\uD83C\uDFF7 Title:")) {
                    var title = line.replace("\uD83C\uDFF7 Title:", "").trim();
                    peer.first_name = title;
                    peer.title = title;
                } else if (line.startsWith("\uD83D\uDCE7 Username:")) {
                    peer.username = line.replace("\uD83D\uDCE7 Username:", "").replace("@", "").trim();
                }
            }
            return peer;
        }
    }

    private static UserHelper.UserInfoBot getUserInfoBot(boolean fallback) {
        if (fallback) {
            return new USInfoBot();
        } else {
            return new TGDBBot();
        }
    }

    private static String getDCLocation(int dc) {
        return switch (dc) {
            case 1, 3 -> "Miami";
            case 2, 4 -> "Amsterdam";
            case 5 -> "Singapore";
            default -> "Unknown";
        };
    }

    private static String getDCName(int dc) {
        return switch (dc) {
            case 1 -> "Pluto";
            case 2 -> "Venus";
            case 3 -> "Aurora";
            case 4 -> "Vesta";
            case 5 -> "Flora";
            default -> "Unknown";
        };
    }

    public static String formatDCString(int dc) {
        return String.format(Locale.US, "DC%d %s, %s", dc, UserHelper.getDCName(dc), UserHelper.getDCLocation(dc));
    }

    public static long getOwnerFromStickerSetId(long id) {
        var ownerId = id >> 32;
        //long seqByOwner = id & 0xffff;
        var extByte = (id >> 24) & 0xff;
        // (ownerId < int 32) => 0x00
        // (ownerId > int 32) (int 64) => 0x7f (old) or 0x3f (current)
        var sepByte = (id >> 16) & 0xff;
        if (sepByte == 0x3f) { // elif sepByte == 0x7f nothing needs to be done here.
            ownerId |= 0x80000000L;
        }
        if (extByte != 0) {
            //seqByOwner = 0x10000 - seqByOwner;
            ownerId += 0x100000000L;
        }
        return ownerId;
    }

    public interface BotInfo {
        long getId();

        String getUsername();
    }

    public static class ParsedPeer {
        public long id;
        public String username;
        public String first_name;
        public String last_name;
        public String title;

        public TLGen_User toUser() {
            if (first_name == null) return null;
            var user = new TLGen_User_user();
            user.id = id;
            user.first_name = first_name;
            user.last_name = last_name;
            return user;
        }

        public TLGen_Chat toChat() {
            if (title == null) return null;
            var chat = new TLGen_Chat_chat();
            chat.id = id;
            chat.title = title;
            return chat;
        }
    }

    abstract public static class UserInfoBot implements BotInfo {
        abstract public ParsedPeer parsePeer(String[] lines);
    }
}
