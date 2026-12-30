package org.telegram.ui.Components.Premium.boosts;

import android.os.Build;
import android.text.TextUtils;
import android.util.Pair;

import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.QueryProductDetailsParams;

import org.json.JSONObject;
import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BillingController;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.bots.BotWebViewSheet;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.PaymentFormActivity;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class BoostRepository {

    public static int prepareServerDate(long date) {
        long twoMinutes = 1000L * 60 * 2;
        if (date < System.currentTimeMillis() + twoMinutes) {
            date = System.currentTimeMillis() + twoMinutes;
        }
        return (int) (date / 1000L);
    }

    public static long giveawayAddPeersMax() {
        return MessagesController.getInstance(UserConfig.selectedAccount).config.giveawayAddPeersMax.get();
    }

    public static long giveawayPeriodMax() {
        return MessagesController.getInstance(UserConfig.selectedAccount).config.giveawayPeriodMax.get();
    }

    public static long giveawayCountriesMax() {
        return MessagesController.getInstance(UserConfig.selectedAccount).config.giveawayCountriesMax.get();
    }

    public static int giveawayBoostsPerPremium() {
        return (int) MessagesController.getInstance(UserConfig.selectedAccount).config.giveawayBoostsPerPremium.get();
    }

    public static boolean isMultiBoostsAvailable() {
        return MessagesController.getInstance(UserConfig.selectedAccount).config.boostsPerSentGift.get() > 0;
    }

    public static int boostsPerSentGift() {
        return (int) MessagesController.getInstance(UserConfig.selectedAccount).config.boostsPerSentGift.get();
    }

    public static void loadParticipantsCount(Utilities.Callback<HashMap<Long, Integer>> callback) {
        MessagesStorage storage = MessagesStorage.getInstance(UserConfig.selectedAccount);
        storage.getStorageQueue().postRunnable(() -> {
            HashMap<Long, Integer> participantsCountByChat = storage.getSmallGroupsParticipantsCount();
            if (participantsCountByChat == null || participantsCountByChat.isEmpty()) {
                return;
            }
            AndroidUtilities.runOnUIThread(() -> callback.run(participantsCountByChat));
        });
    }

    public static ArrayList<TLGen_InputPeer> getMyChannels(long currentChatId) {
        ArrayList<TLGen_InputPeer> peers = new ArrayList<>();
        final MessagesController messagesController = MessagesController.getInstance(UserConfig.selectedAccount);
        final ArrayList<TLGen_Dialog> dialogs = messagesController.getAllDialogs();
        for (int i = 0; i < dialogs.size(); ++i) {
            TLGen_Dialog dialog = dialogs.get(i);
            if (DialogObject.isChatDialog(dialog.id)) {
                TLGen_Chat chat = messagesController.getChat(-dialog.id);
                if (ChatObject.isBoostSupported(chat) && -dialog.id != currentChatId) {
                    peers.add(messagesController.getInputPeer(dialog.id));
                }
            }
        }
        return peers;
    }

    public static void payGiftCode(List<TLObject> users, TLGen_PremiumGiftCodeOption option, TLGen_Chat chat, TLRPC.TL_textWithEntities message, BaseFragment baseFragment, Utilities.Callback<Void> onSuccess, Utilities.Callback<TLRPC.TL_error> onError) {
        invalidateGiftOptionsToCache(UserConfig.selectedAccount);
        if (!isGoogleBillingAvailable()) {
            payGiftCodeByInvoice(users, option, chat, message, baseFragment, onSuccess, onError);
        } else {
            payGiftCodeByGoogle(users, option, chat, message, baseFragment, onSuccess, onError);
        }
    }

    public static boolean isGoogleBillingAvailable() {
        if (BuildVars.useInvoiceBilling()) {
            return false;
        }
        return BillingController.getInstance().isReady();
    }

    public static void payGiftCodeByInvoice(List<TLObject> users, TLGen_PremiumGiftCodeOption option, TLGen_Chat chat, TLRPC.TL_textWithEntities message, BaseFragment baseFragment, Utilities.Callback<Void> onSuccess, Utilities.Callback<TLRPC.TL_error> onError) {
        MessagesController controller = MessagesController.getInstance(UserConfig.selectedAccount);
        ConnectionsManager connection = ConnectionsManager.getInstance(UserConfig.selectedAccount);

        TLMethod_payments_getPaymentForm req = new TLMethod_payments_getPaymentForm();
        TLGen_InputInvoice_inputInvoicePremiumGiftCode invoice = new TLGen_InputInvoice_inputInvoicePremiumGiftCode();
        TLGen_InputStorePaymentPurpose_inputStorePaymentPremiumGiftCode payload = new TLGen_InputStorePaymentPurpose_inputStorePaymentPremiumGiftCode();

        payload.users = new ArrayList<>();
        for (TLObject user : users) {
            if (user instanceof TLGen_User) {
                payload.users.add(controller.getInputUser((TLGen_User) user));
            }
        }
        if (message != null && !TextUtils.isEmpty(message.text)) {
            payload.flags |= 2;
            payload.message = message;
        }

        if (chat != null) {
            payload.flags |= 1;
            payload.boost_peer = controller.getInputPeer(-chat.id);
        }

        payload.currency = option.currency;
        payload.amount = option.amount;

        invoice.purpose = payload;
        invoice.option = option;

        final JSONObject themeParams = BotWebViewSheet.makeThemeParams(baseFragment.getResourceProvider());
        if (themeParams != null) {
            req.theme_params = new TLGen_DataJSON();
            req.theme_params.data = themeParams.toString();
        }
        req.invoice = invoice;

        int requestId = connection.sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (error != null) {
                onError.run(error);
                return;
            }
            PaymentFormActivity paymentFormActivity = null;
            if (response instanceof TLGen_payments_PaymentForm) {
                TLGen_payments_PaymentForm form = (TLGen_payments_PaymentForm) response;
                form.invoice.recurring = true;
                controller.putUsers(form.users, false);
                paymentFormActivity = new PaymentFormActivity(form, invoice, baseFragment);
            } else if (response instanceof TLGen_payments_PaymentReceipt) {
                paymentFormActivity = new PaymentFormActivity((TLGen_payments_PaymentReceipt) response);
            }
            if (paymentFormActivity != null) {
                paymentFormActivity.setPaymentFormCallback(status -> {
                    if (status == PaymentFormActivity.InvoiceStatus.PAID) {
                        onSuccess.run(null);
                    } else if (status != PaymentFormActivity.InvoiceStatus.PENDING) {
                        onError.run(null);
                    }
                });
                LaunchActivity.getLastFragment().showAsSheet(paymentFormActivity, new BaseFragment.BottomSheetParams());
            } else {
                onError.run(null);
            }
        }));
    }

    public static void payGiftCodeByGoogle(List<TLObject> users, TLGen_PremiumGiftCodeOption option, TLGen_Chat chat, TLRPC.TL_textWithEntities message, BaseFragment baseFragment, Utilities.Callback<Void> onSuccess, Utilities.Callback<TLRPC.TL_error> onError) {
        MessagesController controller = MessagesController.getInstance(UserConfig.selectedAccount);
        ConnectionsManager connection = ConnectionsManager.getInstance(UserConfig.selectedAccount);
        TLGen_InputStorePaymentPurpose_inputStorePaymentPremiumGiftCode payload = new TLGen_InputStorePaymentPurpose_inputStorePaymentPremiumGiftCode();

        payload.users = new ArrayList<>();
        for (TLObject user : users) {
            if (user instanceof TLGen_User) {
                payload.users.add(controller.getInputUser((TLGen_User) user));
            }
        }
        if (chat != null) {
            payload.flags = 1;
            payload.boost_peer = controller.getInputPeer(-chat.id);
        }
        if (message != null && !TextUtils.isEmpty(message.text)) {
            payload.flags |= 2;
            payload.message = message;
        }

        QueryProductDetailsParams.Product product = QueryProductDetailsParams.Product.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP)
                .setProductId(option.store_product)
                .build();
        BillingController.getInstance().queryProductDetails(Arrays.asList(product), (billingResult, list) -> {
            ProductDetails.OneTimePurchaseOfferDetails offerDetails = list.get(0).getOneTimePurchaseOfferDetails();
            payload.currency = offerDetails.getPriceCurrencyCode();
            payload.amount = (long) ((offerDetails.getPriceAmountMicros() / Math.pow(10, 6)) * Math.pow(10, BillingController.getInstance().getCurrencyExp(option.currency)));

            TLMethod_payments_canPurchaseStore req = new TLMethod_payments_canPurchaseStore();
            req.purpose = payload;
            connection.sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                if (error != null) {
                    onError.run(error);
                    return;
                }
                if (response != null) {
                    BillingController.getInstance().addResultListener(list.get(0).getProductId(), billingResult1 -> {
                        if (billingResult.getResponseCode() == BillingClient.BillingResponseCode.OK) {
                            AndroidUtilities.runOnUIThread(() -> onSuccess.run(null));
                        }
                    });
                    BillingController.getInstance().setOnCanceled(() -> {
                        AndroidUtilities.runOnUIThread(() -> onError.run(null));
                    });
                    BillingController.getInstance().launchBillingFlow(
                            baseFragment.getParentActivity(), AccountInstance.getInstance(UserConfig.selectedAccount), payload,
                            Collections.singletonList(BillingFlowParams.ProductDetailsParams.newBuilder()
                                    .setProductDetails(list.get(0))
                                    .build())
                    );
                }
            }));
        });
    }

    public static void launchPreparedGiveaway(TLGen_PrepaidGiveaway prepaidGiveaway, List<TLObject> chats, List<TLObject> selectedCountries,
                                              TLGen_Chat chat, int date, boolean onlyNewSubscribers, boolean winnersVisible, boolean withAdditionPrize, int users, String prizeDesc,
                                              Utilities.Callback<Void> onSuccess, Utilities.Callback<TLRPC.TL_error> onError) {
        MessagesController controller = MessagesController.getInstance(UserConfig.selectedAccount);
        ConnectionsManager connection = ConnectionsManager.getInstance(UserConfig.selectedAccount);

        TLGen_InputStorePaymentPurpose finalPurpose;
        if (prepaidGiveaway instanceof TLGen_PrepaidGiveaway_prepaidGiveaway) {
            TLGen_InputStorePaymentPurpose_inputStorePaymentPremiumGiveaway purpose = new TLGen_InputStorePaymentPurpose_inputStorePaymentPremiumGiveaway();
            purpose.only_new_subscribers = onlyNewSubscribers;
            purpose.winners_are_visible = winnersVisible;
            purpose.prize_description = prizeDesc;
            purpose.until_date = date;
            purpose.flags |= 2;
            purpose.flags |= 4;
            if (withAdditionPrize) {
                purpose.flags |= 16;
            }
            purpose.random_id = System.currentTimeMillis();
            purpose.additional_peers = new ArrayList<>();
            purpose.boost_peer = controller.getInputPeer(-chat.id);
            purpose.currency = "";

            for (TLObject object : selectedCountries) {
                TLGen_help_Country country = (TLGen_help_Country) object;
                purpose.countries_iso2.add(country.iso2);
            }

            for (TLObject o : chats) {
                if (o instanceof TLGen_Chat) {
                    purpose.additional_peers.add(controller.getInputPeer(-((TLGen_Chat) o).id));
                }
            }

            finalPurpose = purpose;
        } else if (prepaidGiveaway instanceof TLGen_PrepaidGiveaway_prepaidStarsGiveaway) {
            TLGen_InputStorePaymentPurpose_inputStorePaymentStarsGiveaway purpose = new TLGen_InputStorePaymentPurpose_inputStorePaymentStarsGiveaway();
            purpose.only_new_subscribers = onlyNewSubscribers;
            purpose.winners_are_visible = winnersVisible;
            purpose.prize_description = prizeDesc;
            purpose.until_date = date;
            purpose.flags |= 2;
            purpose.flags |= 4;
            if (withAdditionPrize) {
                purpose.flags |= 16;
            }
            purpose.random_id = System.currentTimeMillis();
            purpose.additional_peers = new ArrayList<>();
            purpose.boost_peer = controller.getInputPeer(-chat.id);
            purpose.currency = "";

            purpose.stars = ((TLGen_PrepaidGiveaway_prepaidStarsGiveaway) prepaidGiveaway).stars;
            purpose.users = prepaidGiveaway.quantity;

            for (TLObject object : selectedCountries) {
                TLGen_help_Country country = (TLGen_help_Country) object;
                purpose.countries_iso2.add(country.iso2);
            }

            for (TLObject o : chats) {
                if (o instanceof TLGen_Chat) {
                    purpose.additional_peers.add(controller.getInputPeer(-((TLGen_Chat) o).id));
                }
            }

            finalPurpose = purpose;
        } else {
            return;
        }

        TLMethod_payments_launchPrepaidGiveaway req = new TLMethod_payments_launchPrepaidGiveaway();
        req.giveaway_id = prepaidGiveaway.id;
        req.peer = controller.getInputPeer(-chat.id);
        req.purpose = finalPurpose;
        connection.sendRequest(req, (response, error) -> {
            if (error != null) {
                AndroidUtilities.runOnUIThread(() -> onError.run(error));
                return;
            }
            if (response != null) {
                controller.processUpdates((TLGen_Updates) response, false);
                AndroidUtilities.runOnUIThread(() -> onSuccess.run(null));
            }
        });
    }

    public static void payGiveAway(List<TLObject> chats, List<TLObject> selectedCountries, TLGen_PremiumGiftCodeOption option,
                                   TLGen_Chat chat, int date, boolean onlyNewSubscribers, BaseFragment baseFragment,
                                   boolean winnersVisible, boolean withAdditionPrize, String prizeDesc,
                                   Utilities.Callback<Void> onSuccess, Utilities.Callback<TLRPC.TL_error> onError) {
        if (!isGoogleBillingAvailable()) {
            payGiveAwayByInvoice(chats, selectedCountries, option, chat, date, onlyNewSubscribers, baseFragment, winnersVisible, withAdditionPrize, prizeDesc, onSuccess, onError);
        } else {
            payGiveAwayByGoogle(chats, selectedCountries, option, chat, date, onlyNewSubscribers, baseFragment, winnersVisible, withAdditionPrize, prizeDesc, onSuccess, onError);
        }
    }

    public static void payGiveAwayByInvoice(List<TLObject> chats, List<TLObject> selectedCountries, TLGen_PremiumGiftCodeOption option,
                                            TLGen_Chat chat, int date, boolean onlyNewSubscribers, BaseFragment baseFragment,
                                            boolean winnersVisible, boolean withAdditionPrize, String prizeDesc,
                                            Utilities.Callback<Void> onSuccess, Utilities.Callback<TLRPC.TL_error> onError) {
        MessagesController controller = MessagesController.getInstance(UserConfig.selectedAccount);
        ConnectionsManager connection = ConnectionsManager.getInstance(UserConfig.selectedAccount);

        TLMethod_payments_getPaymentForm req = new TLMethod_payments_getPaymentForm();
        TLGen_InputInvoice_inputInvoicePremiumGiftCode invoice = new TLGen_InputInvoice_inputInvoicePremiumGiftCode();
        TLGen_InputStorePaymentPurpose_inputStorePaymentPremiumGiveaway payload = new TLGen_InputStorePaymentPurpose_inputStorePaymentPremiumGiveaway();

        payload.only_new_subscribers = onlyNewSubscribers;
        payload.winners_are_visible = winnersVisible;
        payload.prize_description = prizeDesc;
        payload.until_date = date;
        payload.flags |= 2;
        payload.flags |= 4;
        if (withAdditionPrize) {
            payload.flags |= 16;
        }
        payload.random_id = System.currentTimeMillis();
        payload.additional_peers = new ArrayList<>();
        for (TLObject o : chats) {
            if (o instanceof TLGen_Chat) {
                payload.additional_peers.add(controller.getInputPeer(-((TLGen_Chat) o).id));
            }
        }
        payload.boost_peer = controller.getInputPeer(-chat.id);
        payload.boost_peer = controller.getInputPeer(-chat.id);
        payload.currency = option.currency;
        payload.amount = option.amount;

        for (TLObject object : selectedCountries) {
            TLGen_help_Country country = (TLGen_help_Country) object;
            payload.countries_iso2.add(country.iso2);
        }

        invoice.purpose = payload;
        invoice.option = option;

        final JSONObject themeParams = BotWebViewSheet.makeThemeParams(baseFragment.getResourceProvider());
        if (themeParams != null) {
            req.theme_params = new TLGen_DataJSON();
            req.theme_params.data = themeParams.toString();
        }
        req.invoice = invoice;

        int requestId = connection.sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (error != null) {
                onError.run(error);
                return;
            }
            PaymentFormActivity paymentFormActivity = null;
            if (response instanceof TLGen_payments_PaymentForm) {
                TLGen_payments_PaymentForm form = (TLGen_payments_PaymentForm) response;
                form.invoice.recurring = true;
                controller.putUsers(form.users, false);
                paymentFormActivity = new PaymentFormActivity(form, invoice, baseFragment);
            } else if (response instanceof TLGen_payments_PaymentReceipt) {
                paymentFormActivity = new PaymentFormActivity((TLGen_payments_PaymentReceipt) response);
            }
            if (paymentFormActivity != null) {
                paymentFormActivity.setPaymentFormCallback(status -> {
                    if (status == PaymentFormActivity.InvoiceStatus.PAID) {
                        onSuccess.run(null);
                    } else if (status != PaymentFormActivity.InvoiceStatus.PENDING) {
                        onError.run(null);
                    }
                });
                LaunchActivity.getLastFragment().showAsSheet(paymentFormActivity, new BaseFragment.BottomSheetParams());
            } else {
                onError.run(null);
            }
        }));
    }

    public static void payGiveAwayByGoogle(List<TLObject> chats, List<TLObject> selectedCountries, TLGen_PremiumGiftCodeOption option,
                                           TLGen_Chat chat, int date, boolean onlyNewSubscribers, BaseFragment baseFragment,
                                           boolean winnersVisible, boolean withAdditionPrize, String prizeDesc,
                                           Utilities.Callback<Void> onSuccess, Utilities.Callback<TLRPC.TL_error> onError) {
        MessagesController controller = MessagesController.getInstance(UserConfig.selectedAccount);
        ConnectionsManager connection = ConnectionsManager.getInstance(UserConfig.selectedAccount);
        TLGen_InputStorePaymentPurpose_inputStorePaymentPremiumGiveaway payload = new TLGen_InputStorePaymentPurpose_inputStorePaymentPremiumGiveaway();

        payload.only_new_subscribers = onlyNewSubscribers;
        payload.winners_are_visible = winnersVisible;
        payload.prize_description = prizeDesc;
        payload.until_date = date;
        payload.flags |= 2;
        payload.flags |= 4;
        if (withAdditionPrize) {
            payload.flags |= 16;
        }
        payload.random_id = System.currentTimeMillis();
        payload.additional_peers = new ArrayList<>();
        for (TLObject o : chats) {
            if (o instanceof TLGen_Chat) {
                payload.additional_peers.add(controller.getInputPeer(-((TLGen_Chat) o).id));
            }
        }
        payload.boost_peer = controller.getInputPeer(-chat.id);
        for (TLObject object : selectedCountries) {
            TLGen_help_Country country = (TLGen_help_Country) object;
            payload.countries_iso2.add(country.iso2);
        }

        QueryProductDetailsParams.Product product = QueryProductDetailsParams.Product.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP)
                .setProductId(option.store_product)
                .build();
        BillingController.getInstance().queryProductDetails(Arrays.asList(product), (billingResult, list) -> {
            ProductDetails.OneTimePurchaseOfferDetails offerDetails = list.get(0).getOneTimePurchaseOfferDetails();
            payload.currency = offerDetails.getPriceCurrencyCode();
            payload.amount = (long) ((offerDetails.getPriceAmountMicros() / Math.pow(10, 6)) * Math.pow(10, BillingController.getInstance().getCurrencyExp(option.currency)));

            TLMethod_payments_canPurchaseStore req = new TLMethod_payments_canPurchaseStore();
            req.purpose = payload;
            connection.sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                if (error != null) {
                    onError.run(error);
                    return;
                }
                if (response != null) {
                    BillingController.getInstance().addResultListener(list.get(0).getProductId(), billingResult1 -> {
                        if (billingResult.getResponseCode() == BillingClient.BillingResponseCode.OK) {
                            AndroidUtilities.runOnUIThread(() -> onSuccess.run(null));
                        }
                    });
                    BillingController.getInstance().setOnCanceled(() -> {
                        AndroidUtilities.runOnUIThread(() -> onError.run(null));
                    });
                    BillingController.getInstance().launchBillingFlow(
                            baseFragment.getParentActivity(), AccountInstance.getInstance(UserConfig.selectedAccount), payload,
                            Collections.singletonList(BillingFlowParams.ProductDetailsParams.newBuilder()
                                    .setProductDetails(list.get(0))
                                    .build())
                    );
                }
            }));
        });
    }

    public static List<TLGen_PremiumGiftCodeOption> filterGiftOptions(List<TLGen_PremiumGiftCodeOption> list, int selected) {
        List<TLGen_PremiumGiftCodeOption> result = new ArrayList<>();
        for (TLGen_PremiumGiftCodeOption item : list) {
            boolean isAvailableInGoogleStore = item.store_product != null;
            if (item.users == selected) {
                result.add(item);
            }
        }
        if (result.isEmpty()) {
            for (TLGen_PremiumGiftCodeOption item : list) {
                if (item.users == 1) {
                    result.add(item);
                }
            }
        }
        return result;
    }

    public static List<TLGen_PremiumGiftCodeOption> filterGiftOptionsByBilling(List<TLGen_PremiumGiftCodeOption> list) {
        if (BoostRepository.isGoogleBillingAvailable()) {
            List<TLGen_PremiumGiftCodeOption> result = new ArrayList<>();
            for (TLGen_PremiumGiftCodeOption item : list) {
                boolean isAvailableInGoogleStore = item.store_product != null;
                if (isAvailableInGoogleStore) {
                    result.add(item);
                }
            }
            return result;
        } else {
            return list;
        }
    }

    public static void loadCountriesForPolls(Utilities.Callback<Pair<Map<String, List<TLGen_help_Country>>, List<String>>> onDone) {
        ConnectionsManager connection = ConnectionsManager.getInstance(UserConfig.selectedAccount);

        TLMethod_help_getCountriesList req = new TLMethod_help_getCountriesList();
        req.lang_code = LocaleController.getInstance().getCurrentLocaleInfo() != null ? LocaleController.getInstance().getCurrentLocaleInfo().getLangCode() : Locale.getDefault().getCountry();
        int reqId = connection.sendRequest(req, (response, error) -> {
            if (response != null) {
                TLGen_help_CountriesList_countriesList help_countriesList = (TLGen_help_CountriesList_countriesList) response;
                Map<String, List<TLGen_help_Country>> countriesMap = new HashMap<>();
                List<String> sortedLetters = new ArrayList<>();

                for (int i = 0; i < help_countriesList.countries.size(); i++) {
                    TLGen_help_Country country = help_countriesList.countries.get(i);
                    final boolean isFragment = country.iso2.equalsIgnoreCase("FT");
                    if (country.name != null) {
                        country.default_name = country.name;
                    }
                    if (country.hidden && !isFragment) {
                        continue;
                    }
                    if (isFragment) {
                        country.name = country.default_name = LocaleController.getString(R.string.Fragment);
                    }

                    String letter = country.default_name.substring(0, 1).toUpperCase();
                    List<TLGen_help_Country> arr = countriesMap.get(letter);
                    if (arr == null) {
                        arr = new ArrayList<>();
                        countriesMap.put(letter, arr);
                        sortedLetters.add(letter);
                    }
                    arr.add(country);
                }

                Comparator<String> comparator;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    Collator collator = Collator.getInstance(LocaleController.getInstance().getCurrentLocale() != null ? LocaleController.getInstance().getCurrentLocale() : Locale.getDefault());
                    comparator = collator::compare;
                } else {
                    comparator = String::compareTo;
                }
                Collections.sort(sortedLetters, comparator);
                for (List<TLGen_help_Country> arr : countriesMap.values()) {
                    Collections.sort(arr, (country, country2) -> comparator.compare(country.default_name, country2.default_name));
                }
                AndroidUtilities.runOnUIThread(() -> onDone.run(new Pair<>(countriesMap, sortedLetters)));
            }
        });
    }

    public static void loadCountries(Utilities.Callback<Pair<Map<String, List<TLGen_help_Country>>, List<String>>> onDone) {
        ConnectionsManager connection = ConnectionsManager.getInstance(UserConfig.selectedAccount);

        TLMethod_help_getCountriesList req = new TLMethod_help_getCountriesList();
        req.lang_code = LocaleController.getInstance().getCurrentLocaleInfo() != null ? LocaleController.getInstance().getCurrentLocaleInfo().getLangCode() : Locale.getDefault().getCountry();
        int reqId = connection.sendRequest(req, (response, error) -> {
            if (response != null) {
                TLGen_help_CountriesList_countriesList help_countriesList = (TLGen_help_CountriesList_countriesList) response;
                Map<String, List<TLGen_help_Country>> countriesMap = new HashMap<>();
                List<String> sortedLetters = new ArrayList<>();

                for (int i = 0; i < help_countriesList.countries.size(); i++) {
                    TLGen_help_Country country = help_countriesList.countries.get(i);
                    if (country.name != null) {
                        country.default_name = country.name;
                    }
                    if (country.hidden) {
                        continue;
                    }
                    if (country.iso2.equalsIgnoreCase("FT")) {
                        continue;
                    }
                    String letter = country.default_name.substring(0, 1).toUpperCase();
                    List<TLGen_help_Country> arr = countriesMap.get(letter);
                    if (arr == null) {
                        arr = new ArrayList<>();
                        countriesMap.put(letter, arr);
                        sortedLetters.add(letter);
                    }
                    arr.add(country);
                }

                Comparator<String> comparator;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    Collator collator = Collator.getInstance(LocaleController.getInstance().getCurrentLocale() != null ? LocaleController.getInstance().getCurrentLocale() : Locale.getDefault());
                    comparator = collator::compare;
                } else {
                    comparator = String::compareTo;
                }
                Collections.sort(sortedLetters, comparator);
                for (List<TLGen_help_Country> arr : countriesMap.values()) {
                    Collections.sort(arr, (country, country2) -> comparator.compare(country.default_name, country2.default_name));
                }
                AndroidUtilities.runOnUIThread(() -> onDone.run(new Pair<>(countriesMap, sortedLetters)));
            }
        });
    }

    private static HashMap<Integer, Pair<Long, List<TLGen_PremiumGiftCodeOption>>> cachedGiftOptions;
    public static List<TLGen_PremiumGiftCodeOption> getCachedGiftOptions(int currentAccount) {
        if (cachedGiftOptions == null) return null;
        Pair<Long, List<TLGen_PremiumGiftCodeOption>> pair = cachedGiftOptions.get(currentAccount);
        if (pair != null && System.currentTimeMillis() - pair.first < 1000 * 60 * 30) {
            return pair.second;
        }
        return null;
    }

    public static void saveGiftOptionsToCache(int currentAccount, List<TLGen_PremiumGiftCodeOption> options) {
        if (cachedGiftOptions == null) cachedGiftOptions = new HashMap<>();
        cachedGiftOptions.put(currentAccount, new Pair<>(System.currentTimeMillis(), options));
    }

    public static void invalidateGiftOptionsToCache(int currentAccount) {
        if (cachedGiftOptions != null) {
            cachedGiftOptions.remove(currentAccount);
        }
    }

    public static int loadGiftOptions(int currentAccount, TLGen_Chat chat, Utilities.Callback<List<TLGen_PremiumGiftCodeOption>> onDone) {
        if (chat == null) {
            List<TLGen_PremiumGiftCodeOption> cached = getCachedGiftOptions(currentAccount);
            if (cached != null) {
                onDone.run(cached);
                return -1;
            }
        }

        MessagesController controller = MessagesController.getInstance(currentAccount);
        ConnectionsManager connection = ConnectionsManager.getInstance(currentAccount);
        TLMethod_payments_getPremiumGiftCodeOptions req = new TLMethod_payments_getPremiumGiftCodeOptions();
        if (chat != null) {
            req.boost_peer = controller.getInputPeer(-chat.id);
        }

        return connection.sendRequest(req, (response, error) -> {
            if (response instanceof Vector) {
                final Vector<TLGen_PremiumGiftCodeOption> vector = (Vector) response;
                final List<TLGen_PremiumGiftCodeOption> result = new ArrayList<>();
                final List<QueryProductDetailsParams.Product> products = new ArrayList<>();
                for (int i = 0; i < vector.objects.size(); i++) {
                    final TLGen_PremiumGiftCodeOption object = vector.objects.get(i);
                    result.add(object);
                    if (object.store_product != null) {
                        products.add(QueryProductDetailsParams.Product.newBuilder()
                                .setProductType(BillingClient.ProductType.INAPP)
                                .setProductId(object.store_product)
                                .build());
                    }
                }
                if (products.isEmpty() || !isGoogleBillingAvailable()) {
                    AndroidUtilities.runOnUIThread(() -> {
                        if (chat == null) {
                            saveGiftOptionsToCache(currentAccount, result);
                        }
                        onDone.run(result);
                    });
                    return;
                }
                BillingController.getInstance().queryProductDetails(products, (billingResult, list) -> {
                    for (ProductDetails productDetails : list) {
                        ProductDetails.OneTimePurchaseOfferDetails offerDetails = productDetails.getOneTimePurchaseOfferDetails();
                        for (TLGen_PremiumGiftCodeOption option : result) {
                            if (option.store_product != null && option.store_product.equals(productDetails.getProductId())) {
                                option.amount = (long) ((offerDetails.getPriceAmountMicros() / Math.pow(10, 6)) * Math.pow(10, BillingController.getInstance().getCurrencyExp(option.currency)));
                                option.currency = offerDetails.getPriceCurrencyCode();
                                break;
                            }
                        }
                    }
                    AndroidUtilities.runOnUIThread(() -> {
                        if (chat == null) {
                            saveGiftOptionsToCache(currentAccount, result);
                        }
                        onDone.run(result);
                    });
                });
            }
        });
    }

    public static int searchContacts(String query, boolean allowBots, Utilities.Callback<List<TLGen_User>> onDone) {
        MessagesController controller = MessagesController.getInstance(UserConfig.selectedAccount);
        ConnectionsManager connection = ConnectionsManager.getInstance(UserConfig.selectedAccount);
        if (query == null || query.isEmpty()) {
            AndroidUtilities.runOnUIThread(() -> onDone.run(Collections.emptyList()));
            return 0;
        }
        TLMethod_contacts_search req = new TLMethod_contacts_search();
        req.q = query;
        req.limit = 50;
        return connection.sendRequest(req, (response, error) -> {
            if (response instanceof TLGen_contacts_Found) {
                TLGen_contacts_Found res = (TLGen_contacts_Found) response;
                controller.putUsers(res.users, false);
                List<TLGen_User> result = new ArrayList<>();
                for (int a = 0; a < res.users.size(); a++) {
                    TLGen_User user = res.users.get(a);
                    if (!user.self && !UserObject.isDeleted(user) && (allowBots || !user.bot) && !UserObject.isService(user.id)) {
                        result.add(user);
                    }
                }
                AndroidUtilities.runOnUIThread(() -> onDone.run(result));
            }
        });
    }

    public static void searchContactsLocally(String query, boolean allowBots, Utilities.Callback<List<TLGen_User>> onDone) {
        final int currentAccount = UserConfig.selectedAccount;
        final ArrayList<TLGen_User> users = new ArrayList<>();
        final ArrayList<TLGen_Contact> contacts = ContactsController.getInstance(currentAccount).contacts;
        if (contacts == null || contacts.isEmpty()) {
            ContactsController.getInstance(currentAccount).loadContacts(false, 0);
        }
        final MessagesController messagesController = MessagesController.getInstance(currentAccount);
        final String q = query.toLowerCase();
        final String qt = AndroidUtilities.translitSafe(q);
        if (contacts != null) {
            for (int i = 0; i < contacts.size(); ++i) {
                final TLGen_Contact contact = contacts.get(i);
                if (contact != null) {
                    final TLGen_User user = messagesController.getUser(contact.user_id);
                    if (user == null || !allowBots && user.bot || UserObject.isService(user.id) || UserObject.isUserSelf(user)) continue;
                    final String u = UserObject.getUserName(user).toLowerCase();
                    final String ut = AndroidUtilities.translitSafe(u);
                    if (u.startsWith(q) || u.contains(" " + q) || ut.startsWith(qt) || ut.contains(" " + qt)) {
                        users.add(user);
                    } else if (user.usernames != null) {
                        for (int j = 0; j < user.usernames.size(); ++j) {
                            TLGen_Username username = user.usernames.get(j);
                            if (username == null || !username.active) continue;
                            final String us = username.username.toLowerCase();
                            if (us.startsWith(q) || us.contains("_" + q) || us.startsWith(qt) || us.contains(" " + qt)) {
                                users.add(user);
                                break;
                            }
                        }
                    } else if (user.username != null) {
                        final String us = user.username.toLowerCase();
                        if (us.startsWith(q) || us.contains("_" + q) || us.startsWith(qt) || us.contains(" " + qt)) {
                            users.add(user);
                        }
                    }
                }
            }
        }
        onDone.run(users);
    }

    public static void searchChats(long currentChatId, int guid, String query, int count, Utilities.Callback<List<TLGen_InputPeer>> onDone) {
        MessagesController controller = MessagesController.getInstance(UserConfig.selectedAccount);
        ConnectionsManager connection = ConnectionsManager.getInstance(UserConfig.selectedAccount);

        TLMethod_contacts_search req = new TLMethod_contacts_search();
        req.q = query;
        req.limit = 50;

        int reqId = connection.sendRequest(req, (response, error) -> {
            if (response instanceof TLGen_contacts_Found) {
                TLGen_contacts_Found res = (TLGen_contacts_Found) response;
                controller.putChats(res.chats, false);
                List<TLGen_InputPeer> result = new ArrayList<>();
                for (int a = 0; a < res.chats.size(); a++) {
                    TLGen_Chat chat = res.chats.get(a);
                    TLGen_InputPeer inputPeer = MessagesController.getInputPeer(chat);
                    if (chat.id != currentChatId && ChatObject.isBoostSupported(chat)) {
                        result.add(inputPeer);
                    }
                }
                AndroidUtilities.runOnUIThread(() -> onDone.run(result));
            }
        });
    }

    public static void loadChatParticipants(long chatId, int guid, String query, int offset, int count, Utilities.Callback<List<TLGen_InputPeer>> onDone) {
        MessagesController controller = MessagesController.getInstance(UserConfig.selectedAccount);
        ConnectionsManager connection = ConnectionsManager.getInstance(UserConfig.selectedAccount);

        TLMethod_channels_getParticipants req = new TLMethod_channels_getParticipants();
        req.channel = controller.getInputChannel(chatId);
        req.filter = query == null ? new TLGen_ChannelParticipantsFilter_channelParticipantsRecent() : new TLGen_ChannelParticipantsFilter_channelParticipantsSearch();
        req.filter.q = query == null ? "" : query;
        req.offset = offset;
        req.limit = count;

        int reqId = connection.sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (response instanceof TLGen_channels_ChannelParticipants_channelParticipants) {
                TLGen_channels_ChannelParticipants_channelParticipants res = ((TLGen_channels_ChannelParticipants_channelParticipants) response);
                controller.putUsers(res.users, false);
                controller.putChats(res.chats, false);
                long selfId = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
                List<TLGen_InputPeer> result = new ArrayList<>();
                for (int a = 0; a < res.participants.size(); a++) {
                    TLGen_Peer peer = res.participants.get(a).peer;
                    if (peer != null && MessageObject.getPeerId(peer) != selfId) {
                        TLGen_User user = controller.getUser(peer.user_id);
                        if (user != null && !UserObject.isDeleted(user) && !user.bot) {
                            result.add(controller.getInputPeer(peer));
                        }
                    }
                }
                onDone.run(result);
            }
        }));
    }

    public static void checkGiftCode(String slug, Utilities.Callback<TLRPC.TL_payments_checkedGiftCode> onDone, Utilities.Callback<TLRPC.TL_error> onError) {
        ConnectionsManager connection = ConnectionsManager.getInstance(UserConfig.selectedAccount);
        MessagesController controller = MessagesController.getInstance(UserConfig.selectedAccount);
        TLMethod_payments_checkGiftCode req = new TLMethod_payments_checkGiftCode();
        req.slug = slug;
        int reqId = connection.sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (response instanceof TLRPC.TL_payments_checkedGiftCode) {
                TLRPC.TL_payments_checkedGiftCode checkedGiftCode = (TLRPC.TL_payments_checkedGiftCode) response;
                controller.putChats(checkedGiftCode.chats, false);
                controller.putUsers(checkedGiftCode.users, false);
                onDone.run((TLRPC.TL_payments_checkedGiftCode) response);
            }
            onError.run(error);
        }));
    }

    public static void applyGiftCode(String slug, Utilities.Callback<Void> onDone, Utilities.Callback<TLRPC.TL_error> onError) {
        ConnectionsManager connection = ConnectionsManager.getInstance(UserConfig.selectedAccount);
        TLMethod_payments_applyGiftCode req = new TLMethod_payments_applyGiftCode();
        req.slug = slug;
        int reqId = connection.sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (error != null) {
                onError.run(error);
                return;
            }
            onDone.run(null);
        }), ConnectionsManager.RequestFlagFailOnServerErrors);
    }

    public static void getGiveawayInfo(MessageObject messageObject, Utilities.Callback<TLGen_payments_GiveawayInfo> onDone, Utilities.Callback<TLRPC.TL_error> onError) {
        ConnectionsManager connection = ConnectionsManager.getInstance(UserConfig.selectedAccount);
        MessagesController controller = MessagesController.getInstance(UserConfig.selectedAccount);
        TLMethod_payments_getGiveawayInfo req = new TLMethod_payments_getGiveawayInfo();
        req.msg_id = messageObject.getId();
        req.peer = controller.getInputPeer(MessageObject.getPeerId(messageObject.messageOwner.peer_id));
        int reqId = connection.sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (error != null) {
                onError.run(error);
                return;
            }
            if (response instanceof TLGen_payments_GiveawayInfo) {
                onDone.run((TLGen_payments_GiveawayInfo) response);
            }
        }));
    }

    public static void getMyBoosts(Utilities.Callback<TLGen_premium_MyBoosts> onDone, Utilities.Callback<TLRPC.TL_error> onError) {
        ConnectionsManager connection = ConnectionsManager.getInstance(UserConfig.selectedAccount);
        MessagesController controller = MessagesController.getInstance(UserConfig.selectedAccount);
        TLMethod_premium_getMyBoosts req = new TLMethod_premium_getMyBoosts();
        int reqId = connection.sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (error != null) {
                onError.run(error);
                return;
            }
            if (response instanceof TLGen_premium_MyBoosts) {
                TLGen_premium_MyBoosts myBoosts = (TLGen_premium_MyBoosts) response;
                controller.putUsers(myBoosts.users, false);
                controller.putChats(myBoosts.chats, false);
                onDone.run(myBoosts);
            }
        }));
    }

    public static void applyBoost(long dialogId, List<Integer> slots, Utilities.Callback<TLGen_premium_MyBoosts> onDone, Utilities.Callback<TLRPC.TL_error> onError) {
        ConnectionsManager connection = ConnectionsManager.getInstance(UserConfig.selectedAccount);
        MessagesController controller = MessagesController.getInstance(UserConfig.selectedAccount);
        TLMethod_premium_applyBoost req = new TLMethod_premium_applyBoost();
        req.peer = controller.getInputPeer(-dialogId);
        req.flags |= 1;
        req.slots.addAll(slots);
        connection.sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (error != null) {
                onError.run(error);
                return;
            }
            if (response instanceof TLGen_premium_MyBoosts) {
                TLGen_premium_MyBoosts myBoosts = (TLGen_premium_MyBoosts) response;
                controller.putUsers(myBoosts.users, false);
                controller.putChats(myBoosts.chats, false);
                onDone.run(myBoosts);
            }
        }), ConnectionsManager.RequestFlagInvokeAfter | ConnectionsManager.RequestFlagFailOnServerErrors);
    }
}
