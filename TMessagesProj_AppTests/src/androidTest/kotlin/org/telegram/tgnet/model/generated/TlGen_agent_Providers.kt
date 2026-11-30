package org.telegram.tgnet.model.generated

import kotlin.Long
import kotlin.UInt
import kotlin.collections.List
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_agent_Providers : TlGen_Object {
  public data object TL_agent_providersNotModified : TlGen_agent_Providers() {
    public const val MAGIC: UInt = 0x43F756ADU

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
    }
  }

  public data class TL_agent_providers(
    public val hash: Long,
    public val providers: List<TlGen_agent_Provider>,
  ) : TlGen_agent_Providers() {
    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt64(hash)
      TlGen_Vector.serialize(stream, providers)
    }

    public companion object {
      public const val MAGIC: UInt = 0x872297F2U
    }
  }
}
