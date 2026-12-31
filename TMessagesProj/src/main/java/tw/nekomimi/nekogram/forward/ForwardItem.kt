package tw.nekomimi.nekogram.forward

import android.content.Context
import android.content.SharedPreferences
import android.graphics.drawable.Drawable
import android.util.SparseIntArray
import androidx.core.content.edit
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessageObject
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.ActionBarMenuItem
import org.telegram.ui.ActionBar.ActionBarMenuItem.ActionBarMenuItemDelegate
import org.telegram.ui.ActionBar.Theme
import tw.nekomimi.nekogram.NekoConfig
import tw.nekomimi.nekogram.forward.ForwardDrawable.create

object ForwardItem {
    const val ID_FORWARD = -100
    const val ID_FORWARD_NOQUOTE = -101
    const val ID_FORWARD_NOCAPTION = -102

    private const val PREFS_NAME = "nekoforward"
    private const val KEY_LAST_FORWARD_OPTION = "lastForwardOption"
    private const val DARK_TEXT_COLOR = -0x50506
    private const val DARK_POPUP_BG_COLOR = -0x6ddddde
    private const val DARK_SELECTOR_COLOR = 0x0fffffff

    private val preferences: SharedPreferences by lazy {
        ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    @JvmStatic
    var lastForwardOption: Int = preferences.getInt(KEY_LAST_FORWARD_OPTION, ID_FORWARD)
        set(value) {
            if (field == value) return
            field = value
            preferences.edit { putInt(KEY_LAST_FORWARD_OPTION, value) }
        }

    @JvmField
    val ITEM_IDS: IntArray = intArrayOf(
        ID_FORWARD,
        ID_FORWARD_NOQUOTE,
        ID_FORWARD_NOCAPTION,
    )

    @JvmField
    val ITEM_TITLES: SparseIntArray = SparseIntArray(3).apply {
        put(ID_FORWARD, R.string.Forward)
        put(ID_FORWARD_NOQUOTE, R.string.NoQuoteForward)
        put(ID_FORWARD_NOCAPTION, R.string.NoCaptionForward)
    }

    val ITEM_TITLES_SHORT: SparseIntArray = SparseIntArray(3).apply {
        put(ID_FORWARD, R.string.Forward)
        put(ID_FORWARD_NOQUOTE, R.string.NoQuoteForwardShort)
        put(ID_FORWARD_NOCAPTION, R.string.NoCaptionForwardShort)
    }

    @JvmStatic
    fun setupForwardItem(
        item: ActionBarMenuItem,
        hasCaption: Boolean,
        resourcesProvider: Theme.ResourcesProvider?,
        delegate: ActionBarMenuItemDelegate
    ) = setupForwardItem(item, setIcon = true, darkTheme = false, hasCaption, share = false, resourcesProvider, delegate)

    @JvmStatic
    @JvmOverloads
    fun setupForwardItem(
        item: ActionBarMenuItem,
        setIcon: Boolean,
        darkTheme: Boolean,
        hasCaption: Boolean,
        share: Boolean = false,
        resourcesProvider: Theme.ResourcesProvider?,
        delegate: ActionBarMenuItemDelegate
    ) {
        if (setIcon) {
            item.setIcon(getLastForwardOptionIcon(hasCaption, share))
            item.contentDescription = getLastForwardOptionTitle(hasCaption, shortTitle = false)
        }
        if (!item.hasSubMenu()) {
            for (itemId in ITEM_IDS) {
                val subItem = item.addSubItem(
                    itemId,
                    create(itemId, share),
                    LocaleController.getString(ITEM_TITLES.get(itemId)),
                    resourcesProvider
                )
                if (darkTheme) subItem.setColors(DARK_TEXT_COLOR, DARK_TEXT_COLOR)
            }
            if (darkTheme) {
                item.redrawPopup(DARK_POPUP_BG_COLOR)
                item.setPopupItemsSelectorColor(DARK_SELECTOR_COLOR)
            }
        }
        if (hasCaption) {
            item.showSubItem(ID_FORWARD_NOCAPTION)
        } else {
            item.hideSubItem(ID_FORWARD_NOCAPTION)
        }
        item.setOnClickListener {
            delegate.onItemClick(getLastForwardOption(hasCaption))
        }
        item.setLongClickEnabled(true)
    }

    @JvmStatic
    fun hasCaption(messages: Collection<MessageObject>): Boolean =
        messages.any { !it.caption.isNullOrEmpty() }

    @JvmStatic
    fun hasCaption(
        selectedObject: MessageObject,
        selectedObjectGroup: MessageObject.GroupedMessages?
    ): Boolean =
        !selectedObject.caption.isNullOrEmpty() ||
                (selectedObjectGroup != null && hasCaption(selectedObjectGroup.messages))

    @JvmStatic
    fun getLastForwardOptionTitle(hasCaption: Boolean, shortTitle: Boolean): String {
        val titles = if (shortTitle) ITEM_TITLES_SHORT else ITEM_TITLES
        return LocaleController.getString(titles.get(getLastForwardOption(hasCaption)))
    }

    @JvmStatic
    @JvmOverloads
    fun getLastForwardOptionIcon(hasCaption: Boolean, share: Boolean = false): Drawable =
        create(getLastForwardOption(hasCaption), share)

    @JvmStatic
    fun getLastForwardOption(hasCaption: Boolean): Int {
        val lastOption = lastForwardOption
        return when {
            NekoConfig.showNoQuoteForward && lastOption == ID_FORWARD_NOQUOTE -> ID_FORWARD
            !hasCaption && lastOption == ID_FORWARD_NOCAPTION ->
                if (NekoConfig.showNoQuoteForward) ID_FORWARD else ID_FORWARD_NOQUOTE
            else -> lastOption
        }
    }
}