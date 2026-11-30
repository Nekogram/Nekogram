package org.telegram.tgnet.model.generated

import kotlin.Int
import kotlin.String
import kotlin.UInt
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_agent_ProviderKey : TlGen_Object {
  public data class TL_agent_providerKey(
    public val provider: String,
    public val key_last4: String,
    public val date_connected: Int,
  ) : TlGen_agent_ProviderKey() {
    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeString(provider)
      stream.writeString(key_last4)
      stream.writeInt32(date_connected)
    }

    public companion object {
      public const val MAGIC: UInt = 0x784D7E10U
    }
  }
}
