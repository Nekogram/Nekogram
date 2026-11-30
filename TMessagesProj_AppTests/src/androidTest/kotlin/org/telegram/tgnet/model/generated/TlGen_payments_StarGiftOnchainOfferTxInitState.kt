package org.telegram.tgnet.model.generated

import kotlin.Byte
import kotlin.UInt
import kotlin.collections.List
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_payments_StarGiftOnchainOfferTxInitState : TlGen_Object {
  public data class TL_payments_starGiftOnchainOfferTxInitState(
    public val code: List<Byte>,
    public val `data`: List<Byte>,
  ) : TlGen_payments_StarGiftOnchainOfferTxInitState() {
    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeByteArray(code.toByteArray())
      stream.writeByteArray(data.toByteArray())
    }

    public companion object {
      public const val MAGIC: UInt = 0x08D6E475U
    }
  }
}
