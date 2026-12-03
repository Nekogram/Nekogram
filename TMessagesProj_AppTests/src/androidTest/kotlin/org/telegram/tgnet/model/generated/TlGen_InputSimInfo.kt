package org.telegram.tgnet.model.generated

import kotlin.Boolean
import kotlin.Int
import kotlin.String
import kotlin.UInt
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_InputSimInfo : TlGen_Object {
  public data class TL_inputSimInfo(
    public val ambiguous: Boolean,
    public val subscription_id: Int?,
    public val carrier: String?,
    public val ios_token: String?,
  ) : TlGen_InputSimInfo() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (subscription_id != null) result = result or 1U
        if (ambiguous) result = result or 2U
        if (carrier != null) result = result or 4U
        if (ios_token != null) result = result or 8U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      subscription_id?.let { stream.writeInt32(it) }
      carrier?.let { stream.writeString(it) }
      ios_token?.let { stream.writeString(it) }
    }

    public companion object {
      public const val MAGIC: UInt = 0xAA73CFFFU
    }
  }
}
