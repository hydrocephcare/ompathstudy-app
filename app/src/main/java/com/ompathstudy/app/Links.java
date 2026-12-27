package com.ompathstudy.app;

import java.net.URI;

/** Decides where an address opens. Kept free of Android classes so it can be tested on its own. */
final class Links {
    static final String HOST = "www.ompathstudy.com";
    static final String SITE = "https://" + HOST;
    enum Where { APP, BROWSER, OTHER_APP, BLOCKED }

    static String host(String url) { try { String h = new URI(url.replace(" ", "%20").replace("|", "%7C")).getHost(); return h == null ? "" : h.toLowerCase(java.util.Locale.ROOT); } catch (Exception e) { return ""; } }
    static boolean ours(String url) { return url.startsWith("https://") && HOST.equals(host(url)); }
    private static boolean paying(String url) { String h = host(url); return h.equals("checkout.paystack.com") || h.endsWith(".paystack.com") || h.endsWith(".paystack.co"); }

    static Where where(String url, String from) {
        if (ours(url)) return Where.APP;
        if (url.startsWith("https://ompathstudy.com")) return "ompathstudy.com".equals(host(url)) ? Where.APP : Where.BROWSER;
        if (url.startsWith("https://")) {
            String h = host(url);
            if (h.equals("wa.me") || h.endsWith("whatsapp.com") || h.equals("t.me") || h.equals("play.google.com")) return Where.OTHER_APP;
            // A payment stays in the app, with the bank's own check pages, so the student lands back here with the page unlocked.
            if (paying(url)) return Where.APP;
            if (from != null && from.startsWith("https://") && !ours(from)) return Where.APP;
            return Where.BROWSER; // Google sign-in too: Google does not allow it inside an app's page
        }
        if (url.startsWith("http://")) return Where.BROWSER;
        if (url.startsWith("mailto:") || url.startsWith("tel:") || url.startsWith("sms:") || url.startsWith("whatsapp:") || url.startsWith("intent:") || url.startsWith("market:") || url.startsWith("anki:")) return Where.OTHER_APP;
        return Where.BLOCKED;
    }

    /** File names come from web pages: no folders, no hidden files. */
    static String safeName(String name) {
        String n = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", " ").replaceAll("^[. ]+", "").trim();
        if (n.length() > 100) { int dot = n.lastIndexOf('.'); String end = dot > 0 && n.length() - dot < 8 ? n.substring(dot) : ""; n = n.substring(0, 100 - end.length()) + end; }
        return n.isEmpty() ? "ompathstudy-file" : n;
    }
}
