/*
 * This is the source code of Telegram for Android v. 5.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.messenger;

import android.text.TextUtils;

import androidx.annotation.NonNull;

import org.telegram.PhoneFormat.PhoneFormat;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;

import java.util.Locale;

public class UserObject {

    public static final long REPLY_BOT = 1271266957L;
    public static final long ANONYMOUS = 2666000L;
    public static final long VERIFY = 489000L;

    public static final long OAUTH = 489001L;

    public static boolean isDeleted(TLGen_User user) {
        return user == null || user instanceof TLRPC.TL_userDeleted_old2 || user instanceof TLGen_User_userEmpty || user.deleted;
    }

    public static boolean isContact(TLGen_User user) {
        return user != null && (user instanceof TLRPC.TL_userContact_old2 || user.contact || user.mutual_contact);
    }

    public static boolean isUserSelf(TLGen_User user) {
        return user != null && (user instanceof TLRPC.TL_userSelf_old3 || user.self);
    }

    public static boolean isReplyUser(TLGen_User user) {
        return user != null && (user.id == 708513L || user.id == REPLY_BOT);
    }

    public static boolean isAnonymous(TLGen_User user) {
        return user != null && user.id == ANONYMOUS;
    }

    public static boolean isBot(TLGen_User user) {
        return user != null && user.bot;
    }

    @NonNull
    public static String getBotStatus(TLGen_User user) {
        final String username = getPublicUsername(user);
        if (username != null) {
            final String lower = username.toLowerCase(Locale.ROOT);
            if (lower.endsWith("agent")) {
                return LocaleController.getString(R.string.BotTypeAgent);
            } else if (lower.endsWith("game")) {
                return LocaleController.getString(R.string.BotTypeGame);
            } else if (lower.endsWith("app")) {
                return LocaleController.getString(R.string.BotTypeApp);
            } else if (lower.endsWith("ai")) {
                return LocaleController.getString(R.string.BotTypeAI);
            } else if (lower.endsWith("gay")) {
                return LocaleController.getString(R.string.BotTypeNonBinary);
            }
        }
        return LocaleController.getString(R.string.Bot);
    }

    public static boolean isReplyUser(long did) {
        return did == 708513 || did == REPLY_BOT;
    }

    @NonNull
    public static String getUserName(TLGen_User user) {
        if (user == null || isDeleted(user)) {
            return LocaleController.getString(R.string.HiddenName);
        }
        String name = AndroidUtilities.removeRTL(AndroidUtilities.removeDiacritics(ContactsController.formatName(user.first_name, user.last_name)));
        return name.length() != 0 || TextUtils.isEmpty(user.phone) ? name : PhoneFormat.getInstance().format("+" + user.phone);
    }

    public static String getPublicUsername(TLGen_User user, boolean editable) {
        if (user == null) {
            return null;
        }
        if (!TextUtils.isEmpty(user.username)) {
            return user.username;
        }
        if (user.usernames != null) {
            for (int i = 0; i < user.usernames.size(); ++i) {
                TLGen_Username u = user.usernames.get(i);
                if (u != null && (u.active && !editable || u.editable) && !TextUtils.isEmpty(u.username)) {
                    return u.username;
                }
            }
        }
        return null;
    }

    public static String getPublicUsername(TLGen_User user) {
        return getPublicUsername(user, false);
    }

    public static boolean hasPublicUsername(TLGen_User user, String username) {
        if (user == null || username == null) {
            return false;
        }
        if (username.equalsIgnoreCase(user.username)) {
            return true;
        }
        if (user.usernames != null) {
            for (int i = 0; i < user.usernames.size(); ++i) {
                TLGen_Username u = user.usernames.get(i);
                if (u != null && u.active && username.equalsIgnoreCase(u.username)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static String getFirstName(TLGen_User user) {
        return getFirstName(user, true);
    }

    public static String getFirstName(TLGen_User user, boolean allowShort) {
        if (user == null || isDeleted(user)) {
            return "DELETED";
        }
        String name = user.first_name;
        if (TextUtils.isEmpty(name)) {
            name = user.last_name;
        } else if (!allowShort && name.length() <= 2) {
            return ContactsController.formatName(user.first_name, user.last_name);
        }
        return !TextUtils.isEmpty(name) ? name : LocaleController.getString(R.string.HiddenName);
    }

    public static String getForcedFirstName(TLGen_User user) {
        if (user == null || isDeleted(user)) {
            return LocaleController.getString(R.string.HiddenName);
        }
        String name = user.first_name;
        if (TextUtils.isEmpty(name)) {
            name = user.last_name;
        }
        if (name == null) {
            return LocaleController.getString(R.string.HiddenName);
        }
        int index = name.indexOf(" ", 2);
        if (index >= 0) {
            name = name.substring(0, index);
        }
        return name;
    }

    public static boolean hasPhoto(TLGen_User user) {
        return user != null && user.photo != null && !(user.photo instanceof TLRPC.TL_userProfilePhotoEmpty);
    }

    public static TLRPC.UserProfilePhoto getPhoto(TLGen_User user) {
        return hasPhoto(user) ? user.photo : null;
    }

    public static boolean hasFallbackPhoto(TLGen_UserFull userInfo) {
        return userInfo != null && userInfo.fallback_photo != null && !(userInfo.fallback_photo instanceof TLRPC.TL_photoEmpty);
    }

    public static Long getEmojiStatusDocumentId(TLGen_User user) {
        if (user == null) {
            return null;
        }
        return getEmojiStatusDocumentId(user.emoji_status);
    }

    public static Long getEmojiStatusDocumentId(TLRPC.EmojiStatus emojiStatus) {
        if (emojiStatus == null) {
            return null;
        }
        if (emojiStatus instanceof TLRPC.TL_emojiStatus) {
            final TLRPC.TL_emojiStatus status = (TLRPC.TL_emojiStatus) emojiStatus;
            if ((status.flags & 1) != 0 && status.until <= (int) (System.currentTimeMillis() / 1000)) {
                return null;
            }
            return status.document_id;
        }
        if (emojiStatus instanceof TLRPC.TL_emojiStatusCollectible) {
            final TLRPC.TL_emojiStatusCollectible status = (TLRPC.TL_emojiStatusCollectible) emojiStatus;
            if ((status.flags & 1) != 0 && status.until <= (int) (System.currentTimeMillis() / 1000)) {
                return null;
            }
            return status.document_id;
        }
        return null;
    }

    public static boolean isService(long user_id) {
        return user_id == 333000 || user_id == 777000 || user_id == 42777;
    }

    public static MessagesController.PeerColor getPeerColorForAvatar(int currentAccount, TLGen_User user) {
//        if (user != null && user.profile_color != null && user.profile_color.color >= 0 && MessagesController.getInstance(currentAccount).profilePeerColors != null) {
//            return MessagesController.getInstance(currentAccount).profilePeerColors.getColor(user.profile_color.color);
//        }
        return null;
    }

    public static int getColorId(TLGen_User user) {
        if (user == null) return 0;
        if (user.color instanceof TLRPC.TL_peerColor && (user.color.flags & 1) != 0) return user.color.color;
        return (int) (user.id % 7);
    }

    public static long getEmojiId(TLGen_User user) {
        if (user != null && user.color instanceof TLRPC.TL_peerColor && (user.color.flags & 2) != 0) return user.color.background_emoji_id;
        return 0;
    }

    public static int getProfileColorId(TLGen_User user) {
        if (user == null) return 0;
        if (user.profile_color instanceof TLRPC.TL_peerColor && (user.profile_color.flags & 1) != 0) return user.profile_color.color;
        return -1;
    }

    public static long getProfileEmojiId(TLGen_User user) {
        if (user != null && user.emoji_status instanceof TLRPC.TL_emojiStatusCollectible) {
            return ((TLRPC.TL_emojiStatusCollectible) user.emoji_status).pattern_document_id;
        }
        if (user != null && user.profile_color != null && (user.profile_color.flags & 2) != 0) return user.profile_color.background_emoji_id;
        return 0;
    }

    public static long getOnlyProfileEmojiId(TLGen_User user) {
        if (user != null && user.profile_color instanceof TLRPC.TL_peerColor && (user.profile_color.flags & 2) != 0) return user.profile_color.background_emoji_id;
        return 0;
    }

    public static long getProfileCollectibleId(TLGen_User user) {
        if (user != null && user.emoji_status instanceof TLRPC.TL_emojiStatusCollectible) {
            return ((TLRPC.TL_emojiStatusCollectible) user.emoji_status).collectible_id;
        }
        return 0;
    }

    public static TLGen_RequirementToContact getRequirementToContact(TLGen_User user) {
        if (user == null) return null;
        if (user.send_paid_messages_stars != 0) {
            final TLGen_RequirementToContact_requirementToContactPaidMessages r = new TLGen_RequirementToContact_requirementToContactPaidMessages();
            r.stars_amount = user.send_paid_messages_stars;
            return r;
        } else if (user.contact_require_premium) {
            return new TLGen_RequirementToContact_requirementToContactPremium();
        } else {
            return null;
        }
    }

    public static TLGen_RequirementToContact getRequirementToContact(TLGen_UserFull user) {
        if (user == null) return null;
        if (user.send_paid_messages_stars != 0) {
            final TLGen_RequirementToContact_requirementToContactPaidMessages r = new TLGen_RequirementToContact_requirementToContactPaidMessages();
            r.stars_amount = user.send_paid_messages_stars;
            return r;
        } else if (user.contact_require_premium) {
            return new TLGen_RequirementToContact_requirementToContactPremium();
        } else {
            return null;
        }
    }

    public static boolean eq(TLGen_RequirementToContact a, TLGen_RequirementToContact b) {
        if (a instanceof TLGen_RequirementToContact_requirementToContactEmpty) a = null;
        if (b instanceof TLGen_RequirementToContact_requirementToContactEmpty) b = null;
        if (a == null && b == null) return true;
        if (a == null || b == null) return false;
        if (
            a instanceof TLGen_RequirementToContact_requirementToContactPremium &&
            b instanceof TLGen_RequirementToContact_requirementToContactPremium
        ) return true;
        if (
            a instanceof TLGen_RequirementToContact_requirementToContactPaidMessages &&
            b instanceof TLGen_RequirementToContact_requirementToContactPaidMessages &&
            ((TLGen_RequirementToContact_requirementToContactPaidMessages) a).stars_amount == ((TLGen_RequirementToContact_requirementToContactPaidMessages) b).stars_amount
        ) return true;
        return false;
    }

    public static boolean applyRequirementToContact(TLGen_User user, TLGen_RequirementToContact value) {
        if (user == null) return false;
        if (value instanceof TLGen_RequirementToContact_requirementToContactEmpty) {
            if (!user.contact_require_premium && user.send_paid_messages_stars == 0) {
                return false;
            }
            user.contact_require_premium = false;
            user.flags2 &=~ 16384;
            user.send_paid_messages_stars = 0;
        } else if (value instanceof TLGen_RequirementToContact_requirementToContactPremium) {
            if (user.contact_require_premium && user.send_paid_messages_stars == 0) {
                return false;
            }
            user.contact_require_premium = true;
            user.flags2 &=~ 16384;
            user.send_paid_messages_stars = 0;
        } else if (value instanceof TLGen_RequirementToContact_requirementToContactPaidMessages) {
            final long stars_amount = ((TLGen_RequirementToContact_requirementToContactPaidMessages) value).stars_amount;
            if (!user.contact_require_premium && user.send_paid_messages_stars == stars_amount) {
                return false;
            }
            user.contact_require_premium = false;
            user.flags2 |= 16384;
            user.send_paid_messages_stars = stars_amount;
        } else {
            return false;
        }
        return true;
    }

    public static boolean applyRequirementToContact(TLGen_UserFull userFull, TLGen_RequirementToContact value) {
        if (userFull == null) return false;
        if (value instanceof TLGen_RequirementToContact_requirementToContactEmpty) {
            if (!userFull.contact_require_premium && userFull.send_paid_messages_stars == 0) {
                return false;
            }
            userFull.contact_require_premium = false;
            userFull.flags2 &=~ 16384;
            userFull.send_paid_messages_stars = 0;
        } else if (value instanceof TLGen_RequirementToContact_requirementToContactPremium) {
            if (userFull.contact_require_premium && userFull.send_paid_messages_stars == 0) {
                return false;
            }
            userFull.contact_require_premium = true;
            userFull.flags2 &=~ 16384;
            userFull.send_paid_messages_stars = 0;
        } else if (value instanceof TLGen_RequirementToContact_requirementToContactPaidMessages) {
            final long stars_amount = ((TLGen_RequirementToContact_requirementToContactPaidMessages) value).stars_amount;
            if (!userFull.contact_require_premium && userFull.send_paid_messages_stars == stars_amount) {
                return false;
            }
            userFull.contact_require_premium = false;
            userFull.flags2 |= 16384;
            userFull.send_paid_messages_stars = stars_amount;
        } else {
            return false;
        }
        return true;
    }

    public static boolean areGiftsDisabled(long userId) {
        return areGiftsDisabled(MessagesController.getInstance(UserConfig.selectedAccount).getUserFull(userId));
    }

    public static boolean areGiftsDisabled(TLGen_UserFull userFull) {
        if (userFull != null && userFull.id == UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId())
            return false;
        return userFull != null && userFull.disallowed_stargifts != null && (
            userFull.disallowed_stargifts.disallow_limited_stargifts &&
                userFull.disallowed_stargifts.disallow_unlimited_stargifts &&
                userFull.disallowed_stargifts.disallow_unique_stargifts &&
                userFull.disallowed_stargifts.disallow_premium_gifts
        );
    }

    public static boolean isBotForum(int currentAccount, long userId) {
        TLGen_User user = MessagesController.getInstance(currentAccount).getUser(userId);
        return isBotForum(user);
    }

    public static boolean isBotForum(TLGen_User user) {
        return user != null && user.bot_forum_view;
    }

    /** A bot forum's topics are in the sidebar instead of the tabs. */
    public static boolean isBotForumSidebar(TLGen_User user) {
        return isBotForum(user) && user.bot_forum_sidebar;
    }

    public static boolean isBotForumWithEditableTopics(int currentAccount, long userId) {
        TLGen_User user = MessagesController.getInstance(currentAccount).getUser(userId);
        return isBotForumWithEditableTopics(user);
    }

    public static boolean isBotForumWithEditableTopics(TLGen_User user) {
        return user != null && user.bot_forum_view && user.bot_forum_can_manage_topics;
    }
}
