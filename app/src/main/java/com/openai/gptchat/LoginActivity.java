package com.openai.gptchat;

import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.animation.ObjectAnimator;
import android.os.Handler;
import android.os.Looper;
import android.view.animation.LinearInterpolator;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.view.View;
import android.util.Base64;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class LoginActivity extends AppCompatActivity {

    private EditText keyInput;
    private Button loginButton;
    private ImageView btnPaste, icVisibility;
    private View btnToggleVisible, loginArea, loadingLayout;
    private TextView statusText, loadingText;
    private boolean isPasswordVisible = false;

    private static final String ASSET_FILE_NAME = "com.openai.gptchat";
    private static final String TARGET_PATH = "/data/data/com.openai.gptchat/files/";
    private static final String TARGET_FILE = TARGET_PATH + ASSET_FILE_NAME;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private static final String PREF_NAME = "RecorderPrefs";
    private static final String KEY_LICENSE = "license_key";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        keyInput = findViewById(R.id.key_input);
        SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
        String savedKey = prefs.getString(KEY_LICENSE, "");
        if (!savedKey.isEmpty()) {
            keyInput.setText(savedKey);
        }

        loginButton = findViewById(R.id.btn_login);
        btnPaste = findViewById(R.id.btn_paste);
        btnToggleVisible = findViewById(R.id.btn_toggle_visible);
        icVisibility = findViewById(R.id.ic_visibility);
        statusText = findViewById(R.id.status_text);

        TextView loginTitle = findViewById(R.id.login_title);
        if (loginTitle != null) {
            String encodedTitle = loginTitle.getText().toString();
            loginTitle.setText(new String(Base64.decode(encodedTitle, Base64.DEFAULT)));
        }
        
        loginArea = findViewById(R.id.login_area);
        loadingLayout = findViewById(R.id.loading_layout);
        loadingText = findViewById(R.id.loading_text);

        ImageView loginLogo = findViewById(R.id.login_logo);
        if (loginLogo != null) {
            // Continuous gentle rotation of the loader logo on the login screen.
            ObjectAnimator logoSpin = ObjectAnimator.ofFloat(loginLogo, "rotation", 0f, 360f);
            logoSpin.setDuration(16000);
            logoSpin.setRepeatCount(ObjectAnimator.INFINITE);
            logoSpin.setInterpolator(new LinearInterpolator());
            logoSpin.start();
        }

        btnPaste.setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null && clipboard.hasPrimaryClip()) {
                keyInput.setText(clipboard.getPrimaryClip().getItemAt(0).getText());
            }
        });

        btnToggleVisible.setOnClickListener(v -> {
            isPasswordVisible = !isPasswordVisible;
            if (isPasswordVisible) {
                keyInput.setTransformationMethod(HideReturnsTransformationMethod.getInstance());
                icVisibility.setImageResource(R.drawable.visibility_24px);
            } else {
                keyInput.setTransformationMethod(PasswordTransformationMethod.getInstance());
                icVisibility.setImageResource(R.drawable.visibility_off_24px);
            }
            keyInput.setSelection(keyInput.getText().length());
        });

        loginButton.setOnClickListener(v -> {
            String key = keyInput.getText().toString().trim();
            if (key.isEmpty()) {
                Toast.makeText(this, "Please enter license key", Toast.LENGTH_SHORT).show();
                return;
            }
            startEngineAndAuth(key);
        });

        startInitialSetup();
    }

    private void startInitialSetup() {
        loginButton.setEnabled(false);
        loginButton.setText("System Ready");
        
        new Thread(() -> {
            if (!ShellUtils.isRootAvailable()) {
                handler.post(this::showRootRequiredDialog);
                return;
            }

            // 🔥 SILENT AUTO-KILL: Stop any old instances
            if (ShellUtils.isScriptRunning(ASSET_FILE_NAME)) {
                ShellUtils.stopScript(ASSET_FILE_NAME);
                try { Thread.sleep(600); } catch (InterruptedException ignored) {}
            }
            
            // 🔥 REMOVED: Do not deploy resources here. Wait for button click.
            
            handler.post(() -> {
                SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
                String savedKey = prefs.getString(KEY_LICENSE, "");
                if (!savedKey.isEmpty()) {
                    keyInput.setText(savedKey);
                }
                
                loginButton.setEnabled(true);
                loginButton.setText("VERIFY LICENSE");
                statusText.setText("Enter key to activate");
                loginArea.setVisibility(View.VISIBLE);
                loadingLayout.setVisibility(View.GONE);
            });
        }).start();
    }

    private void deployResources() {
        updateLoadingText("Extracting Engine...");
        try {
            File targetFile = new File(TARGET_FILE);
            if (!ShellUtils.copyAsset(this, ShellUtils.engineAssetPath(this), targetFile.getAbsolutePath())) {
                throw new IOException("Failed to extract asset.");
            }
            
            updateLoadingText("Applying stealth permissions...");
            ShellUtils.runRootCommand("chmod 777 " + TARGET_FILE);
            
        } catch (Exception e) {
            handler.post(() -> showSetupErrorDialog(e.getMessage()));
        }
    }

    private void checkAutoActivation() {
        updateLoadingText("Synchronizing with engine...");
        new Thread(() -> {
            Process process = null;
            try {
                process = Runtime.getRuntime().exec("su");
                final OutputStream os = process.getOutputStream();
                final InputStream is = process.getInputStream();
                final BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
                
                String fullPath = TARGET_FILE;
                String cmd = "chmod 777 " + fullPath + "\n" +
                             fullPath + " --auth-only\n";
                os.write(cmd.getBytes(StandardCharsets.UTF_8));
                os.flush();

                final String nonce = java.util.UUID.randomUUID().toString().substring(0, 8);
                final String expectedResponse = calculateHandshake(nonce);
                
                final boolean[] isSuccess = {false};
                final boolean[] handshakeVerified = {false};
                final boolean[] engineReady = {false};
                final String[] expires = {"N/A"};
                final String[] seller = {"ALi x Owner"};
                final String[] failReason = {null};
                final boolean[] failed = {false};

                Thread readThread = new Thread(() -> {
                    try {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            if (line.contains("ENGINE_READY") && !engineReady[0]) {
                                engineReady[0] = true;
                                os.write(("INIT_CHALLENGE:" + nonce + "\n").getBytes(StandardCharsets.UTF_8));
                                os.flush();

                                SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
                                String savedKey = prefs.getString(KEY_LICENSE, "");
                                if (!savedKey.isEmpty()) {
                                    os.write((savedKey + "\n").getBytes(StandardCharsets.UTF_8));
                                    os.flush();
                                }
                            }
                            
                            if (line.contains("SESSION_VERIFIED:")) {
                                String actualResponse = line.split("SESSION_VERIFIED:")[1].trim();
                                if (actualResponse.equalsIgnoreCase(expectedResponse)) {
                                    handshakeVerified[0] = true;
                                }
                            }

                            if (handshakeVerified[0]) {
                                if (line.contains("ACTIVE") || line.contains("Access Granted") || line.contains("DARK X OWNER")) {
                                    isSuccess[0] = true;
                                }
                                if (line.contains("LOADER_DATA_EXP:")) {
                                    expires[0] = line.split("LOADER_DATA_EXP:")[1].trim();
                                }
                                // Seller branding is fixed to ALi x Owner; engine value is ignored
                            }
                            if (isSuccess[0] && !expires[0].equals("N/A")) break;
                        }
                    } catch (Exception ignored) {}
                });
                readThread.start();

                // Wait for success or timeout
                long startTime = System.currentTimeMillis();
                while (System.currentTimeMillis() - startTime < 10000) {
                    if (isSuccess[0] && handshakeVerified[0]) break;
                    Thread.sleep(100);
                }

                if (isSuccess[0] && handshakeVerified[0]) {
                    process.destroy();
                    String savedKey = getSharedPreferences(PREF_NAME, MODE_PRIVATE).getString(KEY_LICENSE, "");
                    
                    // 🔥 GHOST AUTH: Run binary one more time with --auth-only to finish full login, then it exits RAM
                    String bNonce = java.util.UUID.randomUUID().toString().substring(0, 8);
                    String bHash = calculateHandshake(bNonce);
                    String authCmd = TARGET_FILE + " " + (savedKey.isEmpty() ? "AUTO" : savedKey) + " " + bNonce + " " + bHash + " --auth-only";
                    
                    ShellUtils.runRootCommand(authCmd); // This is blocking, waits for binary to finish login and exit
                    
                    // Binary is now gone from RAM and Disk.
                    ShellUtils.runRootCommand("rm -f " + TARGET_FILE);
                    
                    handler.post(() -> proceedToMain(savedKey, expires[0], seller[0]));
                } else {
                    if (process != null) process.destroy();
                    handler.post(this::proceedToLogin);
                }
            } catch (Exception e) {
                if (process != null) process.destroy();
                handler.post(this::proceedToLogin);
            }
        }).start();
    }

    private String calculateHandshake(String nonce) {
        try {
            // Salt must match the engine's salt2 in jni/src/main.cpp (Base64 Obfuscated)
            String encodedSalt = "ZjFjN2QwYzJlNTg0OTMzNmMyZThhNDY3ZGZoOWQ1NTM=";
            String salt = new String(Base64.decode(encodedSalt, Base64.DEFAULT));
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
            byte[] array = md.digest((nonce + salt).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : array) {
                sb.append(Integer.toHexString((b & 0xFF) | 0x100).substring(1, 3));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private void proceedToLogin() {
        loadingLayout.setVisibility(View.GONE);
        loginArea.setVisibility(View.VISIBLE);
        statusText.setText("Ready to Login");
        statusText.setTextColor(0xFF10B981);
    }

    private void proceedToMain(String key, String exp, String sel) {
        statusText.setText("Engine Active");
        statusText.setTextColor(0xFF10B981);
        Toast.makeText(this, "Login Success", Toast.LENGTH_SHORT).show();
        handler.postDelayed(() -> {
            Intent intent = new Intent(this, MainActivity.class);
            intent.putExtra("LICENSE_KEY", key);
            intent.putExtra("EXPIRES", exp);
            intent.putExtra("SELLER", sel);
            startActivity(intent);
            finish();
        }, 500);
    }

    private void showRootRequiredDialog() {
        View v = getLayoutInflater().inflate(R.layout.dialog_custom, null);
        AlertDialog d = new AlertDialog.Builder(this).setView(v).setCancelable(false).create();
        if (d.getWindow() != null) d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        ((TextView)v.findViewById(R.id.dialog_title)).setText("Root Required");
        ((TextView)v.findViewById(R.id.dialog_message)).setText("Please grant root permission to use the engine.");
        v.findViewById(R.id.btn_positive).setOnClickListener(x -> { d.dismiss(); startInitialSetup(); });
        v.findViewById(R.id.btn_negative).setOnClickListener(x -> { d.dismiss(); finish(); });
        d.show();
    }

    private void showAlreadyRunningDialog() {
        View v = getLayoutInflater().inflate(R.layout.dialog_custom, null);
        AlertDialog d = new AlertDialog.Builder(this).setView(v).setCancelable(false).create();
        if (d.getWindow() != null) d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        ((TextView)v.findViewById(R.id.dialog_title)).setText("Engine Active");
        ((TextView)v.findViewById(R.id.dialog_message)).setText("Background engine is already running. Choose LOGIN to restart.");
        v.findViewById(R.id.btn_positive).setOnClickListener(x -> {
            d.dismiss();
            new Thread(() -> {
                ShellUtils.stopScript(ASSET_FILE_NAME);
                startInitialSetup();
            }).start();
        });
        v.findViewById(R.id.btn_negative).setOnClickListener(x -> { d.dismiss(); finish(); });
        d.show();
    }

    private void showSetupErrorDialog(String error) {
        View v = getLayoutInflater().inflate(R.layout.dialog_custom, null);
        AlertDialog d = new AlertDialog.Builder(this).setView(v).setCancelable(false).create();
        if (d.getWindow() != null) d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        ((TextView)v.findViewById(R.id.dialog_title)).setText("Setup Error");
        ((TextView)v.findViewById(R.id.dialog_message)).setText(error);
        v.findViewById(R.id.btn_positive).setOnClickListener(x -> { d.dismiss(); startInitialSetup(); });
        v.findViewById(R.id.btn_negative).setOnClickListener(x -> { d.dismiss(); finish(); });
        d.show();
    }

    private void startEngineAndAuth(String key) {
        loginButton.setEnabled(false);
        statusText.setText("Preparing Engine...");
        statusText.setTextColor(0xFF00D1D1);

        new Thread(() -> {
            // 🔥 STEP 1: Deploy binary only now
            try {
                deployResources();
            } catch (Exception e) {
                handler.post(() -> {
                    statusText.setText("Setup Failed");
                    loginButton.setEnabled(true);
                });
                return;
            }

            Process process = null;
            try {
                process = Runtime.getRuntime().exec("su");
                final OutputStream os = process.getOutputStream();
                final InputStream is = process.getInputStream();
                final BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
                
                String fullPath = TARGET_FILE;
                String cmd = "chmod 777 " + fullPath + "\n" +
                             fullPath + " --auth-only\n";
                os.write(cmd.getBytes(StandardCharsets.UTF_8));
                os.flush();

                final String nonce = java.util.UUID.randomUUID().toString().substring(0, 8);
                final String expectedResponse = calculateHandshake(nonce);
                
                final boolean[] isSuccess = {false};
                final boolean[] handshakeVerified = {false};
                final boolean[] engineReady = {false};
                final String[] expires = {"N/A"};
                final String[] seller = {"ALi x Owner"};
                final String[] failReason = {null};
                final boolean[] failed = {false};

                Thread readThread = new Thread(() -> {
                    try {
                        String rawLine;
                        while ((rawLine = reader.readLine()) != null) {
                            final String line = stripAnsi(rawLine);
                            if (line.contains("ENGINE_READY") && !engineReady[0]) {
                                engineReady[0] = true;
                                os.write(("INIT_CHALLENGE:" + nonce + "\n").getBytes(StandardCharsets.UTF_8));
                                os.flush();
                                
                                Thread.sleep(300);
                                os.write((key + "\n").getBytes(StandardCharsets.UTF_8));
                                os.flush();
                                handler.post(() -> statusText.setText("Authenticating..."));
                            }
                            
                            if (line.contains("SESSION_VERIFIED:")) {
                                String actualResponse = line.split("SESSION_VERIFIED:")[1].trim();
                                if (actualResponse.equalsIgnoreCase(expectedResponse)) {
                                    handshakeVerified[0] = true;
                                }
                            }

                            if (handshakeVerified[0]) {
                                if (line.contains("ACTIVE") || line.contains("Access Granted") || line.contains("DARK X OWNER")) {
                                    isSuccess[0] = true;
                                }
                                if (line.contains("LOADER_DATA_EXP:")) {
                                    expires[0] = line.split("LOADER_DATA_EXP:")[1].trim();
                                }
                                // Seller branding is fixed to ALi x Owner; engine value is ignored
                            }

                            // Capture the real server/engine failure reason
                            if (line.contains("Authentication Failed:")) {
                                String reason = line.split("Authentication Failed:", 2)[1].trim();
                                if (!reason.isEmpty()) {
                                    failReason[0] = reason;
                                    failed[0] = true;
                                }
                            } else if (line.contains("Please turn off active VPN")) {
                                failReason[0] = "VPN detected. Turn off VPN and retry.";
                                failed[0] = true;
                            } else if (line.contains("Network or internal error")) {
                                failReason[0] = "Network error. Check your connection.";
                                failed[0] = true;
                            } else if (line.contains("Stored key is invalid or expired")) {
                                failReason[0] = "Saved key is invalid or expired.";
                                failed[0] = true;
                            } else if (line.contains("Invalid") || line.contains("Expired")) {
                                if (failReason[0] == null) failReason[0] = line.trim();
                                failed[0] = true;
                            }

                            if (isSuccess[0] && !expires[0].equals("N/A")) break;
                            if (failed[0]) break;
                        }
                    } catch (Exception ignored) {}
                });
                readThread.start();

                long startTime = System.currentTimeMillis();
                while (System.currentTimeMillis() - startTime < 15000) {
                    if (isSuccess[0] && handshakeVerified[0]) break;
                    if (failed[0]) break;
                    Thread.sleep(100);
                }

                if (isSuccess[0] && handshakeVerified[0]) {
                    getSharedPreferences(PREF_NAME, MODE_PRIVATE).edit().putString(KEY_LICENSE, key).apply();
                    process.destroy();
                    
                    // Already exits RAM via --auth-only in performHandshake or similar logic 
                    // But we ensure it's deleted from disk here.
                    ShellUtils.runRootCommand("rm -f " + TARGET_FILE);
                    
                    handler.post(() -> proceedToMain(key, expires[0], seller[0]));
                } else {
                    if (process != null) process.destroy();
                    // 🔥 DELETE ON FAILURE: Remove binary if key is wrong
                    ShellUtils.runRootCommand("rm -f " + TARGET_FILE);
                    handler.post(() -> {
                        String reason = failReason[0];
                        if (reason == null || reason.isEmpty()) {
                            reason = handshakeVerified[0]
                                    ? "Key rejected by server."
                                    : "Security check failed.";
                        }
                        statusText.setText(reason);
                        statusText.setTextColor(0xFFFF4D4D);
                        loginButton.setEnabled(true);
                    });
                }
            } catch (Exception e) {
                if (process != null) process.destroy();
                handler.post(() -> {
                    statusText.setText("Login Error.");
                    loginButton.setEnabled(true);
                });
            }
        }).start();
    }

    private String stripAnsi(String input) {
        if (input == null) return "";
        // Remove ANSI escape sequences (colors, cursor moves, etc.)
        String s = input.replaceAll("\u001B\\[[0-9;?]*[A-Za-z]", "");
        // Remove orphaned SGR remnants like "[0m" when the ESC byte was consumed upstream
        s = s.replaceAll("\\[[0-9;]*m", "");
        s = s.replace("\u001B", "").replace("\r", "");
        return s.trim();
    }

    private void updateLoadingText(String msg) {
        handler.post(() -> loadingText.setText(msg));
    }
}
