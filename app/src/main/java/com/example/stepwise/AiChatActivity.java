package com.example.stepwise;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.example.stepwise.databinding.ActivityAiChatBinding;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;

public final class AiChatActivity extends AppCompatActivity {
    private ActivityAiChatBinding binding;
    private FirebaseAuth auth;
    private String uid;
    private final FirebaseAuth.AuthStateListener authListener = a -> {
        if (!UserDatabase.ownsProfile(a, uid)) {
            AiChatSession.clear();
            finish();
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        binding = ActivityAiChatBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, insets) -> {
            androidx.core.graphics.Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        auth = FirebaseAuth.getInstance();
        if (auth.getCurrentUser() == null) { finish(); return; }
        uid = auth.getCurrentUser().getUid();
        AiChatSession.bind(auth);
        binding.chatToolbar.setNavigationOnClickListener(v -> finish());
        binding.chatSend.setOnClickListener(v -> {
            String question = binding.chatInput.getText() == null ? "" : binding.chatInput.getText().toString().trim();
            if (!AiChatValidation.question(question)) {
                binding.chatStatus.setText(R.string.chat_empty);
                return;
            }
            Runnable send = () -> {
                if (!UserDatabase.ownsProfile(auth, uid) || AiChatSession.pending) return;
                binding.chatInput.setText("");
                AiChatSession.send(getApplicationContext(), question);
            };
            if (AiChatSession.hasConsent()) send.run();
            else new MaterialAlertDialogBuilder(this).setMessage(R.string.chat_context_consent)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.chat_consent_yes, (dialog, which) -> {
                        if (!UserDatabase.ownsProfile(auth, uid)) return;
                        AiChatSession.grantConsent();
                        send.run();
                    }).show();
        });
    }

    @Override protected void onStart() {
        super.onStart();
        if (auth == null || uid == null) return;
        auth.addAuthStateListener(authListener);
        AiChatSession.observe(this::render);
        render();
    }
    @Override protected void onStop() {
        AiChatSession.observe(null);
        if (auth != null) auth.removeAuthStateListener(authListener);
        super.onStop();
    }
    private void render() {
        if (binding == null || !UserDatabase.ownsProfile(auth, uid)) return;
        binding.chatMessages.removeAllViews();
        int spacing = getResources().getDimensionPixelSize(R.dimen.space_16);
        for (AiChatSession.Message message : AiChatSession.messages) {
            TextView text = new TextView(this);
            text.setTextAppearance(R.style.TextAppearance_StepWise_Body);
            text.setText(getString(message.user ? R.string.chat_you : R.string.chat_ai, message.text));
            int bubblePadding = getResources().getDimensionPixelSize(R.dimen.space_16);
            text.setPadding(bubblePadding, bubblePadding, bubblePadding, bubblePadding);
            text.setBackgroundResource(message.user ? R.drawable.stepwise_chat_user : R.drawable.stepwise_chat_ai);
            android.widget.LinearLayout.LayoutParams bubble = new android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
            bubble.bottomMargin = spacing;
            text.setLayoutParams(bubble);
            binding.chatMessages.addView(text);
            if (message.goal) {
                TextView note = new TextView(this);
                note.setText(R.string.chat_goal_note);
                note.setTextAppearance(R.style.TextAppearance_StepWise_Body_Secondary);
                binding.chatMessages.addView(note);
                MaterialButton open = new MaterialButton(this);
                open.setText(R.string.chat_goal_action);
                open.setOnClickListener(v -> {
                    if (!UserDatabase.ownsProfile(auth, uid)) return;
                    Intent target = message.proposal == null ? new Intent(this, GoalActivity.class)
                            : GoalActivity.proposalIntent(this, uid, message.proposal);
                    startActivity(target);
                });
                binding.chatMessages.addView(open);
            }
        }
        binding.chatSend.setEnabled(!AiChatSession.pending);
        if (AiChatSession.pending) binding.chatStatus.setText(R.string.chat_loading);
        else if (AiChatSession.error) binding.chatStatus.setText(AiChatSession.invalidResponse
                ? R.string.chat_response_invalid : R.string.chat_error);
        else binding.chatStatus.setText("");
        binding.chatScroll.post(() -> binding.chatScroll.fullScroll(View.FOCUS_DOWN));
    }
}
