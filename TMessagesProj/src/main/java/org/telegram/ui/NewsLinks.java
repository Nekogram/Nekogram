package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.ContactsContract;
import android.telephony.TelephonyManager;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.CharacterStyle;
import android.text.style.ClickableSpan;
import android.text.style.URLSpan;

import org.telegram.PhoneFormat.PhoneFormat;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_account;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.FormattedDateSpan;
import org.telegram.ui.Components.HashtagActivity;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LinkSpanDrawable;
import org.telegram.ui.Components.ScrimOptions;
import org.telegram.ui.Components.TextStyleSpan;
import org.telegram.ui.Components.URLSpanMono;
import org.telegram.ui.Components.URLSpanNoUnderline;
import org.telegram.ui.Components.URLSpanReplacement;
import org.telegram.ui.Components.URLSpanUserMention;
import org.telegram.ui.Components.voip.VoIPHelper;
import org.telegram.ui.Wallet.GramWallet;
import org.telegram.ui.Wallet.WalletEngine2;
import org.telegram.ui.Wallet.WalletSendEnterAmount;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/**
 * [NEWS-LINKS] Taps and long presses on the links of a News post, as in a chat (ChatActivity.didPressMessageUrl and its
 * menus): a hidden or suspicious URL asks first, a phone number, a date, a username, a TON address or a card opens its menu,
 * and a long press opens the link's menu over the blurred screen with the link lifted out of the post. What only a chat has
 * (bot commands, a reply's media timestamps, a link to a message of the same chat, URL login) is left out.
 */
public class NewsLinks {

    /** The host's part of an open (its telemetry; a mention it opens itself): true when it opened the link. */
    public interface OpenListener {
        boolean onOpen(MessageObject message, ClickableSpan span);
    }

    private final BaseFragment fragment;
    private final Theme.ResourcesProvider resourcesProvider;
    private final OpenListener listener;
    private Browser.Progress currentProgress;

    public NewsLinks(BaseFragment fragment, Theme.ResourcesProvider resourcesProvider, OpenListener listener) {
        this.fragment = fragment;
        this.resourcesProvider = resourcesProvider;
        this.listener = listener;
    }

    private int currentAccount() {
        return fragment.getCurrentAccount();
    }

    private MessagesController controller() {
        return MessagesController.getInstance(currentAccount());
    }

    // MARK: tap

    /** A tap on a link, after the host's {@link OpenListener} left it to us. */
    public void onClick(LinkSpanDrawable.LinksTextView view, MessageObject message, ArrayList<MessageObject> album, CharacterStyle span) {
        open(view, message, album, span, false);
    }

    private void open(LinkSpanDrawable.LinksTextView view, MessageObject message, ArrayList<MessageObject> album, CharacterStyle span, boolean fromMenu) {
        if (span == null || fragment.getParentActivity() == null) return;
        if (span instanceof URLSpanMono) {
            copyMono(message, (URLSpanMono) span);
        } else if (span instanceof URLSpanUserMention) {
            TLRPC.User user = controller().getUser(Utilities.parseLong(((URLSpanUserMention) span).getURL()));
            if (user != null) controller().openChatOrProfileWith(user, null, fragment, 0, false);
        } else if (span instanceof FormattedDateSpan) {
            FormattedDateSpan date = (FormattedDateSpan) span;
            showDateMenu(view, message, album, date, date.entity);
        } else if (span instanceof URLSpanNoUnderline) {
            String str = ((URLSpanNoUnderline) span).getURL();
            if (str == null) return;
            if (str.startsWith("tel:")) {
                showPhoneMenu(view, span, str.substring(4));
            } else if (str.startsWith("tonaddress:")) {
                showTonAddressMenu(view, span, str.substring(11));
            } else if (str.startsWith("card:")) {
                showCardMenu(view, span, str.substring(5));
            } else if (str.startsWith("/") || str.startsWith("video") || str.startsWith("audio")) {
                // a bot command, or a time in the post's own player: a chat's, nothing here
            } else {
                openClickableLink(view, span, str);
            }
        } else if (span instanceof URLSpan) {
            final String url = ((URLSpan) span).getURL();
            if (url == null) return;
            if (url.startsWith("tel:")) {
                showPhoneMenu(view, span, url.substring(4));
                return;
            }
            if (Browser.isGetPremiumUrl(url)) {
                Browser.openUrl(fragment.getParentActivity(), url.contains("://") ? url : "https://" + url);
                return;
            }
            // A text whose link is hidden asks first, as a suspicious URL does; from the link's menu the URL was seen.
            boolean forceAlert = !fromMenu && (span instanceof URLSpanReplacement && !url.startsWith("mailto:") || AndroidUtilities.shouldShowUrlInAlert(url));
            if (Browser.urlMustNotHaveConfirmation(url)) forceAlert = false;
            processExternalUrl(fromMenu ? 0 : 2, url, span, view, forceAlert);
        } else if (span instanceof ClickableSpan) {
            ((ClickableSpan) span).onClick(view);
        }
    }

