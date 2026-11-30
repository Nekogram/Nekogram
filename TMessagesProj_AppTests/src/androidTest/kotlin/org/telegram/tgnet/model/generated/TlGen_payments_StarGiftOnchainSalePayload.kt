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

public sealed class TlGen_payments_StarGiftOnchainSalePayload : TlGen_Object {
  public data class TL_payments_starGiftOnchainSalePayload(
    public val gasless_available: Boolean,
    public val nft_address: String,
    public val amount: Long,
    public val payload: List<Byte>,
  ) : TlGen_payments_StarGiftOnchainSalePayload() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (gasless_available) result = result or 1U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      stream.writeString(nft_address)
      stream.writeInt64(amount)
      stream.writeByteArray(payload.toByteArray())
    }

    public companion object {
      public const val MAGIC: UInt = 0x3D1356F0U
    }
  }

  public data class TL_payments_starGiftOnchainFixedSalePayload(
    public val sale_address: String,
    public val messages: List<TlGen_payments_StarGiftOnchainOfferTxMessage>,
    public val gasless_messages: List<TlGen_payments_StarGiftOnchainOfferTxMessage>?,
  ) : TlGen_payments_StarGiftOnchainSalePayload() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (gasless_messages != null) result = result or 1U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      stream.writeString(sale_address)
      TlGen_Vector.serialize(stream, messages)
      gasless_messages?.let { TlGen_Vector.serialize(stream, it) }
    }

    public companion object {
      public const val MAGIC: UInt = 0x82F9C2B7U
    }
  }
}
