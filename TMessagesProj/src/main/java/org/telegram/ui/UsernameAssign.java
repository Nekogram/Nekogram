package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;
import org.telegram.tgnet.tl.TL_wallet;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.SimpleActionBar;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.UserCell;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.BottomSheetWithRecyclerListView;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.CombinedDrawable;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;
import org.telegram.ui.Gifts.GiftRecipientSheet;
import org.telegram.ui.Wallet.GramWallet;
import org.telegram.utils.glass.BaseFragmentSimpleGlass;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A collectible username kept in the user's wallet, assigned to the user's profile, a public channel or group the user
 * administers, or one of the user's bots: the username is active right away. Bots need a payment for the username first
 * ({@link UsernameBotPayment}), which the server asks for in its answer to the assignment. Linking the username to the
 * wallet is separate (TON DNS): the server prepares the transaction, the wallet signs and sends it, and the Telegram
 * assignment stays as it is.
 */
public class UsernameAssign {

    /** Username NFTs are named "@username". */
    private static final Pattern USERNAME_NFT = Pattern.compile("@([a-zA-Z0-9_]{4,32})");
    /** Telegram Usernames, the collection of every username NFT: any NFT can be given such a name. */
    private static final String USERNAMES_COLLECTION = "UQCA14o1-VWhS2efqoh_9M1b_A9DtKTuoqfmkn83AbJzwi4n";
    /** The collection the test server mints its usernames in; it counts on the test server only. */
    private static final String TEST_USERNAMES_COLLECTION = "UQDZHFndpcOMMeX14z5DRzIZcPtij2Apq13d_jysAJHnip7J";

    /** The username a wallet NFT of this account is, or null. */
    public static String usernameOf(int currentAccount, TL_wallet.nftItem item) {
        if (item == null || item.gift != null || TextUtils.isEmpty(item.name)) {
            return null;
        }
        final String collection = ConnectionsManager.getInstance(currentAccount).isTestBackend() ? TEST_USERNAMES_COLLECTION : USERNAMES_COLLECTION;
        if (!GramWallet.addressEquals(item.collection_address, collection)) {
            return null;
        }
        final Matcher matcher = USERNAME_NFT.matcher(item.name.trim());
        return matcher.matches() ? matcher.group(1) : null;
    }

    /** Whether the ready wallet has the username's NFT among the collectibles it has loaded. */
    public static boolean isInWallet(int currentAccount, String username) {
        return nftOf(currentAccount, username) != null;
    }

    /** The username's NFT among the ready wallet's loaded collectibles, or null. */
    public static TL_wallet.nftItem nftOf(int currentAccount, String username) {
        final GramWallet wallet = GramWallet.getInstance(currentAccount);
        if (TextUtils.isEmpty(username) || !wallet.isReady()) {
            return null;
        }
        for (TL_wallet.nftItem item : wallet.getCollectibles().collectibles) {
            if (username.equalsIgnoreCase(usernameOf(currentAccount, item))) {
                return item;
            }
        }
        return null;
    }

    /** Loads the wallet's collectibles until the username's NFT is among them, while the card is open. */
    static void findInWallet(int currentAccount, String username, BottomSheet card, Runnable found) {
        final GramWallet wallet = GramWallet.getInstance(currentAccount);
        if (!wallet.isReady()) {
            // the wallet asks for its state only once something needs it
            if (!wallet.isStateLoaded()) {
                wallet.whenStateLoaded(() -> {
                    if (wallet.isReady() && card.isShown()) {
                        findInWallet(currentAccount, username, card, found);
                    }
                });
            }
            return;
        }
        final GramWallet.CollectiblesList list = wallet.getCollectibles();
        final Runnable[] listener = new Runnable[1];
        listener[0] = () -> {
            if (list.isLoading() && card.isShown()) {
                return;
            }
            final boolean has = nftOf(currentAccount, username) != null;
            if (has || !card.isShown() || list.isEndReached() || list.getError() != null) {
                list.unsubscribe(listener[0]);
                if (has && card.isShown()) {
                    found.run();
                }
                return;
            }
            list.load();
        };
        list.subscribe(listener[0]);
        listener[0].run();
    }

    /**
     * Whether the user's wallet holds the username: it is linked to the wallet, or the wallet's loaded collectibles have
     * it. owner_address may be a domain, so it is never compared with the wallet's address.
     */
    public static boolean isOwnedByWallet(int currentAccount, String username, TLGen_fragment_CollectibleInfo info) {
        return info != null && info.is_assigned_to_my_wallet || isInWallet(currentAccount, username);
    }

    /** The username's card, for a username NFT of the wallet. */
    public static void openCard(Context context, int currentAccount, String username, Theme.ResourcesProvider resourcesProvider) {
        openCard(context, currentAccount, username, false, resourcesProvider);
    }

    /** The same card, with the list of where the username can go over it when {@code link} is set. */
    public static void openCard(Context context, int currentAccount, String username, boolean link, Theme.ResourcesProvider resourcesProvider) {
        loadInfo(currentAccount, username, (info, err) -> {
            if (info != null) {
                final FragmentUsernameBottomSheet.UsernameCard card = FragmentUsernameBottomSheet.openUsername(context, username, info, resourcesProvider);
                if (link) {
                    pickTarget(context, currentAccount, card, username, info, resourcesProvider);
                }
            } else {
                showError(BulletinFactory.global(), err == null ? null : err.text);
            }
        });
    }

