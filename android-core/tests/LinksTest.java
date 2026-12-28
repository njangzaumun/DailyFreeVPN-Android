package com.dailyfreevpn.shop;

import static com.dailyfreevpn.shop.Links.Route.*;

public final class LinksTest {
    private static int count;
    private static void check(boolean value) {
        if (!value) throw new AssertionError("Check " + (count + 1) + " failed");
        count++;
    }
    public static void main(String[] args) {
        for (String url : new String[]{Links.HOME, Links.HOME + "#/lookup", Links.HOME + "privacy-policy",
                Links.HOME + "terms-of-service", "https://DAILYFREEVPN.COM/#/"})
            check(Links.route(url) == SHOP);
        for (String url : new String[]{"https://t.me/dailyfreevpn_bot?start=d1-gb",
                "https://t.me/dailyfreevpn_bot?start=ol-1gb", "https://m.me/dailyfreevpn",
                "https://play.google.com/store/apps/details?id=org.outline.android.client",
                "https://github.com/hiddify/hiddify-app/releases/latest",
                "https://s3.amazonaws.com/outline-releases/client/android/stable/Outline-Client.apk"})
            check(Links.route(url) == EXTERNAL);
        for (String url : new String[]{null, "", "file:///tmp/example", "content://example/receipt",
                "http://dailyfreevpn.com", "https://dailyfreevpn.com.invalid/", "https://dailyfreevpn.com:443/",
                "https://a@dailyfreevpn.com/", "https://test.invalid/", "mailto:test@example.org",
                "intent://example", "javascript:void(0)", "https://a\\@dailyfreevpn.com/"})
            check(Links.route(url) == DENY);
        check(Links.route("mailto:support@dailyfreevpn.com") == EMAIL);
        check(Links.route(Links.HOME + "go.html?app=outline&k=test") == IMPORT);
        check(Links.clientPackage("unknown") == null);
        check("org.outline.android.client".equals(Links.clientPackage("outline")));
        check("ss://test".equals(Links.importUri("outline","test","test")));
        check("ss://test".equals(Links.importUri("outline","ss://test","ss%3A%2F%2Ftest")));
        check(Links.importUri("outline","https://example.org","test") == null);
        check(Links.importUri("happ","bad\ninput","bad") == null);
        check("happ://add/a%2Fb".equals(Links.importUri("happ","a/b","a%2Fb")));
        check("v2box://install-config?url=a%2Fb".equals(Links.importUri("v2box","a/b","a%2Fb")));
        check("v2raytun://import/a%2Fb".equals(Links.importUri("v2raytun","a/b","a%2Fb")));
        check("hiddify://import/test".equals(Links.importUri("hiddify","test","test")));
        System.out.println(count+" checks passed");
    }
}
