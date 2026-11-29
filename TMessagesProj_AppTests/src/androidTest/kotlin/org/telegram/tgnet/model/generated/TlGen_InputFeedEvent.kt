package org.telegram.tgnet.model.generated

import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.UInt
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_InputFeedEvent : TlGen_Object {
  public data class TL_inputFeedEvent(
    public val peer: TlGen_InputPeer,
    public val msg_id: Int,
    public val action: String,
    public val surface: String,
    public val recommendation_id: Long?,
    public val recommendation_rank: Int?,
    public val recommendation_role: String?,
    public val kind: String?,
    public val duration_ms: Int?,
    public val event_time: Int?,
    public val random_id: Long?,
  ) : TlGen_InputFeedEvent() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (recommendation_id != null) result = result or 1U
        if (recommendation_rank != null) result = result or 2U
        if (recommendation_role != null) result = result or 4U
        if (kind != null) result = result or 8U
        if (duration_ms != null) result = result or 16U
        if (event_time != null) result = result or 32U
        if (random_id != null) result = result or 64U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      peer.serializeToStream(stream)
      stream.writeInt32(msg_id)
      stream.writeString(action)
      stream.writeString(surface)
      stream.writeInt32(flags.toInt())
      recommendation_id?.let { stream.writeInt64(it) }
      recommendation_rank?.let { stream.writeInt32(it) }
      recommendation_role?.let { stream.writeString(it) }
      kind?.let { stream.writeString(it) }
      duration_ms?.let { stream.writeInt32(it) }
      event_time?.let { stream.writeInt32(it) }
      random_id?.let { stream.writeInt64(it) }
    }

    public companion object {
      public const val MAGIC: UInt = 0x6F89170EU
    }
  }
}
