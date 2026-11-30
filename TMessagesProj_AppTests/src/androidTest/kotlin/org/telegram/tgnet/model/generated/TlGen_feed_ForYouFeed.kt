package org.telegram.tgnet.model.generated

import kotlin.Long
import kotlin.UInt
import kotlin.collections.List
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_feed_ForYouFeed : TlGen_Object {
  public data class TL_feed_forYouFeed(
    public val items: List<TlGen_FeedItem>,
    public val chats: List<TlGen_Chat>,
    public val users: List<TlGen_User>,
    public val recommendation_id: Long?,
  ) : TlGen_feed_ForYouFeed() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (recommendation_id != null) result = result or 1U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      TlGen_Vector.serialize(stream, items)
      TlGen_Vector.serialize(stream, chats)
      TlGen_Vector.serialize(stream, users)
      recommendation_id?.let { stream.writeInt64(it) }
    }

    public companion object {
      public const val MAGIC: UInt = 0xBEA16EBDU
    }
  }
}
