package com.openai.gptchat;

import android.content.Context;
import android.os.Build;
import java.io.BufferedReader;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class ShellUtils {

    private static Boolean sRootAvailable = null;

    /** Engine file name used both inside assets/ and in the app files dir. */
    public static final String ENGINE_FILE_NAME = "com.openai.gptchat";

    /**
     * Picks the engine build that matches the device ABI.
     *
     * The binaries live in assets/engine/<abi>/com.openai.gptchat. Android
     * lists Build.SUPPORTED_ABIS from most to least preferred, so the first
     * directory we actually ship wins. Falling back to arm64-v8a keeps the
     * previous behaviour for devices that report an unusual ABI list.
     */
    public static String engineAssetPath(Context context) {
        Set<String> available = new HashSet<>();
        try {
            String[] dirs = context.getAssets().list("engine");
            if (dirs != null) available.addAll(Arrays.asList(dirs));
        } catch (Exception ignored) {
        }

        String[] abis = (Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0)
                ? Build.SUPPORTED_ABIS
                : new String[]{"arm64-v8a"};

        for (String abi : abis) {
            if (available.contains(abi)) {
                return "engine/" + abi + "/" + ENGINE_FILE_NAME;
            }
        }

        if (available.contains("arm64-v8a")) {
            return "engine/arm64-v8a/" + ENGINE_FILE_NAME;
        }
        for (String dir : available) {
            return "engine/" + dir + "/" + ENGINE_FILE_NAME;
        }
        return "engine/arm64-v8a/" + ENGINE_FILE_NAME;
    }

    public static boolean copyAsset(Context context, String assetName, String targetPath) {
        try (InputStream in = context.getAssets().open(assetName);
             FileOutputStream out = new FileOutputStream(targetPath)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            out.flush();
            File targetFile = new File(targetPath);
            targetFile.setReadable(true, false);
            targetFile.setExecutable(true, false);
            return true;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    public static void executeInBackground(String scriptPath) {
        new Thread(() -> {
            Process p = null;
            try {
                p = Runtime.getRuntime().exec("su");
                try (OutputStream os = p.getOutputStream()) {
                    String parentDir = new File(scriptPath).getParent();
                    String name = new File(scriptPath).getName();
                    // Using nohup to ensure it completely detaches from the terminal
                    String cmd = "cd " + parentDir + "\n" +
                                 "chmod 777 ./" + name + "\n" +
                                 "nohup ./" + name + " > /dev/null 2>&1 &\n" +
                                 "exit\n";
                    os.write(cmd.getBytes(StandardCharsets.UTF_8));
                    os.flush();
                }
                p.waitFor();
            } catch (Exception e) {
                e.printStackTrace();
            } finally {
                if (p != null) p.destroy();
            }
        }).start();
    }

    public static boolean runRootCommand(String command) {
        Process p = null;
        try {
            p = Runtime.getRuntime().exec("su");
            try (OutputStream os = p.getOutputStream()) {
                os.write((command + "\n").getBytes(StandardCharsets.UTF_8));
                os.write("exit\n".getBytes(StandardCharsets.UTF_8));
                os.flush();
            }
            return p.waitFor() == 0;
        } catch (Exception e) {
            return false;
        } finally {
            if (p != null) p.destroy();
        }
    }

    public static boolean isRootAvailable() {
        if (sRootAvailable != null) return sRootAvailable;
        String[] paths = {"/system/bin/su", "/system/xbin/su", "/sbin/su", "/data/local/xbin/su", "/data/local/bin/su"};
        for (String path : paths) {
            if (new File(path).exists()) return sRootAvailable = true;
        }
        Process p = null;
        try {
            p = Runtime.getRuntime().exec(new String[]{"su", "-c", "id"});
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line = reader.readLine();
                return sRootAvailable = (line != null && line.contains("uid=0"));
            }
        } catch (Exception e) {
            return false;
        } finally {
            if (p != null) p.destroy();
        }
    }

    public static boolean isScriptRunning(String scriptName) {
        Process p = null;
        try {
            p = Runtime.getRuntime().exec("su");
            try (OutputStream os = p.getOutputStream();
                 BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                // Match only the extracted engine path, never the app's own process.
                os.write(("pgrep -f \"[/]files/" + scriptName + "\"\n").getBytes(StandardCharsets.UTF_8));
                os.write("exit\n".getBytes(StandardCharsets.UTF_8));
                os.flush();
                String line = reader.readLine();
                return line != null && !line.trim().isEmpty();
            }
        } catch (Exception e) {
            return false;
        } finally {
            if (p != null) p.destroy();
        }
    }

    public static void stopScript(String scriptName) {
        // Path-scoped pattern: avoids matching (and killing) this app's own process.
        runRootCommand("pkill -f \"[/]files/" + scriptName + "\"");
    }
}