    private boolean hostOpens(MessageObject message, CharacterStyle span) {
        return listener != null && span instanceof ClickableSpan && listener.onOpen(message, (ClickableSpan) span);
    }

    private void openClickableLink(LinkSpanDrawable.LinksTextView view, CharacterStyle span, String str) {
        String username = Browser.extractUsername(str);
        if (username != null) {
            username = username.toLowerCase();
            if (str.startsWith("@")) {
                controller().openByUserName(username, fragment, 0, makeProgress(view, span));
            } else {
                processExternalUrl(0, str, span, view, false);
            }
        } else if (str.startsWith("#") || str.startsWith("$")) {
            // No chat to search in: the hashtag across public posts (and the channel's, for #tag@channel).
            fragment.presentFragment(new HashtagActivity(str, resourcesProvider));
        } else {
            processExternalUrl(0, str, span, view, false);
        }
    }

    private void processExternalUrl(int type, String url, CharacterStyle span, LinkSpanDrawable.LinksTextView view, boolean forceAlert) {
        if (forceAlert || AndroidUtilities.shouldShowUrlInAlert(url)) {
            boolean forceNotInternalForApps = false;
            if (span instanceof URLSpanReplacement && ((URLSpanReplacement) span).getTextStyleRun() != null && (((URLSpanReplacement) span).getTextStyleRun().flags & TextStyleSpan.FLAG_STYLE_TEXT_URL) != 0) {
                forceNotInternalForApps = true;
            }
            AlertsCreator.showOpenUrlAlert(fragment, url, true, true, true, forceNotInternalForApps, makeProgress(view, span), resourcesProvider);
        } else {
            Browser.openUrl(fragment.getParentActivity(), Uri.parse(url), true, true, makeProgress(view, span));
        }
    }

    public void copyMono(MessageObject message, URLSpanMono span) {
        if (message != null && (message.messageOwner != null && message.messageOwner.noforwards || controller().isChatNoForwards(-message.getDialogId()))) {
            return;
        }
        span.copyToClipboard();
        BulletinFactory.of(fragment).createCopyBulletin(getString(R.string.TextCopied)).show();
    }

    /** The link shimmers while what it opens loads, as in a chat. */
    private Browser.Progress makeProgress(LinkSpanDrawable.LinksTextView view, CharacterStyle span) {
        if (currentProgress != null) {
            currentProgress.cancel(true);
            currentProgress = null;
        }
        if (view == null || span == null) return null;
        return currentProgress = new Browser.Progress() {
            @Override
            public void init() {
                view.setLoading(span);
            }

            @Override
            public void end(boolean replaced) {
                if (!replaced) {
                    AndroidUtilities.runOnUIThread(() -> view.setLoading(null), 240);
                }
            }
        };
    }

    // MARK: long press

    /** A long press on a link: its menu, as ChatActivity.didPressMessageUrl with longPress. */
    public void onLongClick(LinkSpanDrawable.LinksTextView view, MessageObject message, ArrayList<MessageObject> album, CharacterStyle span) {
        if (span == null || fragment.getParentActivity() == null) return;
        if (span instanceof URLSpanMono) {
            copyMono(message, (URLSpanMono) span);
        } else if (span instanceof URLSpanUserMention) {
            if (!hostOpens(message, span)) open(view, message, album, span, true);
        } else if (span instanceof FormattedDateSpan) {
            FormattedDateSpan date = (FormattedDateSpan) span;
            showDateMenu(view, message, album, date, date.entity);
        } else if (span instanceof URLSpanNoUnderline) {
            String str = ((URLSpanNoUnderline) span).getURL();
            if (str == null) return;
            if (str.startsWith("tel:")) {
                showPhoneMenu(view, span, str.substring(4));
            } else if (str.startsWith("tonaddress:")) {
                showTonAddressMenu(view, span, str.substring(11));
            } else if (str.startsWith("card:")) {
                showCardMenu(view, span, str.substring(5));
            } else if (str.startsWith("/") || str.startsWith("video") || str.startsWith("audio")) {
                // a chat's, nothing here
            } else if (str.startsWith("@")) {
                showUsernameMenu(view, span, str.substring(1));
            } else {
                showLinkMenu(view, message, album, span, str);
            }
        } else if (span instanceof URLSpan) {
            final String url = ((URLSpan) span).getURL();
            if (url == null) return;
            if (url.startsWith("tel:")) {
                showPhoneMenu(view, span, url.substring(4));
            } else {
                showLinkMenu(view, message, album, span, url);
            }
        }
    }

