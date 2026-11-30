package org.telegram.tgnet.model.generated

import kotlin.Boolean
import kotlin.String
import kotlin.UInt
import kotlin.collections.List
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_agent_Settings : TlGen_Object {
  public data class TL_agent_settings(
    public val effort_supported: Boolean,
    public val keys: List<TlGen_agent_ProviderKey>,
    public val active_provider: String?,
    public val model: String?,
    public val model_name: String?,
    public val effort: String?,
  ) : TlGen_agent_Settings() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (active_provider != null) result = result or 1U
        if (model != null) result = result or 2U
        if (model_name != null) result = result or 4U
        if (effort != null) result = result or 8U
        if (effort_supported) result = result or 16U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      TlGen_Vector.serialize(stream, keys)
      active_provider?.let { stream.writeString(it) }
      model?.let { stream.writeString(it) }
      model_name?.let { stream.writeString(it) }
      effort?.let { stream.writeString(it) }
    }

    public companion object {
      public const val MAGIC: UInt = 0x41FF3DD7U
    }
  }
}
