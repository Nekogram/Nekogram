package org.telegram.messenger.utils.tlutils;

import android.text.TextUtils;

import org.telegram.tlgen.*;

public class TLWebDomainExceptionHelper {
    private TLWebDomainExceptionHelper() {

    }

    public static boolean equalsByDomain(TLGen_WebDomainException a, TLGen_WebDomainException b) {
        if (a == b) {
            return true;
        }
        if (a == null || b == null) {
            return false;
        }
        return TextUtils.equals(a.domain.toLowerCase(), b.domain.toLowerCase());
    }
}
