package org.telegram.messenger;

import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.Premium.boosts.BoostRepository;
import org.telegram.ui.LaunchActivity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ChannelBoostsController {

    private final int currentAccount;
    private final MessagesController messagesController;
    private final ConnectionsManager connectionsManager;

    public final static int BOOSTS_FOR_LEVEL_1 = 1;
    public final static int BOOSTS_FOR_LEVEL_2 = 1;

    public ChannelBoostsController(int currentAccount) {
        this.currentAccount = currentAccount;
        messagesController = MessagesController.getInstance(currentAccount);
        connectionsManager = ConnectionsManager.getInstance(currentAccount);
    }

    public void getBoostsStats(long dialogId, Utilities.Callback<TLGen_premium_BoostsStatus> consumer) {
        TLMethod_premium_getBoostsStatus req = new TLMethod_premium_getBoostsStatus();
        req.peer = messagesController.getInputPeer(dialogId);
        connectionsManager.sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (response != null) {
                consumer.run((TLGen_premium_BoostsStatus) response);
            } else {
                BaseFragment fragment = LaunchActivity.getLastFragment();
                if (error != null && fragment != null && "CHANNEL_PRIVATE".equals(error.text)) {
                    if (!(LaunchActivity.instance != null && LaunchActivity.instance.isFinishing())) {
                        AlertDialog.Builder builder = new AlertDialog.Builder(fragment.getContext(), fragment.getResourceProvider());
                        builder.setTitle(LocaleController.getString(R.string.AppName));
                        Map<String, Integer> colorsReplacement = new HashMap<>();
                        colorsReplacement.put("info1", Theme.getColor(Theme.key_dialogTopBackground));
                        colorsReplacement.put("info2", Theme.getColor(Theme.key_dialogTopBackground));
                        builder.setTopAnimation(R.raw.not_available, AlertsCreator.NEW_DENY_DIALOG_TOP_ICON_SIZE, false, Theme.getColor(Theme.key_dialogTopBackground), colorsReplacement);
                        builder.setTopAnimationIsNew(true);
                        builder.setTitle(LocaleController.getString(R.string.ChannelPrivate));
                        builder.setMessage(LocaleController.getString(R.string.ChannelCantOpenPrivate2));
                        builder.setPositiveButton(LocaleController.getString(R.string.Close), null);
                        builder.show();
                    }
                } else {
                    BulletinFactory.global().showForError(error);
                }
                consumer.run(null);
            }
        }));
    }

    public void userCanBoostChannel(long dialogId, TLGen_premium_BoostsStatus boostsStatus, Utilities.Callback<CanApplyBoost> consumer) {
        CanApplyBoost canApplyBoost = new CanApplyBoost();
        canApplyBoost.currentPeer = messagesController.getPeer(dialogId);
        canApplyBoost.currentDialogId = dialogId;
        canApplyBoost.currentChat = messagesController.getChat(-dialogId);
        BoostRepository.getMyBoosts(myBoosts -> {
            canApplyBoost.isMaxLvl = boostsStatus.next_level_boosts <= 0;
            canApplyBoost.setMyBoosts(myBoosts);
            consumer.run(canApplyBoost);
        }, error -> {
            if (error.text.startsWith("FLOOD_WAIT")) {
                canApplyBoost.floodWait = Utilities.parseInt(error.text);
            } else if (error.text.startsWith("BOOSTS_EMPTY")) {
                canApplyBoost.empty = true;
            }
            canApplyBoost.canApply = false;
            consumer.run(canApplyBoost);
        });
    }

    public void applyBoost(long dialogId, int slot, Utilities.Callback<TLGen_premium_MyBoosts> onDone, Utilities.Callback<TLRPC.TL_error> onError) {
        BoostRepository.applyBoost(-dialogId, Arrays.asList(slot), onDone, onError);
    }

    public static class CanApplyBoost {
        public boolean canApply;
        public boolean empty;
        public long replaceDialogId;

        public boolean alreadyActive;
        public boolean needSelector;
        public int floodWait;
        public int slot;
        public TLGen_premium_MyBoosts myBoosts;
        public int boostCount = 0;
        public TLGen_Peer currentPeer;
        public long currentDialogId;
        public TLGen_Chat currentChat;
        public boolean boostedNow;
        public boolean isMaxLvl;

        public CanApplyBoost copy() {
            CanApplyBoost canApplyBoost = new CanApplyBoost();
            canApplyBoost.canApply = canApply;
            canApplyBoost.empty = empty;
            canApplyBoost.replaceDialogId = replaceDialogId;
            canApplyBoost.alreadyActive = alreadyActive;
            canApplyBoost.needSelector = needSelector;
            canApplyBoost.slot = slot;
            canApplyBoost.myBoosts = myBoosts;
            canApplyBoost.boostCount = boostCount;
            canApplyBoost.currentPeer = currentPeer;
            canApplyBoost.currentDialogId = currentDialogId;
            canApplyBoost.currentChat = currentChat;
            canApplyBoost.isMaxLvl = isMaxLvl;
            return canApplyBoost;
        }

        public void setMyBoosts(TLGen_premium_MyBoosts myBoosts) {
            this.myBoosts = myBoosts;
            boostCount = 0;
            slot = 0;
            alreadyActive = false;
            canApply = false;
            needSelector = false;
            replaceDialogId = 0;

            if (myBoosts.my_boosts.isEmpty()) {
                empty = true;
            }

            //search boosted count
            for (TLGen_MyBoost myBoost : myBoosts.my_boosts) {
                if (currentDialogId == DialogObject.getPeerDialogId(myBoost.peer)) {
                    boostCount++;
                }
            }

            if (boostCount > 0) {
                alreadyActive = true;
            }

            //search free slot
            for (TLGen_MyBoost myBoost : myBoosts.my_boosts) {
                if (myBoost.peer == null) {
                    slot = myBoost.slot;
                    break;
                }
            }
            boolean noFreeSlot = slot == 0;
            if (noFreeSlot) {
                //only replacement
                List<TLGen_MyBoost> replaceBoost = new ArrayList<>();
                for (TLGen_MyBoost myBoost : myBoosts.my_boosts) {
                    if (myBoost.peer != null && DialogObject.getPeerDialogId(myBoost.peer) != -currentChat.id) {
                        replaceBoost.add(myBoost);
                    }
                }
                if (replaceBoost.size() == 1 && replaceBoost.get(0).cooldown_until_date == 0) {
                    TLGen_MyBoost myBoost = replaceBoost.get(0);
                    replaceDialogId = DialogObject.getPeerDialogId(myBoost.peer);
                    slot = myBoost.slot;
                    canApply = true;
                } else if (replaceBoost.size() >= 1) {
                    needSelector = true;
                    if (!BoostRepository.isMultiBoostsAvailable()) {
                        TLGen_MyBoost myBoost = replaceBoost.get(0);
                        replaceDialogId = DialogObject.getPeerDialogId(myBoost.peer);
                        slot = myBoost.slot;
                    }
                    canApply = true;
                } else {
                    canApply = false;
                }
            } else {
                canApply = true;
            }
            if (isMaxLvl) {
                canApply = false;
            }
        }
    }
}
