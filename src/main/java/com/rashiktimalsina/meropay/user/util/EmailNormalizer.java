package com.rashiktimalsina.meropay.user.util;

import java.util.Locale;

// email validation helper class
public final class EmailNormalizer {

    private EmailNormalizer() {
    }

    public static String normalize(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }
}
