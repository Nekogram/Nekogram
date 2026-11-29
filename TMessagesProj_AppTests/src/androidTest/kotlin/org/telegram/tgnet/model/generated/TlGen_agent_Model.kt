package org.telegram.tgnet.model.generated

import kotlin.Boolean
import kotlin.Long
import kotlin.String
import kotlin.UInt
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_agent_Model : TlGen_Object {
  public data class TL_agentModel(
    public val effort_supported: Boolean,
    public val id: String,
    public val name: String,
    public val description: String?,
    public val icon_emoji_id: Long?,
  ) : TlGen_agent_Model() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (description != null) result = result or 1U
        if (icon_emoji_id != null) result = result or 2U
        if (effort_supported) result = result or 4U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      stream.writeString(id)
      stream.writeString(name)
      description?.let { stream.writeString(it) }
      icon_emoji_id?.let { stream.writeInt64(it) }
    }

    public companion object {
      public const val MAGIC: UInt = 0xD5D43C2AU
    }
  }
}
