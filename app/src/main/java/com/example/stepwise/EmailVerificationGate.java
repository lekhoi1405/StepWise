package com.example.stepwise;

import com.google.firebase.auth.FirebaseUser;
import java.util.Map;

/** Kiểm tra nhà cung cấp của phiên; chỉ email/mật khẩu cần bước xác minh này. */
final class EmailVerificationGate {
    enum Result { ALLOWED, UNVERIFIED, ERROR }
    interface Callback { void accept(Result result); }

    static boolean isPasswordProvider(Map<String, Object> claims) {
        Object firebase = claims == null ? null : claims.get("firebase");
        return firebase instanceof Map && "password".equals(((Map<?, ?>) firebase).get("sign_in_provider"));
    }

    static void check(FirebaseUser user, Callback callback) {
        user.getIdToken(false).addOnCompleteListener(token -> {
            if (!token.isSuccessful() || token.getResult() == null) {
                callback.accept(Result.ERROR);
                return;
            }
            Object firebase = token.getResult().getClaims().get("firebase");
            if (!(firebase instanceof Map) || !(((Map<?, ?>) firebase).get("sign_in_provider") instanceof String)) {
                callback.accept(Result.ERROR);
                return;
            }
            if (!isPasswordProvider(token.getResult().getClaims())) {
                callback.accept(Result.ALLOWED);
                return;
            }
            user.reload().addOnCompleteListener(reload -> {
                if (!reload.isSuccessful()) callback.accept(Result.ERROR);
                else if (!user.isEmailVerified()) callback.accept(Result.UNVERIFIED);
                else user.getIdToken(true).addOnCompleteListener(fresh ->
                        callback.accept(fresh.isSuccessful() ? Result.ALLOWED : Result.ERROR));
            });
        });
    }

    private EmailVerificationGate() {}
}
