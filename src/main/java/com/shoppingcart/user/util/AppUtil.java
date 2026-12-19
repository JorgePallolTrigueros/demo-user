package com.shoppingcart.user.util;

import java.nio.charset.StandardCharsets;

public final class AppUtil {
    private AppUtil() {}

    public static boolean validPassword(String password) {
        return password != null && !password.isBlank() && password.length() >= 12
                && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
