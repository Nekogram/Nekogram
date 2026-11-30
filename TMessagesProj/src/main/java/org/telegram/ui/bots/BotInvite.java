package org.telegram.ui.bots;

import static org.telegram.messenger.LocaleController.formatPluralString;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Gifts.GiftRecipientSheet;
import org.telegram.ui.LaunchActivity;

import java.util.ArrayList;

/**
 * The owner of a bot invites users to a new private chat with it (messages.inviteUsersToBot).
 */
public class BotInvite {

    public static final int MAX_USERS = 10;

    public static boolean canInvite(TLRPC.User bot) {
        return bot != null && bot.bot && bot.bot_can_edit;
    }

    public static void open(BaseFragment fragment, int currentAccount, TLRPC.User bot) {
        if (fragment == null || bot == null) {
            return;
        }
        final String botName = UserObject.getUserName(bot);
        if (!canInvite(bot)) {
            BulletinFactory.of(fragment).createErrorBulletin(AndroidUtilities.replaceTags(formatString(R.string.BotInviteErrorNotOwner, botName))).show();
            return;
        }
        GiftRecipientSheet.openMultiSelect(
            fragment,
            getString(R.string.BotInviteToBot),
            null,
            getString(R.string.Invite),
            MAX_USERS,
            users -> invite(currentAccount, bot, users)
        );
    }

    private static void invite(int currentAccount, TLRPC.User bot, ArrayList<TLRPC.User> users) {
        if (users == null || users.isEmpty()) {
            return;
        }
        final MessagesController controller = MessagesController.getInstance(currentAccount);
        final TLRPC.TL_messages_inviteUsersToBot req = new TLRPC.TL_messages_inviteUsersToBot();
        req.bot = controller.getInputUser(bot);
        for (final TLRPC.User user : users) {
            req.users.add(controller.getInputUser(user));
        }
        final String botName = UserObject.getUserName(bot);
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            final BaseFragment lastFragment = LaunchActivity.getSafeLastFragment();
            final BulletinFactory factory = lastFragment != null ? BulletinFactory.of(lastFragment) : BulletinFactory.global();
            if (res instanceof TLRPC.TL_boolTrue) {
                final CharSequence text;
                if (users.size() == 1) {
                    text = AndroidUtilities.replaceTags(formatString(R.string.BotInviteDone, UserObject.getUserName(users.get(0)), botName));
                } else {
                    text = AndroidUtilities.replaceTags(formatPluralString("BotInviteDoneMany", users.size(), botName));
                }
                factory.createUsersBulletin(users, text).show();
            } else if (err != null && "BOT_INVITE_ALREADY_STARTED".equals(err.text)) {
                final CharSequence text;
                if (users.size() == 1) {
                    text = AndroidUtilities.replaceTags(formatString(R.string.BotInviteErrorAlreadyStarted, UserObject.getUserName(users.get(0)), botName));
                } else {
                    text = AndroidUtilities.replaceTags(formatString(R.string.BotInviteErrorAlreadyStartedMany, botName));
                }
                factory.createErrorBulletin(text).show();
            } else if (err == null || err.text == null || err.text.startsWith("BOT_INVITE_")) {
                factory.createErrorBulletin(AndroidUtilities.replaceTags(formatString(R.string.BotInviteErrorFailed, botName))).show();
            } else {
                factory.makeForError(err).show();
            }
        }));
    }
}
