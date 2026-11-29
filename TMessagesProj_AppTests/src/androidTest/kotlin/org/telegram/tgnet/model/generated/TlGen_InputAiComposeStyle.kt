package org.telegram.tgnet.model.generated

import kotlin.Boolean
import kotlin.String
import kotlin.UInt
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_InputAiComposeStyle : TlGen_Object {
  public data class TL_inputAiComposeStyle(
    public val emojify: Boolean,
    public val proofread: Boolean,
    public val tone: TlGen_InputAiComposeTone?,
    public val to_lang: String?,
  ) : TlGen_InputAiComposeStyle() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (tone != null) result = result or 1U
        if (to_lang != null) result = result or 2U
        if (emojify) result = result or 4U
        if (proofread) result = result or 8U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      tone?.serializeToStream(stream)
      to_lang?.let { stream.writeString(it) }
    }

    public companion object {
      public const val MAGIC: UInt = 0xA82101F0U
    }
  }
}
