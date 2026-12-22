package com.example.stepwise;

import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory;

/** Nhà cung cấp chỉ dùng trong bản debug; đăng ký token trên Firebase Console. */
final class StepWiseAppCheck {
    private static boolean installed;

    static synchronized void install() {
        if (!installed) {
            FirebaseAppCheck.getInstance()
                    .installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance());
            installed = true;
        }
    }
}
