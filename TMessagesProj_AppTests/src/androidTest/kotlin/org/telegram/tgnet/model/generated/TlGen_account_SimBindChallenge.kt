package org.telegram.tgnet.model.generated

import kotlin.Int
import kotlin.String
import kotlin.UInt
import kotlin.collections.List
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_account_SimBindChallenge : TlGen_Object {
  public data class TL_account_simBindChallenge(
    public val token: String,
    public val expires: Int,
    public val numbers: List<String>,
  ) : TlGen_account_SimBindChallenge() {
    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeString(token)
      stream.writeInt32(expires)
      TlGen_Vector.serializeString(stream, numbers)
    }

    public companion object {
      public const val MAGIC: UInt = 0x7A0A14F5U
    }
  }
}
