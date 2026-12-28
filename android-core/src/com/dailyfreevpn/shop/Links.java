package com.dailyfreevpn.shop;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Top-level navigation for the public shop. Never pass arbitrary intent URLs to Android. */
final class Links {
    static final String HOME = "https://dailyfreevpn.com/";
    static final String SITE = "dailyfreevpn.com";
    enum Route { SHOP, IMPORT, EXTERNAL, EMAIL, DENY }

    static Route route(String url) {
        if (url == null || url.indexOf('\\') >= 0) return Route.DENY;
        if (url.equalsIgnoreCase("mailto:support@dailyfreevpn.com")) return Route.EMAIL;
        try {
            URI uri = new URI(url);
            String host = uri.getHost();
            if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null ||
                    uri.getRawUserInfo() != null || !host.equalsIgnoreCase(uri.getRawAuthority())) {
                return Route.DENY;
            }
            switch (host.toLowerCase(Locale.ROOT)) {
                case SITE:
                    return "/go.html".equals(uri.getPath()) ? Route.IMPORT : Route.SHOP;
                case "t.me":
                case "m.me":
                case "facebook.com":
                case "www.facebook.com":
                case "play.google.com":
                case "apps.apple.com":
                case "itunes.apple.com":
                case "github.com":
                case "www.apkmirror.com":
                case "www.happ.su":
                case "s3.amazonaws.com":
                case "getoutline.org":
                case "hiddify.com":
                    return Route.EXTERNAL;
                default:
                    return Route.DENY;
            }
        } catch (URISyntaxException ignored) {
            return Route.DENY;
        }
    }

    static String clientPackage(String app) {
        if (app == null) return null;
        switch (app) {
            case "outline": return "org.outline.android.client";
            case "happ": return "com.happproxy";
            case "hiddify": return "app.hiddify.com";
            case "v2box": return "dev.hexasoftware.v2box";
            case "v2raytun": return "com.v2raytun.android";
            default: return null;
        }
    }

    static String importUri(String app, String key, String encoded) {
        if (key == null || key.isEmpty() || key.length() > 16384 || clientPackage(app) == null) return null;
        for (int i = 0; i < key.length(); i++) {
            if (Character.isISOControl(key.charAt(i))) return null;
        }
        if ("outline".equals(app)) {
            if (key.contains("://") && !key.startsWith("ss://")) return null;
            return key.startsWith("ss://") ? key : "ss://" + key;
        }
        switch (app) {
            case "happ": return "happ://add/" + encoded;
            case "hiddify": return "hiddify://import/" + key;
            case "v2box": return "v2box://install-config?url=" + encoded;
            case "v2raytun": return "v2raytun://import/" + encoded;
            default: return null;
        }
    }

    private Links() {}
}
