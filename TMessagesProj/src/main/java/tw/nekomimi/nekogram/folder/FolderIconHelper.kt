package tw.nekomimi.nekogram.folder

import androidx.core.util.Pair
import me.vkryl.core.BitwiseUtils
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.R

object FolderIconHelper {
    const val EMOTICON_ALL = "\uD83D\uDCAC"
    const val EMOTICON_CUSTOM = "\uD83D\uDCC1"
    const val EMOTICON_UNREAD = "\u2705"
    const val EMOTICON_UNMUTED = "\uD83D\uDD14"
    const val EMOTICON_PRIVATE = "\uD83D\uDC64"
    const val EMOTICON_GROUPS = "\uD83D\uDC65"
    const val EMOTICON_CHANNELS = "\uD83D\uDCE2"
    const val EMOTICON_BOTS = "\uD83E\uDD16"

    private const val ICON_WIDTH_DP = 24f

    val folderIcons: LinkedHashMap<String, Int> = linkedMapOf(
        "\uD83D\uDC31" to R.drawable.filter_cat,
        "\uD83D\uDCD5" to R.drawable.filter_book,
        "\uD83D\uDCB0" to R.drawable.filter_money,
        "\uD83C\uDFAE" to R.drawable.filter_game,
        "\uD83D\uDCA1" to R.drawable.filter_light,
        "\uD83D\uDC4C" to R.drawable.filter_like,
        "\uD83C\uDFB5" to R.drawable.filter_note,
        "\uD83C\uDFA8" to R.drawable.filter_palette,
        "\u2708" to R.drawable.filter_travel,
        "\u26BD" to R.drawable.filter_sport,
        "\u2B50" to R.drawable.filter_favorite,
        "\uD83C\uDF93" to R.drawable.filter_study,
        "\uD83D\uDEEB" to R.drawable.filter_airplane,
        EMOTICON_PRIVATE to R.drawable.filter_private,
        EMOTICON_GROUPS to R.drawable.filter_group,
        EMOTICON_ALL to R.drawable.filter_all,
        EMOTICON_UNREAD to R.drawable.filter_unread,
        EMOTICON_BOTS to R.drawable.filter_bots,
        "\uD83D\uDC51" to R.drawable.filter_crown,
        "\uD83C\uDF39" to R.drawable.filter_flower,
        "\uD83C\uDFE0" to R.drawable.filter_home,
        "\u2764" to R.drawable.filter_love,
        "\uD83C\uDFAD" to R.drawable.filter_mask,
        "\uD83C\uDF78" to R.drawable.filter_party,
        "\uD83D\uDCC8" to R.drawable.filter_trade,
        "\uD83D\uDCBC" to R.drawable.filter_work,
        EMOTICON_UNMUTED to R.drawable.filter_unmuted,
        EMOTICON_CHANNELS to R.drawable.filter_channels,
        EMOTICON_CUSTOM to R.drawable.filter_custom,
        "\uD83D\uDCCB" to R.drawable.filter_setup,
    )

    @JvmStatic
    fun getEmoticonFromFlags(newFilterFlags: Int): Pair<String, String> {
        val flags = newFilterFlags and MessagesController.DIALOG_FILTER_FLAG_ALL_CHATS
        return when {
            BitwiseUtils.hasAllFlags(
                flags,
                MessagesController.DIALOG_FILTER_FLAG_ALL_CHATS
            ) -> when {
                BitwiseUtils.hasFlag(
                    newFilterFlags,
                    MessagesController.DIALOG_FILTER_FLAG_EXCLUDE_READ
                ) ->
                    Pair.create(
                        LocaleController.getString(R.string.FilterNameUnread),
                        EMOTICON_UNREAD
                    )

                BitwiseUtils.hasFlag(
                    newFilterFlags,
                    MessagesController.DIALOG_FILTER_FLAG_EXCLUDE_MUTED
                ) ->
                    Pair.create(
                        LocaleController.getString(R.string.FilterNameNonMuted),
                        EMOTICON_UNMUTED
                    )

                else -> Pair.create("", EMOTICON_CUSTOM)
            }

            flags == MessagesController.DIALOG_FILTER_FLAG_CONTACTS ||
                    flags == (MessagesController.DIALOG_FILTER_FLAG_CONTACTS or MessagesController.DIALOG_FILTER_FLAG_NON_CONTACTS) ->
                Pair.create(LocaleController.getString(R.string.FilterContacts), EMOTICON_PRIVATE)

            flags == MessagesController.DIALOG_FILTER_FLAG_NON_CONTACTS ->
                Pair.create(
                    LocaleController.getString(R.string.FilterNonContacts),
                    EMOTICON_PRIVATE
                )

            flags == MessagesController.DIALOG_FILTER_FLAG_GROUPS ->
                Pair.create(LocaleController.getString(R.string.FilterGroups), EMOTICON_GROUPS)

            flags == MessagesController.DIALOG_FILTER_FLAG_BOTS ->
                Pair.create(LocaleController.getString(R.string.FilterBots), EMOTICON_BOTS)

            flags == MessagesController.DIALOG_FILTER_FLAG_CHANNELS ->
                Pair.create(LocaleController.getString(R.string.FilterChannels), EMOTICON_CHANNELS)

            else -> Pair.create("", EMOTICON_CUSTOM)
        }
    }

    @JvmStatic
    val iconWidth: Int
        get() = AndroidUtilities.dp(ICON_WIDTH_DP)

    @JvmStatic
    fun getTabIcon(emoji: String?): Int =
        folderIcons[emoji] ?: R.drawable.filter_custom
}