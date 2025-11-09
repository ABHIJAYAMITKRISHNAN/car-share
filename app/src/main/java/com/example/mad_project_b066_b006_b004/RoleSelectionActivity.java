package com.example.mad_project_b066_b006_b004;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Button;

import androidx.appcompat.app.AppCompatActivity;

/** Choose: Host or Find a Host */
public class RoleSelectionActivity extends AppCompatActivity {

    private Button btnHost, btnFind;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_role_selection);

        prefs = getSharedPreferences("app_prefs", MODE_PRIVATE);

        btnHost = findViewById(R.id.btnHost);
        btnFind = findViewById(R.id.btnFind);

        btnHost.setOnClickListener(v -> {
            prefs.edit().putString("role", "host").apply();
            startActivity(new Intent(this, HostActivity.class));
        });

        btnFind.setOnClickListener(v -> {
            prefs.edit().putString("role", "rider").apply();
            startActivity(new Intent(this, RiderActivity.class));
        });
    }
}