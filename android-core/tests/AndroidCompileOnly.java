package com.dailyfreevpn.shop;

// Test-only types for application UI references. Never packaged in the Android app.
final class MainActivity extends android.app.Activity {}
final class Language {
    static final String PREF = "language";
    static String tr(int resource) { throw new UnsupportedOperationException("compile only"); }
}
final class R {
    static final class drawable { static final int ic_vpn = 1; }
    static final class string {
        static final int notification_connected = 2, notification_connecting = 3,
            notification_waiting = 4, checking_connection = 5, notification_check = 6, disconnect = 7;
    }
}
