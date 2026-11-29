package org.telegram.tgnet.model.generated

import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.UInt
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_payments_StarGiftOnchainOfferTx : TlGen_Object {
  public data class TL_payments_starGiftOnchainOfferTx(
    public val offer_id: Long,
    public val offer_address: String,
    public val expires_at: Int,
    public val message: TlGen_payments_StarGiftOnchainOfferTxMessage,
    public val gasless_message: TlGen_payments_StarGiftOnchainOfferTxMessage?,
    public val forward_amount: Long?,
    public val fine: Long?,
    public val multiflags_0: Multiflags_0?,
  ) : TlGen_payments_StarGiftOnchainOfferTx() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (multiflags_0 != null) result = result or 1U
        if (forward_amount != null) result = result or 2U
        if (fine != null) result = result or 4U
        if (gasless_message != null) result = result or 8U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      stream.writeInt64(offer_id)
      stream.writeString(offer_address)
      stream.writeInt32(expires_at)
      message.serializeToStream(stream)
      gasless_message?.serializeToStream(stream)
      multiflags_0?.let { stream.writeInt64(it.rent_budget) }
      multiflags_0?.let { stream.writeInt64(it.execution_allowance) }
      forward_amount?.let { stream.writeInt64(it) }
      fine?.let { stream.writeInt64(it) }
    }

    public data class Multiflags_0(
      public val rent_budget: Long,
      public val execution_allowance: Long,
    )

    public companion object {
      public const val MAGIC: UInt = 0xFE5681CFU
    }
  }
}
