package com.openai.gptchat;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.util.Base64;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class MainActivity extends AppCompatActivity {

    private static String d(String s) { return new String(Base64.decode(s, Base64.DEFAULT)); }

    private static final String GAME_PACKAGE = d("Y29tLmR0cy5mcmVlZmlyZW1heA==");
    private static final String ENGINE_NAME = d("Y29tLm9wZW5haS5ncHRjaGF0");
    private static final String TMP_DIR = d("L2RhdGEvZGF0YS9jb20ub3BlbmFpLmdwdGNoYXQvZmlsZXMv");

    private View layoutHome, layoutSettings;
    private ImageView navHomeIcon, navSettingsIcon;
    private TextView navHomeText, navSettingsText;
    private TextView txtDriverStatus, txtKernelInfo;
    private Button btnEngineToggle;
    private boolean isEngineActivated = false;
    private final Handler handler = new Handler();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        layoutHome = findViewById(R.id.layout_home);
        layoutSettings = findViewById(R.id.layout_settings);
        navHomeIcon = findViewById(R.id.nav_home_icon);
        navSettingsIcon = findViewById(R.id.nav_settings_icon);
        navHomeText = findViewById(R.id.nav_home_text);
        navSettingsText = findViewById(R.id.nav_settings_text);
        txtDriverStatus = findViewById(R.id.txt_driver_status);
        txtKernelInfo = findViewById(R.id.txt_kernel_info);

        // Single Engine Toggle
        btnEngineToggle = findViewById(R.id.btn_engine_toggle);

        if (btnEngineToggle != null) {
            btnEngineToggle.setOnClickListener(v -> {
                if (!isEngineActivated) {
                    isEngineActivated = true;
                    btnEngineToggle.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF10B981));
                    btnEngineToggle.setText("ENGINE ACTIVATED");
                    // 🔥 ACTIVATE: Re-deploy and run in service mode
                    new Thread(this::deployAndActivateEngine).start();
                } else {
                    isEngineActivated = false;
                    btnEngineToggle.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFEF4444));
                    btnEngineToggle.setText("ENGINE DEACTIVATED");
                    stopEngine();
                }
            });
        }

        TextView topBarTitle = findViewById(R.id.top_bar_title);
        if (topBarTitle != null && topBarTitle.getText().toString().endsWith("==")) {
            String encodedTitle = topBarTitle.getText().toString();
            topBarTitle.setText(new String(Base64.decode(encodedTitle, Base64.DEFAULT)));
        }

        findViewById(R.id.nav_btn_home).setOnClickListener(v -> switchTab(true));
        findViewById(R.id.nav_btn_settings).setOnClickListener(v -> switchTab(false));

        findViewById(R.id.btn_start_game).setOnClickListener(v -> launchEngineAndGame());
        findViewById(R.id.btn_stop_engine).setOnClickListener(v -> stopEngine());
        findViewById(R.id.btn_telegram_channel).setOnClickListener(v -> {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/+GZ2l5ATKaq9jYWJl")));
        });

        findViewById(R.id.btn_install_driver).setOnClickListener(v -> startDriverInstallation());

        String fullKey = getIntent().getStringExtra("LICENSE_KEY");
        String seller = getIntent().getStringExtra("SELLER");
        if (fullKey != null) ((TextView)findViewById(R.id.txt_license_key)).setText(fullKey);
        if (seller != null) ((TextView)findViewById(R.id.txt_seller)).setText(seller);

        // Update Device Info
        TextView txtRootStatus = findViewById(R.id.txt_root_status);
        TextView txtAndroidVersion = findViewById(R.id.txt_android_version);
        TextView txtSystemStatus = findViewById(R.id.txt_system_status);

        if (txtAndroidVersion != null) {
            txtAndroidVersion.setText("Android " + android.os.Build.VERSION.RELEASE);
            txtAndroidVersion.setTextColor(0xFF10B981);
        }

        if (txtRootStatus != null) {
            new Thread(() -> {
                boolean root = ShellUtils.isRootAvailable();
                runOnUiThread(() -> {
                    txtRootStatus.setText(root ? "GRANTED" : "NOT GRANTED");
                    txtRootStatus.setTextColor(root ? 0xFF10B981 : 0xFFEF4444);
                });
            }).start();
        }

        if (txtSystemStatus != null) {
            txtSystemStatus.setText("SECURE & ACTIVE");
            txtSystemStatus.setTextColor(0xFF10B981);
        }

        // Method Selection Logic
        RadioGroup methodGroup = findViewById(R.id.method_radio_group);
        String savedMethod = getSharedPreferences("RecorderPrefs", MODE_PRIVATE).getString("working_method", "RT");
        if (savedMethod.equals("KPM")) {
            ((RadioButton)findViewById(R.id.radio_kpm)).setChecked(true);
        } else {
            ((RadioButton)findViewById(R.id.radio_rt_driver)).setChecked(true);
        }

        methodGroup.setOnCheckedChangeListener((group, checkedId) -> {
            String method = (checkedId == R.id.radio_kpm) ? "KPM" : "RT";
            getSharedPreferences("RecorderPrefs", MODE_PRIVATE).edit().putString("working_method", method).apply();
            Toast.makeText(this, "Working method set to: " + method, Toast.LENGTH_SHORT).show();
        });

        startStatusMonitor();
    }

    private void switchTab(boolean isHome) {
        layoutHome.setVisibility(isHome ? View.VISIBLE : View.GONE);
        layoutSettings.setVisibility(isHome ? View.GONE : View.VISIBLE);
        int active = 0xFF00D1D1; int inactive = 0xFF64748B;
        navHomeIcon.setColorFilter(isHome ? active : inactive);
        navHomeText.setTextColor(isHome ? active : inactive);
        navSettingsIcon.setColorFilter(!isHome ? active : inactive);
        navSettingsText.setTextColor(!isHome ? active : inactive);
    }

    private void startStatusMonitor() {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                updateDriverStatus();
                handler.postDelayed(this, 2000);
            }
        }, 1000);
    }

    private void updateDriverStatus() {
        String kernel = System.getProperty("os.version");
        txtKernelInfo.setText("Kernel: " + kernel + "\nStatus: Ghost Mode (Active)");
        
        txtDriverStatus.setText("STEALTH ACTIVE");
        txtDriverStatus.setTextColor(0xFF10B981);
    }

    private void startDriverInstallation() {
        Toast.makeText(this, "Ghost Mode already active. No drivers needed!", Toast.LENGTH_SHORT).show();
    }

    private void deployAndActivateEngine() {
        if (!ShellUtils.isRootAvailable()) return;

        // Single-instance guard: kill any engine left over from the login step
        // or a previous activation before launching a new one. Two overlay
        // engines mean two menus, duplicate touch handling and doubled frame
        // cost, which is what made the menu glitch and lag.
        stopEngineAndWait(2500);

        try {
            // 1. Extract from Assets
            File targetFile = new File(TMP_DIR + ENGINE_NAME);
            ShellUtils.copyAsset(this, ShellUtils.engineAssetPath(this), targetFile.getAbsolutePath());
            ShellUtils.runRootCommand("chmod 777 " + targetFile.getAbsolutePath());

            // 2. Launch in Service Mode (No --auth-only)
            String savedKey = getSharedPreferences("RecorderPrefs", MODE_PRIVATE).getString("license_key", "AUTO");
            String nonce = UUID.randomUUID().toString().substring(0, 8);
            String salt = "f1c7d0c2e5849336c2e8a467dfh9d553";
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] array = md.digest((nonce + salt).getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : array) sb.append(Integer.toHexString((b & 0xFF) | 0x100).substring(1, 3));
            String hash = sb.toString();
            String method = getSharedPreferences("RecorderPrefs", MODE_PRIVATE).getString("working_method", "RT");

            // Run with regular args - Binary will self-delete from disk but stay in RAM
            ShellUtils.runRootCommand("nohup " + targetFile.getAbsolutePath() + " " + savedKey + " " + nonce + " " + hash + " " + method + " > /dev/null 2>&1 &");
            
            runOnUiThread(() -> Toast.makeText(this, "Engine Security Activated", Toast.LENGTH_SHORT).show());
        } catch (Exception e) {
            runOnUiThread(() -> {
                isEngineActivated = false;
                btnEngineToggle.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFEF4444));
                btnEngineToggle.setText("ENGINE DEACTIVATED");
                Toast.makeText(this, "Activation Error", Toast.LENGTH_SHORT).show();
            });
        }
    }

    private void launchEngineAndGame() {
        if (!ShellUtils.isRootAvailable()) return;
        String tmpPath = TMP_DIR + ENGINE_NAME;
        String savedKey = getSharedPreferences("RecorderPrefs", MODE_PRIVATE).getString("license_key", "AUTO");
        new Thread(() -> {
            try {
                // If the overlay engine is already alive, only open the game.
                // Spawning a second copy here is what produced two menus and
                // doubled input handling.
                boolean alreadyRunning = ShellUtils.isScriptRunning(ENGINE_NAME);

                new File(TMP_DIR + d("LmFjdGl2ZV9sdmw=")).delete();

                if (!alreadyRunning) {
                    String nonce = UUID.randomUUID().toString().substring(0, 8);
                    String salt = "f1c7d0c2e5849336c2e8a467dfh9d553";
                    MessageDigest md = MessageDigest.getInstance("MD5");
                    byte[] array = md.digest((nonce + salt).getBytes("UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    for (byte b : array) sb.append(Integer.toHexString((b & 0xFF) | 0x100).substring(1, 3));
                    String hash = sb.toString();
                    String method = getSharedPreferences("RecorderPrefs", MODE_PRIVATE).getString("working_method", "RT");

                    ShellUtils.runRootCommand("chmod 777 " + tmpPath);
                    ShellUtils.runRootCommand("nohup " + tmpPath + " " + savedKey + " " + nonce + " " + hash + " " + method + " > /dev/null 2>&1 &");
                    Thread.sleep(1200);
                } else {
                    Thread.sleep(300);
                }
                runOnUiThread(this::launchGameApp);
            } catch (Exception ignored) {}
        }).start();
    }

    private void launchGameApp() {
        Intent intent = getPackageManager().getLaunchIntentForPackage(GAME_PACKAGE);
        if (intent != null) startActivity(intent);
    }

    private void stopEngine() {
        new Thread(() -> {
            ShellUtils.stopScript(ENGINE_NAME);
            new File(TMP_DIR + d("LmFjdGl2ZV9sdmw=")).delete();
            runOnUiThread(() -> Toast.makeText(this, "Terminated", Toast.LENGTH_SHORT).show());
        }).start();
    }

    /**
     * Stops the engine and waits until it is actually gone. The engine holds a
     * single-instance flock, so launching before the old process exits would
     * make the new one bail out and leave the user with no overlay.
     */
    private void stopEngineAndWait(long timeoutMs) {
        ShellUtils.stopScript(ENGINE_NAME);
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (!ShellUtils.isScriptRunning(ENGINE_NAME)) return;
            try { Thread.sleep(120); } catch (InterruptedException ignored) { return; }
        }
        // Still alive after the grace period: force it down.
        ShellUtils.runRootCommand("pkill -9 -f \"[/]files/" + ENGINE_NAME + "\"");
        try { Thread.sleep(250); } catch (InterruptedException ignored) {}
    }
}