    private ScrimOptions makeScrim(ItemOptions options) {
        final ScrimOptions dialog = new ScrimOptions(fragment.getContext(), resourcesProvider);
        options.setOnDismiss(dialog::dismissFast);
        return dialog;
    }

    private void show(ScrimOptions dialog, ItemOptions options, LinkSpanDrawable.LinksTextView view, CharacterStyle span, CharSequence replaceText) {
        dialog.setItemOptions(options);
        dialog.setScrim(view, span, replaceText, Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider));
        fragment.showDialog(dialog);
    }

    /** As ChatActivity.didLongPressLink. */
    private void showLinkMenu(LinkSpanDrawable.LinksTextView view, MessageObject message, ArrayList<MessageObject> album, CharacterStyle span, String str) {
        final Context context = fragment.getParentActivity();
        // An open from this menu is the tap's open_link / open_iv.
        final Runnable feed = () -> hostOpens(message, span);
        final ItemOptions options = ItemOptions.makeOptions(fragment, view, true);
        final ScrimOptions dialog = makeScrim(options);

        final boolean allowCustomTabs = !Browser.isInternalUri(Uri.parse(str), null);
        final boolean inAppBrowser = controller().isWebBrowserOpenInApp(str);
        final boolean customTabs = inAppBrowser && allowCustomTabs;
        final boolean isHashtag = str.startsWith("#") || str.startsWith("$");
        final boolean isMail = str.startsWith("mailto:");

        if (!isMail) {
            options.add(customTabs && !isHashtag ? R.drawable.menu_website : R.drawable.msg_openin, getString(customTabs && !isHashtag ? R.string.OpenInTelegramBrowser2 : R.string.Open), () -> {
                if (customTabs && !isHashtag) {
                    feed.run();
                    Browser.openInTelegramBrowser(context, str, null);
                } else if (!hostOpens(message, span)) {
                    open(view, message, album, span, true);
                }
            });
        }
        if (customTabs && !isHashtag || isMail) {
            options.add(R.drawable.msg_openin, getString(R.string.OpenInSystemBrowser2), () -> {
                if (controller().isWebBrowserExceptionsLimitReached(true)) {
                    feed.run();
                    Browser.openInExternalBrowser(context, str, false);
                } else {
                    AlertsCreator.showOpenExternalBrowserAlert(context, resourcesProvider, str, true, true, (confirmed, checked) -> {
                        if (confirmed) {
                            if (checked) controller().addWebBrowserException(str, true);
                            feed.run();
                            Browser.openInExternalBrowser(context, str, false);
                        }
                    });
                }
            });
        } else if (!isMail && !isHashtag && allowCustomTabs && !inAppBrowser) {
            options.add(R.drawable.menu_website, getString(R.string.OpenInTelegramBrowser2), () -> {
                if (controller().isWebBrowserExceptionsLimitReached(false)) {
                    feed.run();
                    Browser.openInTelegramBrowser(context, str, null);
                } else {
                    AlertsCreator.showOpenExternalBrowserAlert(context, resourcesProvider, str, false, true, (confirmed, checked) -> {
                        if (confirmed) {
                            if (checked) controller().addWebBrowserException(str, false);
                            feed.run();
                            Browser.openInTelegramBrowser(context, str, null);
                        }
                    });
                }
            });
        }

        options.add(R.drawable.msg_copy, getString(isHashtag ? R.string.CopyHashtag : isMail ? R.string.CopyMail : R.string.CopyLink), () -> {
            AndroidUtilities.addToClipboard(isMail ? str.substring("mailto:".length()) : str);
            if (str.startsWith("@")) {
                BulletinFactory.of(fragment).createCopyBulletin(getString(R.string.UsernameCopied)).show();
            } else if (isHashtag) {
                BulletinFactory.of(fragment).createCopyBulletin(getString(R.string.HashtagCopied)).show();
            } else {
                BulletinFactory.of(fragment).createCopyLinkBulletin().show();
            }
        });

        if (!isMail && !isHashtag && !str.startsWith("@") && !str.startsWith("tg:")) {
            final String bypassLink = str.matches("(?i)^[a-z][a-z0-9+.-]*://.*") ? str : "https://" + str;
            options.add(R.drawable.msg_openin, "BypassCity", () -> tw.nekomimi.nekogram.bypass.BypassActivity.launch(context, tw.nekomimi.nekogram.bypass.BypassCityActivity.class, bypassLink));
            options.add(R.drawable.msg_openin, "bypass.vip", () -> tw.nekomimi.nekogram.bypass.BypassActivity.launch(context, tw.nekomimi.nekogram.bypass.BypassVipActivity.class, bypassLink));
        }

        if (inAppBrowser && !isHashtag && !isMail && !str.startsWith("tg:") && fragment.getFragmentView() instanceof android.widget.FrameLayout) {
            options.add(R.drawable.outline_saved_24, getString(R.string.WebBookmarkAdd), () -> {
                ArticleViewer.addBookmark(str, currentAccount(), (android.widget.FrameLayout) fragment.getFragmentView(), null, resourcesProvider);
            });
        }

        CharSequence replaceText = null;
        if (isMail) {
            SpannableString s = new SpannableString(str.substring(7));
            s.setSpan(span, 0, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            replaceText = s;
        } else if (span instanceof URLSpanReplacement) {
            // A text link shows its URL.
            String formattedUrl = Browser.formatUrlForDisplay(((URLSpanReplacement) span).getURL(), true);
            if (formattedUrl.length() > 204) formattedUrl = formattedUrl.substring(0, 204) + "…";
            SpannableString s = new SpannableString(formattedUrl);
            s.setSpan(span, 0, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            replaceText = s;
        }
        show(dialog, options, view, span, replaceText);
    }

    /** As ChatActivity.didLongPressUsername. */
    private void showUsernameMenu(LinkSpanDrawable.LinksTextView view, CharacterStyle span, String username) {
        final Browser.Progress progress = makeProgress(view, span);
        final TLObject cachedObject = controller().getUserOrChat(username);
        final Utilities.Callback2<TLObject, Boolean> open = (obj, selling) -> {
            progress.end();
            if (fragment.getParentActivity() == null) return;

            boolean isUser = false, isChannel = false;
            final long did;
            if (obj instanceof TLRPC.User) {
                did = ((TLRPC.User) obj).id;
                isUser = true;
            } else if (obj instanceof TLRPC.Chat) {
                did = -((TLRPC.Chat) obj).id;
                isChannel = ChatObject.isChannelAndNotMegaGroup((TLRPC.Chat) obj);
            } else did = 0;

            final ItemOptions options = ItemOptions.makeOptions(fragment, view, true);
            final ScrimOptions dialog = makeScrim(options);
            if (did != 0) {
                options.add(isChannel ? R.drawable.msg_channel : R.drawable.msg_discussion, getString(isChannel ? R.string.ViewChannel : R.string.SendMessage), () -> {
                    fragment.presentFragment(ChatActivity.of(did));
                });
            }
            options.add(R.drawable.msg_copy, getString(R.string.ProfileCopyUsername), () -> {
                dialog.dismiss();
                AndroidUtilities.addToClipboard("@" + username);
                BulletinFactory.of(fragment).createCopyBulletin(getString(R.string.UsernameCopied)).show();
            });
            if (selling) {
                options.add(R.drawable.outline_gram_24, getString(R.string.BuyUsernameOnFragment), () -> {
                    Browser.openUrl(fragment.getContext(), "https://fragment.com/username/" + username);
                });
            }
            options.addGap();
            if (did != 0) {
                options.addProfile(obj, getString(isUser ? R.string.ViewProfile : (isChannel ? R.string.ViewChannelProfile : R.string.ViewGroupProfile)), () -> {
                    fragment.presentFragment(ProfileActivity.of(did));
                });
            } else {
                options.addText(getString(R.string.NoUsernameFound2), 13, dp(200));
            }
            show(dialog, options, view, span, null);
        };
        final ConnectionsManager connections = ConnectionsManager.getInstance(currentAccount());
        TL_account.checkUsername req2 = new TL_account.checkUsername();
        req2.username = username;
        int reqId2 = connections.sendRequest(req2, (res2, err2) -> AndroidUtilities.runOnUIThread(() -> {
            final boolean selling = err2 != null && "USERNAME_PURCHASE_AVAILABLE".equals(err2.text);
            if (cachedObject != null || err2 == null && res2 instanceof TLRPC.TL_boolTrue) {
                open.run(cachedObject, selling);
            } else {
                TLRPC.TL_contacts_resolveUsername req = new TLRPC.TL_contacts_resolveUsername();
                req.username = username;
                int reqId = connections.sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                    TLObject obj = null;
                    if (res instanceof TLRPC.TL_contacts_resolvedPeer) {
                        TLRPC.TL_contacts_resolvedPeer r = (TLRPC.TL_contacts_resolvedPeer) res;
                        controller().putUsers(r.users, false);
                        controller().putChats(r.chats, false);
                        long did = DialogObject.getPeerDialogId(r.peer);
                        if (did >= 0) {
                            obj = controller().getUser(did);
                        } else {
                            obj = controller().getChat(-did);
                        }
                    }
                    open.run(obj, selling);
                }));
                progress.onCancel(() -> connections.cancelRequest(reqId, true));
                progress.init();
            }
        }));
        progress.onCancel(() -> connections.cancelRequest(reqId2, true));
        progress.init();
    }

    /** As ChatActivity.didLongPressFormattedDate; the reminder forwards the post (its album) to Saved Messages. */
    private void showDateMenu(LinkSpanDrawable.LinksTextView view, MessageObject message, ArrayList<MessageObject> album, CharacterStyle span, TLRPC.TL_messageEntityFormattedDate entity) {
        if (entity == null || message == null) return;
        final ArrayList<MessageObject> messages = album != null && !album.isEmpty() ? album : new ArrayList<>(Collections.singletonList(message));
        final long selfDialogId = UserConfig.getInstance(currentAccount()).getClientUserId();
        final String formattedDate = LocaleController.formatEntityFormattedDate(entity, true);

        final ItemOptions options = ItemOptions.makeOptions(fragment, view, true);
        final ScrimOptions dialog = makeScrim(options);
        options.add(R.drawable.msg_copy, getString(R.string.RelativeDateMenuCopy), () -> {
            dialog.dismiss();
            AndroidUtilities.addToClipboard(formattedDate);
            BulletinFactory.of(fragment).createCopyBulletin(getString(R.string.RelativeDateCopied)).show();
        });
        options.add(R.drawable.msg_calendar2, getString(R.string.RelativeDateMenuAddToACalendar), () -> {
            options.dontDismiss();
            final String description;
            if (!TextUtils.isEmpty(message.caption)) {
                description = message.caption.toString();
            } else if (!TextUtils.isEmpty(message.messageText)) {
                description = message.messageText.toString();
            } else {
                description = formattedDate;
            }
            final String title = description.length() > 21 ? description.substring(0, 21) + "..." : description;
            AndroidUtilities.createCalendarEvent(fragment.getParentActivity(), entity.date * 1000L, title, description, !entity.long_time && !entity.short_time);
            dialog.dismiss();
        });
        options.add(R.drawable.msg_notifications, getString(R.string.RelativeDateMenuSetAReminder), () -> {
            options.dontDismiss();
            AlertsCreator.createScheduleDatePickerDialog(fragment.getContext(), null, selfDialogId, entity.date, true, (notify, scheduleDate, scheduleRepeatPeriod) -> {
                if (notify) {
                    SendMessagesHelper.getInstance(currentAccount()).sendMessage(messages, selfDialogId, false, false, true, scheduleDate, 0, null, -1, 0, 0, null);
                    AndroidUtilities.runOnUIThread(() -> {
                        final Bulletin bulletin = BulletinFactory.createForwardedBulletin(fragment.getContext(), fragment, null, 1, selfDialogId, 1,
                            Theme.getColor(Theme.key_undo_background, resourcesProvider), Theme.getColor(Theme.key_undo_infoColor, resourcesProvider),
                            Bulletin.DURATION_PROLONG, true, null, null);
                        bulletin.allowBlur().show(true);
                    }, 400);
                    dialog.dismiss();
                }
            }, dialog::dismiss);
        });

        SpannableString s = new SpannableString(formattedDate);
        s.setSpan(span, 0, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        show(dialog, options, view, span, s);
    }

    /** As ChatActivity.didPressTonAddress. */
    private void showTonAddressMenu(LinkSpanDrawable.LinksTextView view, CharacterStyle span, String address) {
        final GramWallet wallet = GramWallet.getInstance(currentAccount());
        final boolean valid = WalletEngine2.isValidAddress(address);
        final TLRPC.User[] user = new TLRPC.User[1];
        final Runnable show = () -> {
            if (fragment.getParentActivity() == null) return;
            final ItemOptions options = ItemOptions.makeOptions(fragment, view, true);
            final ScrimOptions dialog = makeScrim(options);
            if (valid && controller().config.walletAvailable.get()) {
                options.add(R.drawable.ic_gram, getString(R.string.WalletSendMoney), () -> {
                    fragment.presentFragment(new WalletSendEnterAmount(address));
                });
            }
            options.add(R.drawable.msg_copy, getString(R.string.WalletCopyAddress), () -> {
                dialog.dismiss();
                AndroidUtilities.addToClipboard(address);
                BulletinFactory.of(fragment).createCopyBulletin(getString(R.string.WalletAddressCopiedBulletin)).show();
            });
            if (valid) {
                options.add(R.drawable.msg_search, getString(R.string.WalletViewInExplorer), () -> {
                    String baseUrl = controller().config.tonBlockchainExplorerUrl.get();
                    if (TextUtils.isEmpty(baseUrl)) {
                        baseUrl = "https://tonviewer.com/";
                    } else if (!baseUrl.endsWith("/")) {
                        baseUrl += "/";
                    }
                    Browser.openUrlInSystemBrowser(fragment.getContext(), baseUrl + Uri.encode(address));
                });
                options.addGap();
                if (user[0] != null) {
                    options.addDialog(currentAccount(), user[0].id, () -> fragment.presentFragment(ProfileActivity.of(user[0].id)));
                } else {
                    options.addText(getString(R.string.WalletAddressNoLinkedAccount), 13);
                }
            }
            show(dialog, options, view, span, null);
        };
        if (valid) {
            final Browser.Progress progress = makeProgress(view, span);
            final boolean[] cancelled = {false};
            if (progress != null) {
                progress.onCancel(() -> cancelled[0] = true);
                progress.init();
            }
            wallet.resolveWallet(address, (w, error) -> {
                if (cancelled[0]) return;
                if (progress != null) progress.end();
                user[0] = w != null && w.user_id != 0 ? controller().getUser(w.user_id) : null;
                show.run();
            });
        } else {
            show.run();
        }
    }

    /** As ChatActivity.didLongPressCard. */
    private void showCardMenu(LinkSpanDrawable.LinksTextView view, CharacterStyle span, String card) {
        final Browser.Progress progress = makeProgress(view, span);
        final ConnectionsManager connections = ConnectionsManager.getInstance(currentAccount());
        TLRPC.TL_payments_getBankCardData req = new TLRPC.TL_payments_getBankCardData();
        req.number = card;
        int reqId = connections.sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            progress.end();
            if (fragment.getParentActivity() == null) return;
            final ItemOptions options = ItemOptions.makeOptions(fragment, view, true);
            final ScrimOptions dialog = makeScrim(options);
            options.add(R.drawable.msg_copy, getString(R.string.CopyCardNumber), () -> {
                dialog.dismiss();
                AndroidUtilities.addToClipboard(card);
                BulletinFactory.of(fragment).createCopyBulletin(getString(R.string.CardNumberCopied)).show();
            });
            if (res instanceof TLRPC.TL_payments_bankCardData) {
                TLRPC.TL_payments_bankCardData i = (TLRPC.TL_payments_bankCardData) res;
                for (TLRPC.TL_bankCardOpenUrl d : i.open_urls) {
                    options.add(R.drawable.msg_payment_card, d.name, () -> Browser.openUrl(fragment.getContext(), d.url, true, false));
                }
                if (!TextUtils.isEmpty(i.title)) {
                    options.addGap();
                    options.addText(i.title, 13, dp(200));
                }
            }
            show(dialog, options, view, span, null);
        }), null, null, 0, controller().webFileDatacenterId, ConnectionsManager.ConnectionTypeGeneric, true);
        progress.onCancel(() -> connections.cancelRequest(reqId, true));
        progress.init();
    }

    /** As ChatActivity.didPressPhoneNumber. */
    private void showPhoneMenu(LinkSpanDrawable.LinksTextView view, CharacterStyle span, String phone) {
        final Browser.Progress progress = makeProgress(view, span);
        final ContactsController contacts = ContactsController.getInstance(currentAccount());
        final TLRPC.TL_contact contact = contacts.contactsByPhone.get(PhoneFormat.stripExceptNumbers(phone));
        final Utilities.Callback<TLRPC.User> open = user -> {
            if (fragment.getParentActivity() == null) return;
            final TLRPC.UserFull userInfo = user != null ? controller().getUserFull(user.id) : null;

            final ItemOptions options = ItemOptions.makeOptions(fragment, view, true);
            final ScrimOptions dialog = new ScrimOptions(fragment.getContext(), resourcesProvider);
            options.setOnDismiss(dialog::dismiss);

            final Utilities.Callback<Boolean> addToContacts = asNew -> {
                if (fragment.getParentActivity() == null) return;
                Intent intent;
                if (asNew) {
                    intent = new Intent(ContactsContract.Intents.Insert.ACTION);
                    intent.setType(ContactsContract.RawContacts.CONTENT_TYPE);
                } else {
                    intent = new Intent(Intent.ACTION_INSERT_OR_EDIT);
                    intent.setType(ContactsContract.Contacts.CONTENT_ITEM_TYPE);
                }
                if (user != null) {
                    intent.putExtra(ContactsContract.Intents.Insert.NAME, ContactsController.formatName(user.first_name, user.last_name));
                }
                ArrayList<ContentValues> data = new ArrayList<>();
                ContentValues row = new ContentValues();
                row.put(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE);
                row.put(ContactsContract.CommonDataKinds.Phone.NUMBER, withCountryCode(phone));
                row.put(ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE);
                data.add(row);
                intent.putExtra("finishActivityOnSaveCompleted", true);
                intent.putParcelableArrayListExtra(ContactsContract.Intents.Insert.DATA, data);
                fragment.getParentActivity().startActivity(intent);
            };
            ItemOptions subOptions = options.makeSwipeback();
            subOptions.add(R.drawable.ic_ab_back, getString(R.string.Back), options::closeSwipeback);
            subOptions.addGap();
            subOptions.add(R.drawable.msg_addbot, getString(R.string.CreateNewContact), () -> {
                options.dismiss();
                new NewContactBottomSheet(fragment, fragment.getContext()).setInitialPhoneNumber(phone, false).show();
            });
            subOptions.add(R.drawable.menu_contact_existing, getString(R.string.AddToExistingContact), () -> addToContacts.run(false));

            if (contact == null && (user == null || !contacts.contactsDict.containsKey(user.id))) {
                options.add(R.drawable.msg_contact_add, getString(R.string.AddToContacts), () -> options.openSwipeback(subOptions));
                options.addGap();
            }
            if (user == null) {
                options.add(R.drawable.menu_invit_telegram, getString(R.string.InviteToTelegramShort), () -> {
                    if (fragment.getParentActivity() == null) return;
                    try {
                        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.fromParts("sms", phone, null));
                        intent.putExtra("sms_body", contacts.getInviteText(1));
                        fragment.getParentActivity().startActivityForResult(intent, 500);
                    } catch (Exception e) {
                        FileLog.e(e);
                    }
                });
                options.add(R.drawable.msg_calls_regular, getString(R.string.VoiceCallViaCarrier), () -> Browser.openUrl(fragment.getContext(), "tel:" + phone));
                options.add(R.drawable.msg_copy, getString(R.string.CopyNumber), () -> {
                    AndroidUtilities.addToClipboard(phone);
                    BulletinFactory.of(fragment).createCopyBulletin(getString(R.string.PhoneCopied)).show();
                });
                options.addGap();
                options.addText(getString(R.string.NumberNotOnTelegram), 13);
            } else {
                options.add(R.drawable.msg_discussion, getString(R.string.SendMessage), () -> fragment.presentFragment(ChatActivity.of(user.id)));
                if (!UserObject.isUserSelf(user)) {
                    options.add(R.drawable.msg_calls, getString(R.string.VoiceCallViaTelegram), () -> {
                        VoIPHelper.startCall(user, false, userInfo != null && userInfo.video_calls_available, fragment.getParentActivity(), userInfo, fragment.getAccountInstance());
                    });
                    options.add(R.drawable.msg_videocall, getString(R.string.VideoCallViaTelegram), () -> {
                        VoIPHelper.startCall(user, true, userInfo != null && userInfo.video_calls_available, fragment.getParentActivity(), userInfo, fragment.getAccountInstance());
                    });
                }
                options.add(R.drawable.msg_calls_regular, getString(R.string.VoiceCallViaCarrier), () -> Browser.openUrl(fragment.getContext(), "tel:" + phone));
                options.add(R.drawable.msg_copy, getString(R.string.CopyNumber), () -> {
                    AndroidUtilities.addToClipboard(phone);
                    BulletinFactory.of(fragment).createCopyBulletin(getString(R.string.PhoneCopied)).show();
                });
                options.addGap();
                options.addProfile(user, getString(R.string.ViewProfile), () -> {
                    dialog.dismiss();
                    fragment.presentFragment(ProfileActivity.of(user.id));
                });
            }

            CharSequence replaceText = null;
            if (span instanceof URLSpanReplacement) {
                String formattedUrl = ((URLSpanReplacement) span).getURL();
                if (formattedUrl == null) formattedUrl = "";
                formattedUrl = formattedUrl.trim();
                if (formattedUrl.startsWith("tel:")) formattedUrl = formattedUrl.substring(4);
                if (formattedUrl.length() > 204) formattedUrl = formattedUrl.substring(0, 204) + "…";
                SpannableString s = new SpannableString(formattedUrl);
                s.setSpan(span, 0, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                replaceText = s;
            }
            show(dialog, options, view, span, replaceText);
        };
        if (contact != null) {
            TLRPC.User user = controller().getUser(contact.user_id);
            if (user != null) {
                open.run(user);
            } else {
                fragment.getMessagesStorage().getStorageQueue().postRunnable(() -> {
                    TLRPC.User user2 = fragment.getMessagesStorage().getUser(contact.user_id);
                    AndroidUtilities.runOnUIThread(() -> open.run(user2));
                });
            }
        } else {
            final ConnectionsManager connections = ConnectionsManager.getInstance(currentAccount());
            TLRPC.TL_contacts_resolvePhone req = new TLRPC.TL_contacts_resolvePhone();
            req.phone = PhoneFormat.stripExceptNumbers(phone);
            int reqId = connections.sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
                progress.end();
                TLRPC.User user = null;
                if (res instanceof TLRPC.TL_contacts_resolvedPeer) {
                    TLRPC.TL_contacts_resolvedPeer r = (TLRPC.TL_contacts_resolvedPeer) res;
                    controller().putUsers(r.users, false);
                    controller().putChats(r.chats, false);
                    long did = DialogObject.getPeerDialogId(r.peer);
                    if (did >= 0) user = controller().getUser(did);
                }
                open.run(user);
            }));
            progress.onCancel(() -> connections.cancelRequest(reqId, true));
            progress.init();
        }
    }

    /** A number without its country code gets the user's, as the chat's "Add to existing contact" does. */
    private String withCountryCode(String phone) {
        if (phone.startsWith("+")) return phone;
        String thisPhone = phone;
        TLRPC.User myself = UserConfig.getInstance(currentAccount()).getCurrentUser();
        HashMap<String, List<CountrySelectActivity.Country>> codesMap = new HashMap<>();
        try {
            BufferedReader reader = new BufferedReader(new InputStreamReader(ApplicationLoader.applicationContext.getResources().getAssets().open("countries.txt")));
            String line;
            while ((line = reader.readLine()) != null) {
                String[] args = line.split(";");
                CountrySelectActivity.Country countryWithCode = new CountrySelectActivity.Country();
                countryWithCode.name = args[2];
                countryWithCode.code = args[0];
                countryWithCode.shortname = args[1];
                List<CountrySelectActivity.Country> countryList = codesMap.get(args[0]);
                if (countryList == null) {
                    codesMap.put(args[0], countryList = new ArrayList<>());
                }
                countryList.add(countryWithCode);
            }
            reader.close();
        } catch (Exception e) {
            FileLog.e(e);
        }
        boolean foundCountry = false;
        String myphone = myself != null && myself.phone != null ? myself.phone : "";
        for (int a = Math.min(4, myphone.length()); a >= 1; a--) {
            String sub = myphone.substring(0, a);
            List<CountrySelectActivity.Country> country = codesMap.get(sub);
            if (country != null && country.size() > 0) {
                final String regionCode = country.get(0).code;
                if (regionCode.endsWith("0") && thisPhone.startsWith("0")) {
                    thisPhone = thisPhone.substring(1);
                }
                thisPhone = "+" + regionCode + thisPhone;
                foundCountry = true;
                break;
            }
        }
        if (!foundCountry) {
            final Context ctx = ApplicationLoader.applicationContext;
            final String regionCode = ctx != null ? ctx.getSystemService(TelephonyManager.class).getSimCountryIso().toUpperCase(Locale.US) : Locale.getDefault().getCountry();
            if (regionCode.endsWith("0") && thisPhone.startsWith("0")) {
                thisPhone = thisPhone.substring(1);
            }
            thisPhone = "+" + regionCode + thisPhone;
        }
        return thisPhone;
    }
}
