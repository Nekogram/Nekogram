package org.telegram.tgnet.model.generated

import kotlin.Boolean
import kotlin.Int
import kotlin.UInt
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_account_SimBindState : TlGen_Object {
  public data class TL_account_simBindState(
    public val bound: Boolean,
    public val primary: Boolean,
    public val weak: Boolean,
    public val until_date: Int?,
  ) : TlGen_account_SimBindState() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (bound) result = result or 1U
        if (primary) result = result or 2U
        if (weak) result = result or 4U
        if (until_date != null) result = result or 8U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      until_date?.let { stream.writeInt32(it) }
    }

    public companion object {
      public const val MAGIC: UInt = 0x0EA80490U
    }
  }
}
