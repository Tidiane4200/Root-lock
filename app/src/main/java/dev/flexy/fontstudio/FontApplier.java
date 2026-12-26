package dev.flexy.fontstudio;

import android.content.Context;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;

final class FontApplier {
    static final String MODULE_ID = "fluidlock_font";
    static final String MODULE_DIR = "/data/adb/modules/" + MODULE_ID;
    static final String MODULE_FONTS_DIR = MODULE_DIR + "/system/fonts";

    private static final String[] TARGET_FONTS = {
            "OneUISans-VF.ttf",
            "Roboto-Regular.ttf",
            "Roboto-Medium.ttf",
            "Roboto-Bold.ttf",
            "RobotoFlex-Regular.ttf",
            "RobotoStatic-Regular.ttf",
            "SamsungOne-400.ttf",
            "SamsungOne-500.ttf",
            "SamsungOne-600.ttf",
            "SamsungOne-700.ttf",
            "SEC-Regular.ttf",
            "SEC-Medium.ttf",
            "SEC-SemiBold.ttf",
            "SEC-Bold.ttf",
            "DroidSans.ttf",
            "DroidSans-Bold.ttf"
    };

    private static final String[] LEGACY_MODULES = {
            "/data/adb/modules/font_oneui_studio",
            "/data/adb/modules_update/font_oneui_studio",
            "/data/adb/modules/font_plus_jakarta_sans",
            "/data/adb/modules/font_space_grotesk",
            "/data/adb/modules/font_outfit"
    };

    private FontApplier() {
    }

    static final class ExecResult {
        final int exitCode;
        final String output;

        ExecResult(int exitCode, String output) {
            this.exitCode = exitCode;
            this.output = output;
        }
    }

    static final class ApplyResult {
        final boolean success;
        final int mountedCount;
        final String error;

        ApplyResult(boolean success, int mountedCount, String error) {
            this.success = success;
            this.mountedCount = mountedCount;
            this.error = error;
        }
    }

