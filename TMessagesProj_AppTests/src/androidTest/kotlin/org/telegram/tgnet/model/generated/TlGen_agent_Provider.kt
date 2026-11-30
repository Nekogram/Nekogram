package org.telegram.tgnet.model.generated

import kotlin.Boolean
import kotlin.Long
import kotlin.String
import kotlin.UInt
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_agent_Provider : TlGen_Object {
  public data class TL_agentProvider(
    public val models_searchable: Boolean,
    public val id: String,
    public val title: String,
    public val vendor: String,
    public val key_url: String,
    public val icon_emoji_id: Long?,
  ) : TlGen_agent_Provider() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (models_searchable) result = result or 1U
        if (icon_emoji_id != null) result = result or 2U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      stream.writeString(id)
      stream.writeString(title)
      stream.writeString(vendor)
      stream.writeString(key_url)
      icon_emoji_id?.let { stream.writeInt64(it) }
    }

    public companion object {
      public const val MAGIC: UInt = 0x47327C87U
    }
  }
}
