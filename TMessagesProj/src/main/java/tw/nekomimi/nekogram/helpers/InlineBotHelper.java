package tw.nekomimi.nekogram.helpers;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BaseController;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tlgen.TLGen_BotInlineResult;
import org.telegram.tlgen.TLGen_InputPeer_inputPeerEmpty;
import org.telegram.tlgen.TLGen_messages_BotResults;
import org.telegram.tlgen.TLMethod_messages_getInlineBotResults;

import java.util.ArrayList;
import java.util.function.BiConsumer;

import tw.nekomimi.nekogram.Extra;
import tw.nekomimi.nekogram.NekoConfig;
import tw.nekomimi.nekogram.helpers.remote.BaseRemoteHelper;

public class InlineBotHelper extends BaseController {

    private static final InlineBotHelper[] Instance = new InlineBotHelper[UserConfig.MAX_ACCOUNT_COUNT];

    public InlineBotHelper(int num) {
        super(num);
    }

    public static InlineBotHelper getInstance(int num) {
        InlineBotHelper localInstance = Instance[num];
        if (localInstance == null) {
            synchronized (InlineBotHelper.class) {
                localInstance = Instance[num];
                if (localInstance == null) {
                    Instance[num] = localInstance = new InlineBotHelper(num);
                }
            }
        }
        return localInstance;
    }

    public void query(UserHelper.BotInfo botInfo, String query, Utilities.Callback2<ArrayList<TLGen_BotInlineResult>, String> callback) {
        query(botInfo, query, true, true, callback);
    }

    public void query(UserHelper.BotInfo botInfo, String query, boolean searchUser, boolean cache, Utilities.Callback2<ArrayList<TLGen_BotInlineResult>, String> callback) {
        if (botInfo == null) {
            AndroidUtilities.runOnUIThread(() -> callback.run(null, "EMPTY_BOT_INFO"));
            return;
        }
        var bot = getMessagesController().getUser(botInfo.getId());
        if (bot == null) {
            if (searchUser) {
                getUserHelper().resolveUser(botInfo.getUsername(), botInfo.getId(), user -> query(botInfo, query, false, cache, callback));
            } else {
                AndroidUtilities.runOnUIThread(() -> callback.run(null, "USER_NOT_FOUND"));
            }
            return;
        }

        var key = "inline_" + query + "_" + botInfo.getId();
        RequestDelegate requestDelegate = (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (cache && (!(response instanceof TLGen_messages_BotResults) || ((TLGen_messages_BotResults) response).results.isEmpty())) {
                query(botInfo, query, searchUser, false, callback);
                return;
            }

            if (error != null) {
                callback.run(null, error.text);
            } else if (response instanceof TLGen_messages_BotResults res) {
                if (!cache && res.cache_time != 0) {
                    getMessagesStorage().saveBotCache(key, res);
                }
                callback.run(res.results, null);
            } else {
                callback.run(null, null);
            }
        });

        if (cache) {
            getMessagesStorage().getBotCache(key, requestDelegate);
        } else {
            TLMethod_messages_getInlineBotResults req = new TLMethod_messages_getInlineBotResults();
            req.query = query;
            req.bot = getMessagesController().getInputUser(bot);
            req.offset = "";
            req.peer = new TLGen_InputPeer_inputPeerEmpty();
            getConnectionsManager().sendRequest(req, requestDelegate, ConnectionsManager.RequestFlagFailOnServerErrors);
        }
    }

    public static void queryText(String query, BiConsumer<String, String> callback) {
        InlineBotHelper.getInstance(UserConfig.selectedAccount).query(Extra.getHelperBot(), query + " " + BaseRemoteHelper.getRequestExtra(), (results, error) -> {
            if (error != null) {
                callback.accept(null, error);
                return;
            }
            var result = !results.isEmpty() ? results.get(0) : null;
            if (result == null) {
                callback.accept(null, "EMPTY_RESULT");
                return;
            }
            var text = BaseRemoteHelper.getTextFromInlineResult(result);
            callback.accept(text, null);
        });
    }

    public static String findBotForText(String s) {
        if (!NekoConfig.autoInlineBot) return null;
        var text = s.trim();
        if (text.contains(" ")) return null;
        if (text.startsWith("https://x.com/") || text.startsWith("https://twitter.com/")) {
            return "TwPicBot";
        }
        return null;
    }
}
