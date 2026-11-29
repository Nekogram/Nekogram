package org.telegram.tgnet.model.generated

import kotlin.Boolean
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.UInt
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_WalletOnchainGiftAction : TlGen_Object {
  public data object TL_walletOnchainGiftActionBuy : TlGen_WalletOnchainGiftAction() {
    public const val MAGIC: UInt = 0xF932B52DU

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
    }
  }

  public data object TL_walletOnchainGiftActionDelist : TlGen_WalletOnchainGiftAction() {
    public const val MAGIC: UInt = 0x9A082F8EU

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
    }
  }

  public data class TL_walletOnchainGiftActionChangePrice(
    public val old_price: Long?,
    public val new_price: Long,
  ) : TlGen_WalletOnchainGiftAction() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (old_price != null) result = result or 1U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      old_price?.let { stream.writeInt64(it) }
      stream.writeInt64(new_price)
    }

    public companion object {
      public const val MAGIC: UInt = 0x480A59BDU
    }
  }

  public data class TL_walletOnchainGiftActionOfferCreate(
    public val offer_address: String,
    public val counterparty_address: String?,
    public val price: Long,
    public val amount: Long,
    public val service_fee: Long,
    public val expires_at: Int?,
  ) : TlGen_WalletOnchainGiftAction() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (counterparty_address != null) result = result or 1U
        if (expires_at != null) result = result or 2U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      stream.writeString(offer_address)
      counterparty_address?.let { stream.writeString(it) }
      stream.writeInt64(price)
      stream.writeInt64(amount)
      stream.writeInt64(service_fee)
      expires_at?.let { stream.writeInt32(it) }
    }

    public companion object {
      public const val MAGIC: UInt = 0xE50FD20EU
    }
  }

  public data class TL_walletOnchainGiftActionOfferAccept(
    public val buyer: Boolean,
    public val offer_address: String,
    public val counterparty_address: String,
    public val price: Long,
    public val service_fee: Long,
  ) : TlGen_WalletOnchainGiftAction() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (buyer) result = result or 1U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      stream.writeString(offer_address)
      stream.writeString(counterparty_address)
      stream.writeInt64(price)
      stream.writeInt64(service_fee)
    }

    public companion object {
      public const val MAGIC: UInt = 0xF4D60E48U
    }
  }

  public data class TL_walletOnchainGiftActionOfferCancel(
    public val offer_address: String,
    public val counterparty_address: String?,
    public val price: Long?,
    public val refund_amount: Long,
    public val fine: Long?,
  ) : TlGen_WalletOnchainGiftAction() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (counterparty_address != null) result = result or 1U
        if (price != null) result = result or 2U
        if (fine != null) result = result or 4U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      stream.writeString(offer_address)
      counterparty_address?.let { stream.writeString(it) }
      price?.let { stream.writeInt64(it) }
      stream.writeInt64(refund_amount)
      fine?.let { stream.writeInt64(it) }
    }

    public companion object {
      public const val MAGIC: UInt = 0x65C8B78DU
    }
  }

  public data class TL_walletOnchainGiftActionOfferDecline(
    public val offer_address: String,
    public val counterparty_address: String?,
    public val price: Long?,
    public val refund_amount: Long,
  ) : TlGen_WalletOnchainGiftAction() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (counterparty_address != null) result = result or 1U
        if (price != null) result = result or 2U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      stream.writeString(offer_address)
      counterparty_address?.let { stream.writeString(it) }
      price?.let { stream.writeInt64(it) }
      stream.writeInt64(refund_amount)
    }

    public companion object {
      public const val MAGIC: UInt = 0xC5A854ECU
    }
  }

  public data class TL_walletOnchainGiftActionOfferExpire(
    public val offer_address: String,
    public val counterparty_address: String?,
    public val price: Long?,
    public val refund_amount: Long,
  ) : TlGen_WalletOnchainGiftAction() {
    internal val flags: UInt
      get() {
        var result = 0U
        if (counterparty_address != null) result = result or 1U
        if (price != null) result = result or 2U
        return result
      }

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
      stream.writeInt32(flags.toInt())
      stream.writeString(offer_address)
      counterparty_address?.let { stream.writeString(it) }
      price?.let { stream.writeInt64(it) }
      stream.writeInt64(refund_amount)
    }

    public companion object {
      public const val MAGIC: UInt = 0xDA858ED0U
    }
  }
}
