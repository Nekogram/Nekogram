package org.telegram.tgnet.model.generated

import kotlin.Byte
import kotlin.Long
import kotlin.String
import kotlin.UInt
import kotlin.collections.List
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_wallet_StakingPrepared : TlGen_Object {
  public data class TL_walletStakingPrepared(
    public val destination: String,
    public val `value`: Long,
    public val body: List<Byte>,
  ) : TlGen_wallet_StakingPrepared() {
    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeString(destination)
      stream.writeInt64(value)
      stream.writeByteArray(body.toByteArray())
    }

    public companion object {
      public const val MAGIC: UInt = 0x3EA23FAFU
    }
  }
}
