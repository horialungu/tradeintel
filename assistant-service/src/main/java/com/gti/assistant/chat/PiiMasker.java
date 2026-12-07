package com.gti.assistant.chat;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Masks e-mail addresses, card numbers and phone numbers before text reaches the model or the logs.
 * Card candidates must pass the Luhn check and phone numbers need a "+" prefix or a 3-3-4 layout, so ISO dates such
 * as 2022-01-01 and plain figures are left alone.
 */
public final class PiiMasker {

    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern CARD = Pattern.compile("(?<![\\d-])(?:\\d[ -]?){12,18}\\d(?![\\d-])");
    private static final Pattern PHONE = Pattern.compile(
            "(?<![\\w.-])(?:\\+\\d[\\d ()-]{7,}\\d|\\(?\\d{3}\\)?[ .-]\\d{3}[ .-]\\d{4})(?![\\w.-])");

    private PiiMasker() {
    }

    public static String mask(String text) {
        if (text == null) {
            return null;
        }
        String s = EMAIL.matcher(text).replaceAll("[EMAIL]");
        s = replaceCards(s);
        return PHONE.matcher(s).replaceAll("[PHONE]");
    }

    private static String replaceCards(String s) {
        Matcher m = CARD.matcher(s);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(out, Matcher.quoteReplacement(luhn(m.group()) ? "[CARD]" : m.group()));
        }
        m.appendTail(out);
        return out.toString();
    }

    static boolean luhn(String candidate) {
        String digits = candidate.replaceAll("\\D", "");
        if (digits.length() < 13 || digits.length() > 19) {
            return false;
        }
        int sum = 0;
        boolean dbl = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int d = digits.charAt(i) - '0';
            if (dbl) {
                d *= 2;
                if (d > 9) {
                    d -= 9;
                }
            }
            sum += d;
            dbl = !dbl;
        }
        return sum % 10 == 0;
    }
}