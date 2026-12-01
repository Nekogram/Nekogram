package org.telegram.tgnet.model.generated

import kotlin.UInt
import org.telegram.tgnet.OutputSerializedData
import org.telegram.tgnet.model.TlGen_Object
import org.telegram.tgnet.model.TlGen_Vector

public sealed class TlGen_WalletStakingAction : TlGen_Object {
  public data object TL_walletStakingActionDeposit : TlGen_WalletStakingAction() {
    public const val MAGIC: UInt = 0x55B9ED3BU

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
    }
  }

  public data object TL_walletStakingActionWithdraw : TlGen_WalletStakingAction() {
    public const val MAGIC: UInt = 0x0F18BD73U

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
    }
  }

  public data object TL_walletStakingActionWithdrawPending : TlGen_WalletStakingAction() {
    public const val MAGIC: UInt = 0x34E46CA8U

    public override fun serializeToStream(stream: OutputSerializedData) {
      stream.writeInt32(MAGIC.toInt())
    }
  }
}
