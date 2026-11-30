package org.telegram.tgnet.model.generated

import kotlin.Byte
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.UInt
import kotlin.collections.List
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_payments_StarGiftOnchainOfferTxMessage : TlGen_Object {
  public data class TL_payments_starGiftOnchainOfferTxMessage(
    public val destination: String,
    public val `value`: Long,
    public val mode: Int,
    public val body: List<Byte>,
    public val init_state: TlGen_payments_StarGiftOnchainOfferTxInitState?,
  ) : TlGen_payments_StarGiftOnchainOfferTxMessage() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (init_state != null) result = result or 1U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      stream.writeString(destination)
      stream.writeInt64(value)
      stream.writeInt32(mode)
      stream.writeByteArray(body.toByteArray())
      init_state?.serializeToStream(stream)
    }

    public companion object {
      public const val MAGIC: UInt = 0x889C8615U
    }
  }
}
