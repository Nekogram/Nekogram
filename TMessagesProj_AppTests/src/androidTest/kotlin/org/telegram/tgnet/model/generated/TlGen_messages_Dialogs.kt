package org.telegram.tgnet.model.generated

import kotlin.Int
import kotlin.UInt
import kotlin.collections.List
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_messages_Dialogs : TlGen_Object {
  public data class TL_messages_dialogsNotModified(
    public val count: Int,
  ) : TlGen_messages_Dialogs() {
    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(count)
    }

    public companion object {
      public const val MAGIC: UInt = 0xF0E3E596U
    }
  }

  public data class TL_messages_dialogs(
    public val topics: List<TlGen_ForumTopic>?,
    public val dialogs: List<TlGen_Dialog>,
    public val messages: List<TlGen_Message>,
    public val chats: List<TlGen_Chat>,
    public val users: List<TlGen_User>,
  ) : TlGen_messages_Dialogs() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (topics != null) result = result or 1U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      topics?.let { TlGen_Vector.serialize(stream, it) }
      TlGen_Vector.serialize(stream, dialogs)
      TlGen_Vector.serialize(stream, messages)
      TlGen_Vector.serialize(stream, chats)
      TlGen_Vector.serialize(stream, users)
    }

    public companion object {
      public const val MAGIC: UInt = 0x2DFDD993U
    }
  }

  public data class TL_messages_dialogsSlice(
    public val count: Int,
    public val topics: List<TlGen_ForumTopic>?,
    public val dialogs: List<TlGen_Dialog>,
    public val messages: List<TlGen_Message>,
    public val chats: List<TlGen_Chat>,
    public val users: List<TlGen_User>,
  ) : TlGen_messages_Dialogs() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (topics != null) result = result or 1U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      stream.writeInt32(count)
      topics?.let { TlGen_Vector.serialize(stream, it) }
      TlGen_Vector.serialize(stream, dialogs)
      TlGen_Vector.serialize(stream, messages)
      TlGen_Vector.serialize(stream, chats)
      TlGen_Vector.serialize(stream, users)
    }

    public companion object {
      public const val MAGIC: UInt = 0xD1747044U
    }
  }
}