    private static void loadInfo(int currentAccount, String username, Utilities.Callback2<TLGen_fragment_CollectibleInfo, TLRPC.TL_error> done) {
        final TLMethod_fragment_getCollectibleInfo req = new TLMethod_fragment_getCollectibleInfo();
        final TLGen_InputCollectible_inputCollectibleUsername input = new TLGen_InputCollectible_inputCollectibleUsername();
        input.username = username;
        req.collectible = input;
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() ->
            done.run(res instanceof TLGen_fragment_CollectibleInfo ? (TLGen_fragment_CollectibleInfo) res : null, err)));
    }

    /** The open card takes a fresh info of its username. */
    private static void refreshCard(int currentAccount, FragmentUsernameBottomSheet.UsernameCard card, String username) {
        loadInfo(currentAccount, username, (info, err) -> {
            if (info == null || !card.isShown()) {
                return;
            }
            MessagesController.getInstance(currentAccount).putUsers(info.users, false);
            MessagesController.getInstance(currentAccount).putChats(info.chats, false);
            card.update(info);
        });
    }

    /** The username is on the dialog now: its open card shows it at once, the rest of the info comes from the server. */
    private static void showAssigned(int currentAccount, FragmentUsernameBottomSheet.UsernameCard card, String username, long dialogId, String text) {
        if (card.isShown()) {
            card.info.assigned_to = MessagesController.getInstance(currentAccount).getPeer(dialogId);
            card.update(card.info);
            refreshCard(currentAccount, card, username);
        }
        topBulletins().createSimpleBulletin(R.raw.contact_check, AndroidUtilities.replaceTags(text)).show();
    }

    /** The user's own bots and public chats for the card opened last. */
    private static OwnTargets own;
    private static WeakReference<FragmentUsernameBottomSheet.UsernameCard> lastCard;
    private static String lastCardUsername;
    private static WeakReference<Targets> lastTargets;

    /** The username's open card, updated when a payment sent before assigns the username. */
    static void onCardOpened(FragmentUsernameBottomSheet.UsernameCard card, String username) {
        lastCard = new WeakReference<>(card);
        lastCardUsername = username;
    }

    /** A paid assignment that waited for the server is done: what is open for the username shows it. */
    static void onAssignedLater(int currentAccount, String username, long dialogId, String text) {
        final FragmentUsernameBottomSheet.UsernameCard card = lastCard == null ? null : lastCard.get();
        if (card != null && card.isShowing() && card.isShown() && username.equalsIgnoreCase(lastCardUsername) && currentAccount == UserConfig.selectedAccount) {
            final Targets targets = lastTargets == null ? null : lastTargets.get();
            if (targets != null && targets.card == card && targets.shown) {
                targets.close.run();
            }
            showAssigned(currentAccount, card, username, dialogId, text);
        } else {
            topBulletins().createSimpleBulletin(R.raw.contact_check, AndroidUtilities.replaceTags(text)).show();
        }
    }

    /** Lists where the username can go, where it is now marked, in a sheet over the card. */
    public static void pickTarget(Context context, int currentAccount, FragmentUsernameBottomSheet.UsernameCard card, String username, TLGen_fragment_CollectibleInfo info, Theme.ResourcesProvider resourcesProvider) {
        final Targets open = lastTargets == null ? null : lastTargets.get();
        if (open != null && open.card == card && open.shown) {
            return;
        }
        final OwnTargets own = loadTargets(currentAccount, card);
        final Targets targets = new Targets(context, currentAccount, card, username, info, resourcesProvider);
        targets.add(own);
        // what is still on its way joins the open list
        own.changed = () -> {
            targets.add(own);
            if (targets.shown && targets.update != null) {
                targets.update.run();
            }
        };
        showTargets(targets);
    }

    /** Asked for as soon as the card can assign the username, so that the list is full by the tap on "Link to…". */
    static OwnTargets loadTargets(int currentAccount, BottomSheet card) {
        if (own != null && own.card.get() == card) {
            return own;
        }
        final OwnTargets loading = own = new OwnTargets(card);
        ConnectionsManager.getInstance(currentAccount).sendRequest(new TLMethod_bots_getAdminedBots(), (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (!(res instanceof Vector)) {
                return;
            }
            for (Object o : ((Vector<?>) res).objects) {
                if (o instanceof TLGen_User) {
                    loading.bots.add((TLGen_User) o);
                }
            }
            MessagesController.getInstance(currentAccount).putUsers(loading.bots, false);
            loading.onChanged();
        }));
        ConnectionsManager.getInstance(currentAccount).sendRequest(new TLMethod_channels_getAdminedPublicChannels(), (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (!(res instanceof TLGen_messages_Chats)) {
                return;
            }
            loading.chats.addAll(((TLGen_messages_Chats) res).chats);
            MessagesController.getInstance(currentAccount).putChats(loading.chats, false);
            loading.onChanged();
        }));
        return loading;
    }

    static class OwnTargets {
        final WeakReference<BottomSheet> card;
        final ArrayList<TLGen_User> bots = new ArrayList<>();
        final ArrayList<TLGen_Chat> chats = new ArrayList<>();
        Runnable changed;

        OwnTargets(BottomSheet card) {
            this.card = new WeakReference<>(card);
        }

        void onChanged() {
            if (changed != null) {
                changed.run();
            }
        }
    }

    /** Where the username can go and where it is now. */
    private static class Targets {
        final Context context;
        final int currentAccount;
        final FragmentUsernameBottomSheet.UsernameCard card;
        final String username;
        final TLGen_fragment_CollectibleInfo info;
        final Theme.ResourcesProvider resourcesProvider;
        final ArrayList<TLGen_Chat> channels = new ArrayList<>();
        final ArrayList<TLGen_Chat> groups = new ArrayList<>();
        final ArrayList<TLGen_User> bots = new ArrayList<>();
        /** The dialog the username is assigned to in Telegram, or 0. */
        long assigned;
        /** Another account of the user the username is on. */
        TLGen_User account;
        /** The list is open. */
        boolean shown;
        /** Fills the open list again. */
        Runnable update;
        /** Closes the list once a choice is confirmed, or the username has moved. */
        Runnable close;
        /** Over the open list. */
        BulletinFactory bulletins;
        /** The wallet link's transaction is asked for: another choice would be a second request. */
        boolean requesting;

        Targets(Context context, int currentAccount, FragmentUsernameBottomSheet.UsernameCard card, String username, TLGen_fragment_CollectibleInfo info, Theme.ResourcesProvider resourcesProvider) {
            this.context = context;
            this.currentAccount = currentAccount;
            this.card = card;
            this.username = username;
            this.info = info;
            this.resourcesProvider = resourcesProvider;
            assigned = info.assigned_to == null ? 0 : DialogObject.getPeerDialogId(info.assigned_to);
            final MessagesController controller = MessagesController.getInstance(currentAccount);
            for (TLGen_Dialog dialog : controller.getAllDialogs()) {
                if (!DialogObject.isChatDialog(dialog.id)) {
                    continue;
                }
                addChat(controller.getChat(-dialog.id));
            }
            // where the username is now is always listed, as "linked"
            if (assigned < 0) {
                final TLGen_Chat chat = controller.getChat(-assigned);
                if (chat != null && !channels.contains(chat) && !groups.contains(chat)) {
                    (ChatObject.isChannelAndNotMegaGroup(chat) ? channels : groups).add(0, chat);
                }
            } else if (assigned > 0 && assigned != UserConfig.getInstance(currentAccount).getClientUserId()) {
                final TLGen_User user = controller.getUser(assigned);
                if (user != null && user.bot) {
                    bots.add(user);
                } else {
                    account = user;
                }
            }
        }

        /** The dialogs are loaded page by page, the user's own public chats come from the server all at once. */
        void add(OwnTargets own) {
            for (TLGen_Chat chat : own.chats) {
                addChat(MessagesController.getInstance(currentAccount).getChat(chat.id));
            }
            for (TLGen_User bot : own.bots) {
                boolean added = false;
                for (TLGen_User other : bots) {
                    added |= other.id == bot.id;
                }
                if (!added) {
                    bots.add(bot);
                }
            }
        }

        private void addChat(TLGen_Chat chat) {
            if (chat == null || !ChatObject.isChannel(chat) || ChatObject.isNotInChat(chat) || !ChatObject.isPublic(chat)
                || ChatObject.isMonoForum(chat) || !(chat.creator || chat.admin_rights != null)) {
                return;
            }
            final ArrayList<TLGen_Chat> list = ChatObject.isChannelAndNotMegaGroup(chat) ? channels : groups;
            for (TLGen_Chat added : list) {
                if (added.id == chat.id) {
                    return;
                }
            }
            list.add(chat);
        }
    }

    private static void showTargets(Targets targets) {
        lastTargets = new WeakReference<>(targets);
        final TargetsSheet sheet = new TargetsSheet(targets);
        targets.close = () -> {
            targets.shown = false;
            sheet.dismiss();
        };
        targets.update = () -> sheet.adapter.update(true);
        targets.shown = true;
        sheet.setOnDismissListener(d -> {
            targets.shown = false;
            // the closed list isn't kept by the targets still loading for the card
            if (own != null && lastTargets != null && lastTargets.get() == targets) {
                own.changed = null;
            }
        });
        targets.bulletins = BulletinFactory.of(sheet.getContainer(), targets.resourcesProvider);
        sheet.show();
    }

    /** Over what is on top for the username: the list, the card under it, or the app when both are closed. */
    static BulletinFactory topBulletins() {
        final Targets targets = lastTargets == null ? null : lastTargets.get();
        if (targets != null && targets.shown) {
            return targets.bulletins;
        }
        final BottomSheet card = lastCard == null ? null : lastCard.get();
        if (card != null && card.isShowing() && card.isShown()) {
            return BulletinFactory.of(card.getContainer(), card.getResourcesProvider());
        }
        return BulletinFactory.global();
    }

    /** The gap between the cards. */
    private static final int SECTION_GAP_DP = 14;

    private static void fillTargets(Targets targets, ArrayList<UItem> items) {
        final TLGen_User self = UserConfig.getInstance(targets.currentAccount).getCurrentUser();
        items.add(TargetRow.of(self, UserObject.getUserName(self), getString(R.string.FragmentUsernameTargetProfile), targets.assigned == self.id));
        if (targets.account != null) {
            items.add(TargetRow.of(targets.account, UserObject.getUserName(targets.account), null, true));
        }
        final boolean walletUsed = targets.info.is_assigned_to_my_wallet;
        CharSequence walletStatus = null;
        if (!walletUsed) {
            final String address = GramWallet.getInstance(targets.currentAccount).getAddress();
            final String shown = address != null ? address : targets.info.owner_address;
            if (shown != null && shown.length() >= 20) {
                walletStatus = GiftRecipientSheet.formatAddressChips(shown, Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, targets.resourcesProvider));
            }
        }
        items.add(TargetRow.of(null, getString(R.string.FragmentUsernameTargetWallet), walletStatus, walletUsed));
        addChats(targets, items, R.string.FilterChannels, targets.channels, "Subscribers");
        addChats(targets, items, R.string.FilterGroups, targets.groups, "Members");
        if (!targets.bots.isEmpty()) {
            items.add(UItem.asSpace(dp(SECTION_GAP_DP)));
            items.add(UItem.asHeader(getString(R.string.FilterBots)));
            final long pendingBot = UsernameBotPayment.pendingBot(targets.currentAccount, targets.username);
            for (TLGen_User bot : targets.bots) {
                items.add(TargetRow.of(bot, UserObject.getUserName(bot),
                    getString(bot.id == pendingBot ? R.string.FragmentUsernameBotPayPending : R.string.FragmentUsernameTargetBot), targets.assigned == bot.id));
            }
        }
        items.add(UItem.asSpace(dp(SECTION_GAP_DP)));
    }

    private static void addChats(Targets targets, ArrayList<UItem> items, int header, ArrayList<TLGen_Chat> chats, String countKey) {
        if (chats.isEmpty()) {
            return;
        }
        items.add(UItem.asSpace(dp(SECTION_GAP_DP)));
        items.add(UItem.asHeader(getString(header)));
        for (TLGen_Chat chat : chats) {
            final CharSequence status = chat.participants_count > 0
                ? LocaleController.formatPluralStringComma(countKey, chat.participants_count)
                : getString(ChatObject.isChannelAndNotMegaGroup(chat) ? R.string.ChannelPublic : R.string.MegaPublic);
            items.add(TargetRow.of(chat, chat.title, status, targets.assigned == -chat.id));
        }
    }

    private static void choose(Targets targets, UItem item) {
        if (item == null || !item.instanceOf(TargetRow.class) || item.checked || targets.requesting) {
            return;
        }
        if (item.object == null) {
            quoteWalletLink(targets);
        } else {
            reassign(targets, (TLObject) item.object);
        }
    }

    /** Asks to move the username from the peer or the wallet it is linked to, or to link it when it is on none. */
    private static void reassign(Targets targets, TLObject target) {
        final MessagesController controller = MessagesController.getInstance(targets.currentAccount);
        final TLObject current = targets.assigned == 0 ? null
            : targets.assigned > 0 ? controller.getUser(targets.assigned) : controller.getChat(-targets.assigned);
        final String username = "@" + targets.username;
        final String title, text;
        // placeOf(null) is the wallet
        if (current == null && !targets.info.is_assigned_to_my_wallet) {
            title = getString(R.string.FragmentUsernameAssignConfirmTitle);
            text = formatString(R.string.FragmentUsernameAssignConfirmText, username, placeOf(targets.currentAccount, target));
        } else {
            title = getString(R.string.FragmentUsernameReassignTitle);
            text = formatString(R.string.FragmentUsernameReassignText, username, placeOf(targets.currentAccount, current), placeOf(targets.currentAccount, target));
        }
        confirm(targets, target, title, text, () -> assign(targets, target));
    }

    /** The server prepares the wallet link's transaction first: the confirmation names its amount. */
    private static void quoteWalletLink(Targets targets) {
        final GramWallet wallet = GramWallet.getInstance(targets.currentAccount);
        if (!wallet.isReady()) {
            showError(targets.bulletins, "WALLET_UNAVAILABLE");
            return;
        }
        if (targets.requesting) {
            return;
        }
        targets.requesting = true;
        final TLMethod_fragment_assignUsername req = new TLMethod_fragment_assignUsername();
        req.username = targets.username;
        final AlertDialog progress = progress(targets);
        final int requestId = ConnectionsManager.getInstance(targets.currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (!targets.requesting) {
                return; // stopped
            }
            targets.requesting = false;
            progress.dismiss();
            if (!(res instanceof TLGen_fragment_AssignUsernameResult_assignUsernameResultWallet)) {
                showError(targets.bulletins, err == null ? null : err.text);
                return;
            }
            final TLGen_fragment_AssignUsernameResult_assignUsernameResultWallet tx = (TLGen_fragment_AssignUsernameResult_assignUsernameResultWallet) res;
            confirm(targets, null, getString(R.string.FragmentUsernameLinkWalletTitle),
                formatString(R.string.FragmentUsernameLinkWalletText, "@" + targets.username, formatString(R.string.GiftOnchainGramAmount, GramWallet.formatGrams(tx.amount))),
                () -> sendWalletLink(targets, tx));
        }), ConnectionsManager.RequestFlagDoNotWaitFloodWait);
        progress.setOnCancelListener(d -> {
            targets.requesting = false;
            ConnectionsManager.getInstance(targets.currentAccount).cancelRequest(requestId, true);
        });
        progress.showDelayed(PROGRESS_DELAY_MS);
    }

    /** A quick answer comes without the loading window. */
    private static final long PROGRESS_DELAY_MS = 300;

    private static AlertDialog progress(Targets targets) {
        return new AlertDialog(targets.context, AlertDialog.ALERT_TYPE_SPINNER, targets.resourcesProvider);
    }

    private static void sendWalletLink(Targets targets, TLGen_fragment_AssignUsernameResult_assignUsernameResultWallet tx) {
        final GramWallet wallet = GramWallet.getInstance(targets.currentAccount);
        final String username = "@" + targets.username;
        if (wallet.getBalance() < tx.amount) {
            topBulletins().createErrorBulletin(formatString(R.string.GiftOnchainNotEnoughForFee, GramWallet.formatGramCapital(tx.amount))).show();
            return;
        }
        final GramWallet.PreparedMessage message = new GramWallet.PreparedMessage(tx.nft_address, tx.amount, tx.payload, null, GramWallet.PreparedMessage.MODE_DEFAULT);
        // stopping it only hides it: a queued send can't be taken back
        final AlertDialog progress = progress(targets);
        wallet.sendPreparedMessage(message, error -> {
            if (error != null) {
                showError(topBulletins(), error);
            } else {
                // not before: the wallet may ask for its password first
                progress.showDelayed(PROGRESS_DELAY_MS);
            }
        }, success -> {
            progress.dismiss();
            if (success && targets.card.isShown()) {
                refreshCard(targets.currentAccount, targets.card, targets.username);
            }
            if (!success && message.handedToServer) {
                // the signed message reached the server: it may still get to the chain, "failed" would invite a second one
                showError(topBulletins(), GramWallet.ERROR_SEND_UNCERTAIN);
                return;
            }
            topBulletins().createSimpleBulletin(success ? R.raw.contact_check : R.raw.error,
                AndroidUtilities.replaceTags(formatString(success ? R.string.FragmentUsernameLinkWalletDone : R.string.FragmentUsernameLinkWalletFailed, username))).show();
        }, () -> {
            progress.dismiss();
            topBulletins().createSimpleBulletin(R.raw.contact_check, AndroidUtilities.replaceTags(formatString(R.string.FragmentUsernameLinkWalletSent, username))).show();
        });
    }

    private static final float MESSAGE_DY_DP = 2.33f;

    /** The username's "@" → the target (null for the wallet) over the title and the text. Confirming closes the list. */
    private static void confirm(Targets targets, TLObject target, String title, String text, Runnable proceed) {
        final Context context = targets.context;

        // the alert measures its top view with its own paddings, but lays it out inside them
        final FrameLayout topView = new FrameLayout(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                final View parent = (View) getParent();
                final int paddings = parent == null ? 0 : parent.getPaddingLeft() + parent.getPaddingRight();
                super.onMeasure(MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec) - paddings, MeasureSpec.EXACTLY), heightMeasureSpec);
            }

            @Override
            protected void onAttachedToWindow() {
                super.onAttachedToWindow();
                // the avatars reach a little under the title
                ((ViewGroup) getParent()).setClipChildren(false);
            }
        };
        topView.setClipChildren(false);
        final int[] colors = FragmentUsernameBottomSheet.headerColors(targets.info.backdrop);
        final GradientDrawable atBackground = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { colors[0], colors[1] });
        atBackground.setShape(GradientDrawable.OVAL);
        final TextView atView = new TextView(context);
        atView.setText("@");
        atView.setTextColor(Color.WHITE);
        atView.setTypeface(FragmentUsernameBottomSheet.usernameTypeface());
        atView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 28.6f);
        atView.setGravity(Gravity.CENTER);
        atView.setPadding(0, 0, 0, dp(4));
        atView.setBackground(atBackground);
        topView.addView(atView, LayoutHelper.createFrame(56, 56, Gravity.TOP | Gravity.CENTER_HORIZONTAL, -48, 24, 0, -3.67f));

        final ImageView arrowView = new ImageView(context);
        arrowView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        arrowView.setImageResource(R.drawable.msg_arrowright);
        arrowView.setColorFilter(new PorterDuffColorFilter(Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, targets.resourcesProvider), .5f), PorterDuff.Mode.SRC_IN));
        topView.addView(arrowView, LayoutHelper.createFrame(28, 28, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 38, 0, 0));

        final BackupImageView toView = new BackupImageView(context);
        toView.setRoundRadius(dp(28));
        if (target == null) {
            toView.setImageDrawable(walletAvatar(context, targets.resourcesProvider));
        } else {
            final AvatarDrawable avatarDrawable = new AvatarDrawable();
            avatarDrawable.setInfo(targets.currentAccount, target);
            toView.setForUserOrChat(target, avatarDrawable);
        }
        topView.addView(toView, LayoutHelper.createFrame(56, 56, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 48, 24, 0, -3.67f));

        final AlertDialog.Builder builder = new AlertDialog.Builder(context, targets.resourcesProvider);
        builder.setTopViewAspectRatio(-1);
        builder.setTopView(topView);
        builder.setTitle(title);
        builder.setMessage(AndroidUtilities.replaceTags(text));
        builder.setPositiveButton(getString(R.string.Proceed), (d, w) -> {
            if (targets.close != null) {
                targets.close.run();
            }
            proceed.run();
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        final AlertDialog dialog = builder.show();
        // the mockup has the text this much closer to the title than the alert's own margin
        final TextView message = dialog.getMessageTextView();
        if (message != null && message.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) message.getLayoutParams()).topMargin -= dp(MESSAGE_DY_DP);
            message.requestLayout();
        }
    }

    /** "your wallet", "your profile" or the bold name. */
    private static String placeOf(int currentAccount, TLObject peer) {
        if (peer == null) {
            return getString(R.string.FragmentUsernameYourWallet);
        } else if (peer instanceof TLGen_User && ((TLGen_User) peer).id == UserConfig.getInstance(currentAccount).getClientUserId()) {
            return getString(R.string.FragmentUsernameYourProfile);
        }
        return "**" + nameOf(peer) + "**";
    }

    /** The wallet's avatar: the wallet on a blue gradient circle. */
    private static Drawable walletAvatar(Context context, Theme.ResourcesProvider resourcesProvider) {
        final GradientDrawable circle = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {
            Theme.getColor(Theme.key_avatar_backgroundSaved, resourcesProvider), Theme.getColor(Theme.key_avatar_background2Saved, resourcesProvider)
        });
        circle.setShape(GradientDrawable.OVAL);
        final Drawable wallet = context.getResources().getDrawable(R.drawable.filled_wallet).mutate();
        final CombinedDrawable avatar = new CombinedDrawable(circle, wallet);
        avatar.setIconSize(dp(24), dp(24));
        return avatar;
    }

    /** A target: its avatar, name and what it is, or "currently used" in blue. The wallet has no peer. */
    public static class TargetRow extends UItem.UItemFactory<TargetRow.Cell> {
        static { setup(new TargetRow()); }

        static class Cell extends UserCell {
            private final Theme.ResourcesProvider resourcesProvider;
            private Drawable walletAvatar;
            private boolean wallet;

            Cell(Context context, Theme.ResourcesProvider resourcesProvider) {
                super(context, 6, 0, false, resourcesProvider);
                this.resourcesProvider = resourcesProvider;
                statusTextView.setTextSize(14);
                nameTextView.setTranslationY(-AndroidUtilities.dpf2(.33f));
                statusTextView.setTranslationY(-AndroidUtilities.dpf2(.67f));
            }

            void set(UItem item, boolean divider) {
                final int gray = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider);
                final int blue = Theme.getColor(Theme.key_telegram_color_text, resourcesProvider);
                setStatusColors(item.checked ? blue : gray, blue);
                wallet = item.object == null;
                if (wallet && walletAvatar == null) {
                    walletAvatar = UsernameAssign.walletAvatar(getContext(), resourcesProvider);
                }
                setData(item.object, item.text, item.subtext, 0, divider);
            }

            @Override
            public void update(int mask) {
                super.update(mask);
                if (wallet && walletAvatar != null) {
                    avatarImageView.setImageDrawable(walletAvatar);
                }
            }
        }

        @Override
        public Cell createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            return new Cell(context, resourcesProvider);
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            ((Cell) view).set(item, divider);
        }

        static UItem of(TLObject peer, CharSequence name, CharSequence status, boolean used) {
            final UItem item = UItem.ofFactory(TargetRow.class);
            item.object = peer;
            item.dialogId = peer instanceof TLGen_User ? ((TLGen_User) peer).id : peer instanceof TLGen_Chat ? -((TLGen_Chat) peer).id : 0;
            item.text = name;
            item.subtext = used ? getString(R.string.FragmentUsernameCurrentlyUsed) : status;
            item.checked = used;
            return item;
        }

        @Override
        public boolean equals(UItem a, UItem b) {
            return a.dialogId == b.dialogId;
        }

        @Override
        public boolean contentsEquals(UItem a, UItem b) {
            return a.dialogId == b.dialogId && a.checked == b.checked && TextUtils.equals(a.subtext, b.subtext);
        }
    }

    /**
     * The list over the card, with the header of {@link GiftRecipientSheet}: the simple glass header moves with the sheet's
     * top and stays at the top of the screen once the sheet gets there.
     */
    private static class TargetsSheet extends BottomSheetWithRecyclerListView {
        private static final int HEADER_GAP_DP = 8;
        /** The header's row in the list, after the sheet's own padding. */
        private static final int HEADER_ROW_POSITION = 1;

        private Targets targets;
        private UniversalAdapter adapter;
        private final SimpleActionBar simpleActionBar;
        private final Drawable headerFade;
        /** The scroll now is {@link #snap}'s own. */
        private boolean snapping;

        TargetsSheet(Targets targets) {
            super(targets.context, null, false, true, false, false, false, ActionBarType.FADING, targets.resourcesProvider);
            this.targets = targets;
            topPadding = 0.3f; // above the card's top, or its edge shows around the sheet's
            setBackgroundColorKey(Theme.key_windowBackgroundGray);

            // the simple header instead of the sheet's bar; the bar stays out of the views, its visibility still sets the status bar
            AndroidUtilities.removeFromParent(actionBar);
            showShadow = false;

            final BaseFragmentSimpleGlass glass = new BaseFragmentSimpleGlass(glassEngine, () -> getThemedColor(Theme.key_windowBackgroundGray));

            recyclerListView.setPadding(backgroundPaddingLeft, 0, backgroundPaddingLeft, AndroidUtilities.navigationBarHeight);
            recyclerListView.setClipToPadding(false);
            recyclerListView.setSections();
            recyclerListView.setOnScrollListener(new RecyclerView.OnScrollListener() {
                @Override
                public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                    if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                        snapping = false;
                    } else if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                        if (snapping) {
                            // wherever the snap has got to: when the list is too short for it, another one would never end
                            snapping = false;
                        } else {
                            snap();
                        }
                    }
                }

                @Override
                public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                    updateHeader();
                }
            });
            recyclerListView.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
                if (b - t != oldB - oldT) {
                    AndroidUtilities.runOnUIThread(() -> adapter.update(false)); // the space at the bottom
                }
            });
            recyclerListView.setOnItemClickListener((view, position) -> choose(targets, adapter.getItem(position - 1)));

            simpleActionBar = new SimpleActionBar(targets.context, resourcesProvider);
            simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
            simpleActionBar.setTitle(getTitle());
            simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
                @Override
                public void onItemClick(int id) {
                    if (id == -1) {
                        dismiss();
                    }
                }
            });
            glass.setViews((FrameLayout) containerView, recyclerListView, simpleActionBar, resourcesProvider);
            // the sheet is wider than the screen by its shadow
            AndroidUtilities.setViewLayoutMargins(simpleActionBar, backgroundPaddingLeft, 0, backgroundPaddingLeft, 0);
            headerFade = glass.createActionBarFadeDrawable(simpleActionBar);
            simpleActionBar.setBackground(headerFade);
            glassEngine.setRoot(containerView);

            adapter.update(false);
        }

        @Override
        protected CharSequence getTitle() {
            return getString(R.string.FragmentUsernameAssignTitle);
        }

        @Override
        protected RecyclerListView.SelectionAdapter createAdapter(RecyclerListView listView) {
            adapter = new UniversalAdapter(listView, getContext(), currentAccount, 0, this::fillItems, resourcesProvider);
            adapter.setApplyBackground(false);
            return adapter;
        }

        private void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
            adapter.itemsOffset = 1;
            if (targets == null) {
                return; // called from the super constructor, before the fields
            }
            items.add(UItem.asSpace(getHeaderRowHeight()));
            fillTargets(targets, items);
            int height = 0;
            for (int i = 1; i < items.size(); ++i) {
                final UItem item = items.get(i);
                height += item.instanceOf(TargetRow.class) ? dp(56) : item.viewType == UniversalAdapter.VIEW_TYPE_SPACE ? dp(SECTION_GAP_DP) : dp(40);
            }
            // enough for the sheet to reach the top of the screen, where the header stops; the heights above are the
            // smallest ones, a bit more scroll is fine
            final int listHeight = recyclerListView.getMeasuredHeight() > 0 ? recyclerListView.getMeasuredHeight() : AndroidUtilities.displaySize.y;
            items.add(UItem.asSpace(Math.max(0, listHeight - recyclerListView.getPaddingBottom() - AndroidUtilities.statusBarHeight - getHeaderRowHeight() - height + dp(2))));
        }

        private static int getHeaderRowHeight() {
            return ActionBar.getCurrentActionBarHeight() + dp(HEADER_GAP_DP);
        }

        /** A scroll never ends between the sheet's two places: it goes on to the nearest, where it opened or the top of the screen. */
        private void snap() {
            final RecyclerView.ViewHolder padding = recyclerListView.findViewHolderForAdapterPosition(0);
            final RecyclerView.ViewHolder header = recyclerListView.findViewHolderForAdapterPosition(HEADER_ROW_POSITION);
            if (padding == null || header == null || isDismissed()) {
                return;
            }
            final int toOpened = padding.itemView.getTop() - recyclerListView.getPaddingTop();
            final int toTop = header.itemView.getTop() + (int) recyclerListView.getY() - AndroidUtilities.statusBarHeight;
            if (toOpened >= 0 || toTop <= 0) {
                return;
            }
            final int dy = toTop <= -toOpened ? toTop : toOpened;
            if (!recyclerListView.canScrollVertically(dy)) {
                return;
            }
            snapping = true;
            recyclerListView.smoothScrollBy(0, dy, CubicBezierInterpolator.EASE_OUT_QUINT);
        }

        /** The header follows its row in the list, up to the top of the screen. */
        private void updateHeader() {
            float rowTop = recyclerListView.getChildCount() == 0 ? recyclerListView.getHeight() : 0;
            for (int i = 0; i < recyclerListView.getChildCount(); ++i) {
                final View child = recyclerListView.getChildAt(i);
                if (recyclerListView.getChildAdapterPosition(child) == HEADER_ROW_POSITION) {
                    rowTop = child.getY() + recyclerListView.getY();
                    break;
                }
            }
            final float translation = Math.max(0, rowTop - AndroidUtilities.statusBarHeight);
            simpleActionBar.setTranslationY(translation);
            // the fade under the header only at the top of the screen, over the content scrolled under it
            headerFade.setAlpha((int) (0xFF * Utilities.clamp01(1f - translation / dp(24))));
        }

        @Override
        protected void preDrawInternal(Canvas canvas, View parent) {
            updateHeader();
            super.preDrawInternal(canvas, parent);
        }

        @Override
        public void onConfigurationChanged(Configuration newConfig) {
            super.onConfigurationChanged(newConfig);
            adapter.update(false);
        }

        @Override
        protected int getBulletinBottomOffset() {
            return AndroidUtilities.navigationBarHeight;
        }
    }

    private static void assign(Targets targets, TLObject target) {
        final String username = "@" + targets.username;
        final boolean toBot = UserObject.isBot(target instanceof TLGen_User ? (TLGen_User) target : null);
        final AlertDialog progress = progress(targets);
        final boolean[] stopped = new boolean[1];
        final int requestId = requestAssign(targets.currentAccount, targets.username, target, (res, err) -> {
            if (stopped[0]) {
                return;
            }
            progress.dismiss();
            if (toBot && res instanceof TLGen_fragment_AssignUsernameResult_assignUsernameResultWallet) {
                payForBots(targets, (TLGen_User) target, (TLGen_fragment_AssignUsernameResult_assignUsernameResultWallet) res);
                return;
            }
            if (!(res instanceof TLGen_fragment_AssignUsernameResult_assignUsernameResultAssigned)) {
                showError(topBulletins(), err == null ? null : err.text);
                return;
            }
            UsernameBotPayment.onAssigned(targets.currentAccount, targets.username, toBot);
            final long dialogId = target instanceof TLGen_User ? ((TLGen_User) target).id : -((TLGen_Chat) target).id;
            showAssigned(targets.currentAccount, targets.card, targets.username, dialogId, formatString(R.string.FragmentUsernameAssigned, username, nameOf(target)));
        });
        progress.setOnCancelListener(d -> {
            stopped[0] = true;
            ConnectionsManager.getInstance(targets.currentAccount).cancelRequest(requestId, true);
            // the server may have done it already
            refreshCard(targets.currentAccount, targets.card, targets.username);
        });
        progress.showDelayed(PROGRESS_DELAY_MS);
    }

    /** The method is limited per user and per username: the wait is told at once instead of a request that hangs for it. */
    static int requestAssign(int currentAccount, String username, TLObject target, Utilities.Callback2<TLObject, TLRPC.TL_error> done) {
        final TLMethod_fragment_assignUsername req = new TLMethod_fragment_assignUsername();
        req.username = username;
        req.peer = MessagesController.getInputPeer(target);
        return ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> done.run(res, err)), ConnectionsManager.RequestFlagDoNotWaitFloodWait);
    }

    /**
     * The server wants the payment for bots: asks for it, unless one is already sent and only waits to be processed.
     * Only the server tells that a payment is taken (bot_allowed): the wallet's history isn't searched for it.
     */
    private static void payForBots(Targets targets, TLGen_User bot, TLGen_fragment_AssignUsernameResult_assignUsernameResultWallet tx) {
        if (UsernameBotPayment.isPending(targets.currentAccount, targets.username)) {
            UsernameBotPayment.setPendingBot(targets.currentAccount, targets.username, bot.id);
            topBulletins().createSimpleBulletin(R.raw.contact_check,
                AndroidUtilities.replaceTags(formatString(R.string.FragmentUsernameBotPayWait, "@" + targets.username, nameOf(bot)))).show();
            return;
        }
        if (!GramWallet.getInstance(targets.currentAccount).isReady()) {
            showError(topBulletins(), "WALLET_UNAVAILABLE");
            return;
        }
        UsernameBotPayment.show(targets.context, targets.currentAccount, targets.username, bot, tx, targets.resourcesProvider);
    }

    private static String nameOf(TLObject target) {
        if (target instanceof TLGen_User) {
            return UserObject.getUserName((TLGen_User) target);
        } else if (target instanceof TLGen_Chat) {
            return ((TLGen_Chat) target).title;
        }
        return getString(R.string.FragmentUsernameTargetWallet);
    }

    /** An error of fragment.assignUsername or of the wallet's send; nothing when the user closed the wallet's unlock. */
    static void showError(BulletinFactory bulletins, String error) {
        if (GramWallet.isCancelled(error)) {
            return;
        }
        final String text;
        if (error == null) {
            text = getString(R.string.UnknownError);
        } else if (error.startsWith("FLOOD_WAIT_")) {
            text = formatString(R.string.FloodWaitTime, LocaleController.formatDuration(Utilities.parseInt(error)));
        } else {
            switch (error) {
                case "COLLECTIBLE_NFT_NOT_OWNED":
                    text = getString(R.string.FragmentUsernameErrorNotOwned);
                    break;
                case "WALLET_UNAVAILABLE":
                    text = getString(R.string.FragmentUsernameErrorWallet);
                    break;
                case "ASSIGN_OWNER_INVALID":
                    text = getString(R.string.FragmentUsernameErrorTarget);
                    break;
                case "USERNAMES_ACTIVE_TOO_MUCH":
                    text = getString(R.string.UsernameActivateErrorMessage);
                    break;
                case GramWallet.ERROR_SEND_FAILED:
                case "WALLET_TRANSFER_SEND_FAILED":
                    text = getString(R.string.GiftOnchainErrorSendFailed);
                    break;
                case GramWallet.ERROR_SEND_UNCERTAIN:
                    text = getString(R.string.GiftOnchainErrorSendUncertain);
                    break;
                case GramWallet.ERROR_UNLOCK_FAILED:
                    text = getString(R.string.WalletErrorUnlockFailed);
                    break;
                case GramWallet.ERROR_UNSUPPORTED_SEND_MODE:
                    text = getString(R.string.GiftOnchainErrorUnsupported);
                    break;
                default:
                    text = BulletinFactory.errorText(error);
            }
        }
        bulletins.createErrorBulletin(text).show();
    }
}
