package org.telegram.tgnet.model.generated

import kotlin.Int
import kotlin.String
import kotlin.UInt
import kotlin.collections.List
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_TranscriptionModel : TlGen_Object {
  public data class TL_transcriptionModel(
    public val document: TlGen_Document,
    public val languages: List<String>,
    public val version: Int,
  ) : TlGen_TranscriptionModel() {
    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      document.serializeToStream(stream)
      TlGen_Vector.serializeString(stream, languages)
      stream.writeInt32(version)
    }

    public companion object {
      public const val MAGIC: UInt = 0x00C16F15U
    }
  }
}
