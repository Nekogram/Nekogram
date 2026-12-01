package org.telegram.tgnet.model.generated

import kotlin.Boolean
import kotlin.Double
import kotlin.Int
import kotlin.Long
import kotlin.UInt
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_wallet_StakingInfo : TlGen_Object {
  public data class TL_walletStakingInfo(
    public val halted: Boolean,
    public val deposits_closed: Boolean,
    public val apr: Double,
    public val staked: Long,
    public val available: Long,
    public val pending_ton: Long,
    public val round_closes_at: Int,
  ) : TlGen_wallet_StakingInfo() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (halted) result = result or 1U
        if (deposits_closed) result = result or 2U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      stream.writeDouble(apr)
      stream.writeInt64(staked)
      stream.writeInt64(available)
      stream.writeInt64(pending_ton)
      stream.writeInt32(round_closes_at)
    }

    public companion object {
      public const val MAGIC: UInt = 0x77F36BF3U
    }
  }
}
