package org.telegram.tgnet.model.generated

import kotlin.Boolean
import kotlin.Byte
import kotlin.Long
import kotlin.String
import kotlin.UInt
import kotlin.collections.List
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_BotProfileWidget : TlGen_Object {
  public data class TL_botProfileWidget(
    public val can_query: Boolean,
    public val background_query: Boolean,
    public val payload: List<Byte>,
    public val chat_data: String?,
    public val multiflags_2: Multiflags_2?,
  ) : TlGen_BotProfileWidget() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (can_query) result = result or 1U
        if (background_query) result = result or 2U
        if (multiflags_2 != null) result = result or 4U
        if (chat_data != null) result = result or 8U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      stream.writeByteArray(payload.toByteArray())
      multiflags_2?.let { stream.writeString(it.public_data) }
      multiflags_2?.let { stream.writeInt64(it.public_data_hash) }
      chat_data?.let { stream.writeString(it) }
    }

    public data class Multiflags_2(
      public val public_data: String,
      public val public_data_hash: Long,
    )

    public companion object {
      public const val MAGIC: UInt = 0x7C1A8022U
    }
  }
}
