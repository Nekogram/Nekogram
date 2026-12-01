package org.telegram.tgnet.model.generated

import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.UInt
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_InputMessageReadMetric : TlGen_Object {
  public data class TL_inputMessageReadMetric(
    public val msg_id: Int,
    public val view_id: Long,
    public val time_in_view_ms: Int,
    public val active_time_in_view_ms: Int,
    public val height_to_viewport_ratio_permille: Int,
    public val seen_range_ratio_permille: Int,
    public val recommendation_id: Long?,
    public val recommendation_rank: Int?,
    public val recommendation_role: String?,
    public val surface: String?,
    public val event_time: Int?,
  ) : TlGen_InputMessageReadMetric() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (recommendation_id != null) result = result or 1U
        if (recommendation_rank != null) result = result or 2U
        if (recommendation_role != null) result = result or 4U
        if (surface != null) result = result or 8U
        if (event_time != null) result = result or 16U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(msg_id)
      stream.writeInt64(view_id)
      stream.writeInt32(time_in_view_ms)
      stream.writeInt32(active_time_in_view_ms)
      stream.writeInt32(height_to_viewport_ratio_permille)
      stream.writeInt32(seen_range_ratio_permille)
      stream.writeInt32(flags.toInt())
      recommendation_id?.let { stream.writeInt64(it) }
      recommendation_rank?.let { stream.writeInt32(it) }
      recommendation_role?.let { stream.writeString(it) }
      surface?.let { stream.writeString(it) }
      event_time?.let { stream.writeInt32(it) }
    }

    public companion object {
      public const val MAGIC: UInt = 0xEA8FC40DU
    }
  }
}
