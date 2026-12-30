// [DICTATION] Candidate speech languages, most likely first. The server's languages for the chat
// (messages.getTranscriptionLangs, asked when a voice recording starts there) when it gave any; else, locally: the
// keyboard's languages (current subtype first) — none: the recognizers' own defaults. One tag per language ("ru-RU",
// "en-GB"): recognisers refuse a bare "en" more often than a tag with a region.
package org.telegram.ui.Dictation;

import android.content.Context;
import android.content.res.Resources;
import android.os.Build;
import android.os.LocaleList;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.inputmethod.InputMethodSubtype;

import org.telegram.PhoneFormat.CallingCodeInfo;
import org.telegram.PhoneFormat.PhoneFormat;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.Vector;
import org.telegram.tlgen.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;

public final class DictationLanguages {

    private DictationLanguages() {}

    private static final java.util.HashMap<java.lang.Long, ArrayList<String>> serverLanguages = new java.util.HashMap<>();
    private static final java.util.HashSet<String> requested = new java.util.HashSet<>();

    /** Asks the server once per chat (and account) which languages to detect between there. */
    public static void request(int currentAccount, long dialogId) {
        if (dialogId == 0 || !requested.add(currentAccount + "_" + dialogId)) return;
        final TLMethod_messages_getTranscriptionLangs req = new TLMethod_messages_getTranscriptionLangs();
        req.peer = MessagesController.getInstance(currentAccount).getInputPeer(dialogId);
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (res instanceof Vector.Strings) {
                final LinkedHashMap<String, String> byLanguage = new LinkedHashMap<>();
                for (String code : ((Vector.Strings) res).values) {
                    add(byLanguage, Locale.forLanguageTag(code.replace('_', '-')));
                }
                serverLanguages.put(dialogId, new ArrayList<>(byLanguage.values()));
                FileLog.d("Dictation: server languages for " + dialogId + ": " + ((Vector.Strings) res).values + " → " + byLanguage.values());
            } else {
                requested.remove(currentAccount + "_" + dialogId);
                FileLog.d("Dictation: server languages for " + dialogId + " failed: " + (err != null ? err.text : null));
            }
        }));
    }

    /** A voice message's candidates: the server's languages for the chat only, never the keyboard's (it's someone's speech). */
    public static ArrayList<String> collectForFile(long dialogId) {
        final ArrayList<String> server = serverLanguages.get(dialogId);
        return server != null ? new ArrayList<>(server) : new ArrayList<>();
    }

    public static ArrayList<String> collect(Context context, int currentAccount, long dialogId) {
        final ArrayList<String> server = serverLanguages.get(dialogId);
        if (server != null && !server.isEmpty()) {
            return new ArrayList<>(server);
        }
        final LinkedHashMap<String, String> byLanguage = new LinkedHashMap<>();
        addKeyboard(byLanguage, context);
        if (byLanguage.isEmpty()) {
            addFallbacks(byLanguage, currentAccount);
        }
        return new ArrayList<>(byLanguage.values());
    }

    /** [DICT-HOLD] only the keyboard's languages (current subtype first), never the server's for the chat;
     *  falls back to system, app, and account phone-country locales when keyboard subtypes are unavailable. */
    public static ArrayList<String> keyboard(Context context) {
        final LinkedHashMap<String, String> byLanguage = new LinkedHashMap<>();
        addKeyboard(byLanguage, context);
        if (byLanguage.isEmpty()) {
            addFallbacks(byLanguage, UserConfig.selectedAccount);
        }
        return new ArrayList<>(byLanguage.values());
    }

    /** The user's own languages for the settings' list, most likely first: the account's phone country, the app's
     *  language, the system's, then the keyboard's. One tag per language. */
    public static ArrayList<String> preferred(Context context, int currentAccount) {
        final LinkedHashMap<String, String> byLanguage = new LinkedHashMap<>();
        addPhoneCountry(byLanguage, currentAccount);
        addAppLocale(byLanguage);
        addSystemLocales(byLanguage);
        if (context != null) addKeyboard(byLanguage, context);
        return new ArrayList<>(byLanguage.values());
    }

    private static void addFallbacks(LinkedHashMap<String, String> out, int currentAccount) {
        addSystemLocales(out);
        addAppLocale(out);
        addPhoneCountry(out, currentAccount);
    }

    private static void addSystemLocales(LinkedHashMap<String, String> out) {
        try {
            if (Build.VERSION.SDK_INT >= 24) {
                final LocaleList list = Resources.getSystem().getConfiguration().getLocales();
                for (int i = 0; i < list.size(); i++) {
                    add(out, list.get(i));
                }
            }
            add(out, Locale.getDefault());
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static void addAppLocale(LinkedHashMap<String, String> out) {
        try {
            final LocaleController.LocaleInfo info = LocaleController.getInstance().getCurrentLocaleInfo();
            if (info != null && !TextUtils.isEmpty(info.shortName)) {
                add(out, Locale.forLanguageTag(info.shortName.replace('_', '-')));
            }
            add(out, LocaleController.getInstance().getCurrentLocale());
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static void addPhoneCountry(LinkedHashMap<String, String> out, int currentAccount) {
        try {
            if (!UserConfig.isValidAccount(currentAccount)) return;
            final TLGen_User user = UserConfig.getInstance(currentAccount).getCurrentUser();
            if (user == null || TextUtils.isEmpty(user.phone)) return;
            final CallingCodeInfo info = PhoneFormat.getInstance().findCallingCodeInfo(user.phone);
            if (info == null || info.countries == null) return;
            for (String country : info.countries) {
                if (TextUtils.isEmpty(country)) continue;
                if (Build.VERSION.SDK_INT >= 24) {
                    final android.icu.util.ULocale full = android.icu.util.ULocale.addLikelySubtags(new android.icu.util.ULocale("und-" + country));
                    if (!TextUtils.isEmpty(full.getLanguage()) && !"und".equals(full.getLanguage())) {
                        add(out, new Locale(full.getLanguage(), country));
                    }
                } else {
                    for (Locale loc : Locale.getAvailableLocales()) {
                        if (country.equalsIgnoreCase(loc.getCountry())) {
                            add(out, loc);
                            break;
                        }
                    }
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static void addKeyboard(LinkedHashMap<String, String> out, Context context) {
        try {
            final InputMethodManager imm = (InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm == null) return;
            add(out, subtypeLocale(imm.getCurrentInputMethodSubtype()));
            final String id = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
            for (InputMethodInfo imi : imm.getEnabledInputMethodList()) {
                if (!TextUtils.equals(imi.getId(), id)) continue;
                for (InputMethodSubtype subtype : imm.getEnabledInputMethodSubtypeList(imi, true)) {
                    add(out, subtypeLocale(subtype));
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static Locale subtypeLocale(InputMethodSubtype subtype) {
        if (subtype == null || !"keyboard".equals(subtype.getMode())) return null;
        String tag = Build.VERSION.SDK_INT >= 24 ? subtype.getLanguageTag() : null;
        if (TextUtils.isEmpty(tag)) {
            final String legacy = subtype.getLocale();
            tag = legacy == null ? null : legacy.replace('_', '-');
        }
        return TextUtils.isEmpty(tag) ? null : Locale.forLanguageTag(tag);
    }

    private static void add(LinkedHashMap<String, String> out, Locale locale) {
        if (locale == null) return;
        final String language = locale.getLanguage();
        if (TextUtils.isEmpty(language) || "und".equals(language) || out.containsKey(language)) return;
        String country = locale.getCountry();
        if (TextUtils.isEmpty(country) && Build.VERSION.SDK_INT >= 24) {
            country = android.icu.util.ULocale.addLikelySubtags(new android.icu.util.ULocale(language)).getCountry();
        }
        out.put(language, new Locale(language, country == null ? "" : country).toLanguageTag());
    }

    /** Same base language ("en-US" ~ "en-GB", "he" ~ "iw"). */
    public static boolean sameLanguage(String a, String b) {
        if (a == null || b == null) return false;
        return Locale.forLanguageTag(a.replace('_', '-')).getLanguage().equals(Locale.forLanguageTag(b.replace('_', '-')).getLanguage());
    }

    /** The entry of {@code list} for {@code tag}: the exact tag if present, else the first one of the same language. */
    public static String match(java.util.Collection<String> list, String tag) {
        if (list == null || tag == null) return null;
        for (String s : list) {
            if (s.equalsIgnoreCase(tag)) return s;
        }
        for (String s : list) {
            if (sameLanguage(s, tag)) return s;
        }
        return null;
    }
}
