package com.example.stepwise;

import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory;

/** Bản phát hành dùng Play Integrity, không chứa debug provider. */
final class StepWiseAppCheck {
    private static boolean installed;

    static synchronized void install() {
        if (!installed) {
            FirebaseAppCheck.getInstance()
                    .installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance());
            installed = true;
        }
    }
}
