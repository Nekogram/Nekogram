package tw.nekomimi.nekogram.forward

import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.R
import org.telegram.ui.Components.RLottieDrawable

object ForwardDrawable {
    private const val LOTTIE_SIZE_DP = 24f

    @JvmStatic
    fun create(type: Int, share: Boolean): Drawable = when (type) {
        ForwardItem.ID_FORWARD -> {
            val resId = if (share) R.drawable.msg_header_share else R.drawable.msg_forward
            requireNotNull(ContextCompat.getDrawable(ApplicationLoader.applicationContext, resId)) {
                "Drawable resource not found: $resId"
            }.mutate()
        }
        else -> {
            val rawRes = if (type == ForwardItem.ID_FORWARD_NOCAPTION) R.raw.caption_hide else R.raw.name_hide
            val size = AndroidUtilities.dp(LOTTIE_SIZE_DP)
            RLottieDrawable(rawRes, size, size).apply {
                setAllowDecodeSingleFrame(true)
                setPlayInDirectionOfCustomEndFrame(true)
                setAutoRepeat(0)
            }
        }
    }
}