package org.telegram.tgnet.model.generated

import kotlin.Int
import kotlin.UInt
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_VoipModel : TlGen_Object {
  public data class TL_voipModel(
    public val document: TlGen_Document,
    public val version: Int,
  ) : TlGen_VoipModel() {
    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      document.serializeToStream(stream)
      stream.writeInt32(version)
    }

    public companion object {
      public const val MAGIC: UInt = 0x1736AECEU
    }
  }
}
