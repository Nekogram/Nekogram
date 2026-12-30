/*
 * This is the source code of Telegram for Android v. 5.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.messenger;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;

import com.google.android.gms.auth.api.phone.SmsRetriever;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.common.api.CommonStatusCodes;
import com.google.android.gms.common.api.Status;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SmsReceiver extends BroadcastReceiver {

    /** Subscription that received the last retrieved SMS, -1 when the system didn't tell. */
    public static volatile int lastSubscriptionId = -1;

    /** SMS Retriever outcome for the SIM binding diagnostics: received, timeout, error; null while waiting. */
    public static volatile String retrieverResult;
    /** Platform status name of a Retriever failure (TIMEOUT, DEVELOPER_ERROR, ...), never an exception message. */
    public static volatile String retrieverError;
    public static volatile boolean retrieverStarted;
    /** Last code read by the Retriever: tells an auto-filled code from a typed one, kept in memory only. */
    public static volatile String lastRetrievedCode;

    static void onRetrieverStart() {
        retrieverStarted = true;
        retrieverResult = null;
        retrieverError = null;
        lastRetrievedCode = null;
    }

    static void onRetrieverError(Throwable e) {
        retrieverStarted = true;
        retrieverResult = "error";
        if (e instanceof ApiException) {
            final String name = CommonStatusCodes.getStatusCodeString(((ApiException) e).getStatusCode());
            retrieverError = name != null && name.matches("[A-Z_]{1,32}") ? name : "OTHER";
        } else if (e instanceof SecurityException) {
            retrieverError = "SECURITY_ERROR";
        } else {
            retrieverError = "OTHER";
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) {
            return;
        }
        try {
            String message = "";
            SharedPreferences preferences = ApplicationLoader.applicationContext.getSharedPreferences("mainconfig", Activity.MODE_PRIVATE);
            String hash = preferences.getString("sms_hash", null);
            if (SmsRetriever.SMS_RETRIEVED_ACTION.equals(intent.getAction())) {
                if (!AndroidUtilities.isWaitingForSms()) {
                    return;
                }
                Bundle bundle = intent.getExtras();
                final Object status = bundle.get(SmsRetriever.EXTRA_STATUS);
                if (status instanceof Status) {
                    final int code = ((Status) status).getStatusCode();
                    if (code == CommonStatusCodes.SUCCESS) {
                        retrieverResult = "received";
                    } else if (code == CommonStatusCodes.TIMEOUT) {
                        retrieverResult = "timeout";
                        retrieverError = "TIMEOUT";
                    } else {
                        retrieverResult = "error";
                        final String name = CommonStatusCodes.getStatusCodeString(code);
                        retrieverError = name != null && name.matches("[A-Z_]{1,32}") ? name : "OTHER";
                    }
                }
                message = (String) bundle.get(SmsRetriever.EXTRA_SMS_MESSAGE);
                lastSubscriptionId = bundle.getInt(SmsRetriever.EXTRA_SIM_SUBSCRIPTION_ID, -1);
            }
            if (TextUtils.isEmpty(message)) {
                return;
            }
            Pattern pattern = Pattern.compile("[0-9\\-]+");
            final Matcher matcher = pattern.matcher(message);
            if (matcher.find()) {
                String code = matcher.group(0).replace("-", "");
                if (code.length() >= 3) {
                    lastRetrievedCode = code;
                    if (hash != null) {
                        preferences.edit().putString("sms_hash_code", hash + "|" + code).commit();
                    }
                    AndroidUtilities.runOnUIThread(() -> NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didReceiveSmsCode, code));
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }
}