    static ExecResult runRoot(String cmd) {
        try {
            Process p = new ProcessBuilder("su", "-c", cmd)
                    .redirectErrorStream(true)
                    .start();
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line).append('\n');
                }
            }
            int code = p.waitFor();
            return new ExecResult(code, sb.toString().trim());
        } catch (Throwable t) {
            return new ExecResult(-1, String.valueOf(t.getMessage()));
        }
    }

    static boolean hasRoot() {
        ExecResult r = runRoot("id");
        return r.exitCode == 0 && r.output.contains("uid=0");
    }

    static String readInstalledFontName() {
        ExecResult r = runRoot("if [ -f '" + MODULE_DIR + "/module.prop' ] && [ ! -f '" + MODULE_DIR + "/disable' ] && [ ! -f '" + MODULE_DIR + "/remove' ]; then grep '^description=' '" + MODULE_DIR + "/module.prop' | head -n 1; fi");
        if (r.exitCode == 0 && r.output != null && r.output.startsWith("description=")) {
            String desc = r.output.substring("description=".length()).trim();
            int idx = desc.indexOf(':');
            if (idx >= 0 && idx + 1 < desc.length()) {
                return desc.substring(idx + 1).trim();
            }
            return desc;
        }
        return null;
    }

    static File copyStreamToCache(Context ctx, InputStream in, String fileName) throws Exception {
        File out = new File(ctx.getCacheDir(), fileName);
        try (FileOutputStream fos = new FileOutputStream(out)) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) >= 0) {
                if (n > 0) {
                    fos.write(buf, 0, n);
                }
            }
        }
        return out;
    }

    static boolean isLikelyFontFile(File file) {
        if (file == null || !file.isFile() || file.length() < 12) {
            return false;
        }
        byte[] header = new byte[4];
        try (InputStream in = new java.io.FileInputStream(file)) {
            if (in.read(header) < 4) return false;
        } catch (Throwable t) {
            return false;
        }
        // TrueType (00 01 00 00), OpenType CFF (OTTO), Apple TrueType (true), TrueType Collection (ttcf)
        boolean isTtf = header[0] == 0x00 && header[1] == 0x01 && header[2] == 0x00 && header[3] == 0x00;
        boolean isOtf = header[0] == 'O' && header[1] == 'T' && header[2] == 'T' && header[3] == 'O';
        boolean isTrue = header[0] == 't' && header[1] == 'r' && header[2] == 'u' && header[3] == 'e';
        boolean isTtc = header[0] == 't' && header[1] == 't' && header[2] == 'c' && header[3] == 'f';
        return isTtf || isOtf || isTrue || isTtc;
    }

    static ApplyResult applyFontFile(File sourceFontFile, String displayName) {
        if (sourceFontFile == null || !sourceFontFile.isFile()) {
            return new ApplyResult(false, 0, "Fichier de police introuvable.");
        }
        if (!hasRoot()) {
            return new ApplyResult(false, 0, "Accès root requis. Autorisez Fluid Lock dans KernelSU / Magisk.");
        }

        String safeName = sanitizePropValue(displayName);
        String srcPath = shQuote(sourceFontFile.getAbsolutePath());

        StringBuilder script = new StringBuilder();
        script.append("set -e\n");
        script.append("SRC=").append(srcPath).append("\n");
        script.append("MOD=").append(shQuote(MODULE_DIR)).append("\n");
        script.append("FONTS=").append(shQuote(MODULE_FONTS_DIR)).append("\n");

        // Clean legacy modules so they don't conflict
        script.append("rm -rf");
        for (String legacy : LEGACY_MODULES) {
            script.append(' ').append(shQuote(legacy));
        }
        script.append(" 2>/dev/null || true\n");

        // Prepare single persistent module directory
        script.append("mkdir -p \"$FONTS\"\n");
        script.append("rm -f \"$MOD/disable\" \"$MOD/remove\" 2>/dev/null || true\n");
        script.append("cat <<'EOF' > \"$MOD/module.prop\"\n");
        script.append("id=").append(MODULE_ID).append("\n");
        script.append("name=Fluid Lock Font\n");
        script.append("version=1.0\n");
        script.append("versionCode=1\n");
        script.append("author=Fluid Lock\n");
        script.append("description=Police systeme One UI : ").append(safeName).append("\n");
        script.append("EOF\n");

        // Copy font to all Samsung / Android system font targets
        script.append("MOUNTED=0\n");
        for (String target : TARGET_FONTS) {
            script.append("cp -f \"$SRC\" \"$FONTS/").append(target).append("\"\n");
            script.append("chmod 0644 \"$FONTS/").append(target).append("\"\n");
        }

        script.append("chown -R 0:0 \"$MOD\" 2>/dev/null || true\n");
        script.append("chmod 0755 \"$MOD\" \"$MOD/system\" \"$FONTS\"\n");
        script.append("chmod 0644 \"$MOD/module.prop\"\n");
        script.append("chcon -R u:object_r:system_file:s0 \"$MOD/system\" 2>/dev/null || true\n");

        // Attempt live bind mount over existing /system/fonts/* targets
        script.append("set +e\n");
        for (String target : TARGET_FONTS) {
            script.append("if [ -f \"/system/fonts/").append(target).append("\" ]; then\n");
            script.append("  umount -l \"/system/fonts/").append(target).append("\" 2>/dev/null || true\n");
            script.append("  if mount --bind \"$FONTS/").append(target).append("\" \"/system/fonts/").append(target).append("\" 2>/dev/null; then\n");
            script.append("    MOUNTED=$((MOUNTED+1))\n");
            script.append("  fi\n");
            script.append("fi\n");
        }
        script.append("echo \"FLUIDLOCK_MOUNTED=$MOUNTED\"\n");

        ExecResult res = runRoot(script.toString());
        if (res.exitCode != 0) {
            String err = res.output.isEmpty() ? "Code de sortie " + res.exitCode : res.output;
            return new ApplyResult(false, 0, err);
        }

        int mounted = parseMountedCount(res.output);
        return new ApplyResult(true, mounted, null);
    }

    static ApplyResult restoreStockFont() {
        if (!hasRoot()) {
            return new ApplyResult(false, 0, "Accès root requis pour restaurer la police d'origine.");
        }

        StringBuilder script = new StringBuilder();
        script.append("UNMOUNTED=0\n");
        for (String target : TARGET_FONTS) {
            script.append("if mount | grep -q \"/system/fonts/").append(target).append("\"; then\n");
            script.append("  if umount -l \"/system/fonts/").append(target).append("\" 2>/dev/null; then\n");
            script.append("    UNMOUNTED=$((UNMOUNTED+1))\n");
            script.append("  fi\n");
            script.append("fi\n");
        }

        script.append("rm -rf ").append(shQuote(MODULE_DIR))
                .append(' ').append(shQuote("/data/adb/modules_update/" + MODULE_ID));
        for (String legacy : LEGACY_MODULES) {
            script.append(' ').append(shQuote(legacy));
        }
        script.append(" 2>/dev/null || true\n");
        script.append("echo \"FLUIDLOCK_MOUNTED=$UNMOUNTED\"\n");

        ExecResult res = runRoot(script.toString());
        if (res.exitCode != 0) {
            String err = res.output.isEmpty() ? "Code de sortie " + res.exitCode : res.output;
            return new ApplyResult(false, 0, err);
        }
        return new ApplyResult(true, parseMountedCount(res.output), null);
    }

    static ExecResult softReboot() {
        return runRoot("setprop ctl.restart zygote 2>/dev/null || killall zygote 2>/dev/null || killall -9 zygote");
    }

    private static int parseMountedCount(String output) {
        if (output == null) return 0;
        String marker = "FLUIDLOCK_MOUNTED=";
        int idx = output.lastIndexOf(marker);
        if (idx < 0) return 0;
        String rest = output.substring(idx + marker.length()).trim();
        int end = 0;
        while (end < rest.length() && Character.isDigit(rest.charAt(end))) {
            end++;
        }
        if (end == 0) return 0;
        try {
            return Integer.parseInt(rest.substring(0, end));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static String shQuote(String s) {
        return "'" + s.replace("'", "'\\''") + "'";
    }

    private static String sanitizePropValue(String value) {
        if (value == null || value.trim().isEmpty()) {
            return "Police personnalisee";
        }
        return value.replace('\n', ' ').replace('\r', ' ').replace('\'', ' ').trim();
    }
}
