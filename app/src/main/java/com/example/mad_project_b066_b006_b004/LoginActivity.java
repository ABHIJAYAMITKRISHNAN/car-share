package com.example.mad_project_b066_b006_b004;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

/** Simple login (no verification). Saves phone & email locally + Firestore. */
public class LoginActivity extends AppCompatActivity {

    private EditText etPhone, etEmail;
    private Button btnLogin;
    private FirebaseFirestore db;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        db = FirebaseFirestore.getInstance();
        prefs = getSharedPreferences("app_prefs", MODE_PRIVATE);

        // Auto-skip if already logged in
        if (prefs.contains("phone")) {
            startActivity(new Intent(this, RoleSelectionActivity.class));
            finish();
            return;
        }

        etPhone = findViewById(R.id.etPhone);
        etEmail = findViewById(R.id.etEmail);
        btnLogin = findViewById(R.id.btnLogin);

        btnLogin.setOnClickListener(v -> {
            String phone = etPhone.getText().toString().trim();
            String email = etEmail.getText().toString().trim();
            if (TextUtils.isEmpty(phone) || TextUtils.isEmpty(email)) {
                Toast.makeText(this, "Enter phone and email", Toast.LENGTH_SHORT).show();
                return;
            }

            // Save locally
            prefs.edit().putString("phone", phone).putString("email", email).apply();

            // Save to Firestore (doc id = phone)
            Map<String, Object> user = new HashMap<>();
            user.put("phone", phone);
            user.put("email", email);
            db.collection("users").document(phone).set(user);

            startActivity(new Intent(this, RoleSelectionActivity.class));
            finish();
        });
    }
}