package tw.nekomimi.nekogram.folder

import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.view.Gravity
import android.view.View
import android.widget.GridLayout
import android.widget.ImageView
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.LayoutHelper
import java.util.function.Consumer

object IconSelectorAlert {

    @JvmStatic
    fun show(
        fragment: BaseFragment,
        view: View,
        selectedIcon: String?,
        onIconSelectedListener: Consumer<String>
    ) {
        val context = fragment.parentActivity ?: return
        val options = ItemOptions.makeOptions(fragment, view)

        val selectedBgColor =
            Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteValueText), 0.1f)
        val normalBgColor = Theme.getColor(Theme.key_actionBarDefaultSubmenuBackground)
        val selectedFilter = PorterDuffColorFilter(
            Theme.getColor(Theme.key_chat_messagePanelSend),
            PorterDuff.Mode.MULTIPLY
        )
        val normalFilter = PorterDuffColorFilter(
            Theme.getColor(Theme.key_chat_messagePanelIcons),
            PorterDuff.Mode.MULTIPLY
        )

        val gridLayout = GridLayout(context).apply {
            setPadding(dp(8f), dp(4f), dp(8f), dp(4f))
            columnCount = 6

            for ([icon, iconRes] in FolderIconHelper.folderIcons) {
                val selected = icon == selectedIcon
                val bgColor = if (selected) selectedBgColor else 0
                val rippleBaseColor = if (selected) selectedBgColor else normalBgColor

                val imageView = ImageView(context).apply {
                    scaleType = ImageView.ScaleType.CENTER
                    background = Theme.AdaptiveRipple.createRect(
                        bgColor,
                        Theme.AdaptiveRipple.calcRippleColor(rippleBaseColor),
                        16f
                    )
                    colorFilter = if (selected) selectedFilter else normalFilter
                    setImageResource(iconRes)
                    isSelected = selected
                    if (!selected) {
                        setOnClickListener {
                            options.dismiss()
                            onIconSelectedListener.accept(icon)
                        }
                    }
                }
                addView(imageView, LayoutHelper.createFrame(48, 48, Gravity.CENTER))
            }
        }

        options.addView(
            gridLayout,
            LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT)
        )
        fragment.showSimpleMenu(view, options, true)
    }
}