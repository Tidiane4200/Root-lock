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

    // Exact verified One UI 9 system fonts targeted first
    private static final String[] PRIMARY_FONTS = {
            "OneUISans-VF.ttf",
            "Roboto-Regular.ttf",
            "RobotoFlex-Regular.ttf",
            "RobotoStatic-Regular.ttf"
    };

    private static final String[] LEGACY_MODULES = {
            "/data/adb/modules/font_oneui_studio",
            "/data/adb/modules_update/font_oneui_studio",
            "/data/adb/modules/font_plus_jakarta_sans",
            "/data/adb/modules/font_space_grotesk",
            "/data/adb/modules/font_outfit"
    };

    private static volatile String[] cachedGlobalSuPrefix = null;
    private static volatile String cachedSuMethodLabel = "su";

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

    static final class DiagnosticInfo {
        final boolean hasRoot;
        final boolean globalNsActive;
        final String nsMethod;
        final int mountedCount;
        final String installedFontName;

        DiagnosticInfo(boolean hasRoot, boolean globalNsActive, String nsMethod,
                       int mountedCount, String installedFontName) {
            this.hasRoot = hasRoot;
            this.globalNsActive = globalNsActive;
            this.nsMethod = nsMethod;
            this.mountedCount = mountedCount;
            this.installedFontName = installedFontName;
        }
    }

    private static ExecResult execProcess(String... command) {
        try {
            Process p = new ProcessBuilder(command)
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

    static ExecResult runRoot(String cmd) {
        return execProcess("su", "-c", cmd);
    }

    private static String[] resolveGlobalSuPrefix() {
        String[] prefix = cachedGlobalSuPrefix;
        if (prefix != null) return prefix;
        synchronized (FontApplier.class) {
            if (cachedGlobalSuPrefix != null) return cachedGlobalSuPrefix;
            ExecResult r1 = execProcess("su", "--mount-master", "-c", "id");
            if (r1.exitCode == 0 && r1.output.contains("uid=0")) {
                cachedSuMethodLabel = "su --mount-master";
                cachedGlobalSuPrefix = new String[]{"su", "--mount-master", "-c"};
                return cachedGlobalSuPrefix;
            }
            ExecResult r2 = execProcess("su", "-mm", "-c", "id");
            if (r2.exitCode == 0 && r2.output.contains("uid=0")) {
                cachedSuMethodLabel = "su -mm";
                cachedGlobalSuPrefix = new String[]{"su", "-mm", "-c"};
                return cachedGlobalSuPrefix;
            }
            ExecResult r3 = execProcess("su", "-c", "id");
            if (r3.exitCode == 0 && r3.output.contains("uid=0")) {
                cachedSuMethodLabel = "su + nsenter";
                cachedGlobalSuPrefix = new String[]{"su", "-c"};
                return cachedGlobalSuPrefix;
            }
            return new String[]{"su", "-c"};
        }
    }

    private static String wrapForGlobalNamespace(String cmd) {
        return "SELF_NS=$(readlink /proc/self/ns/mnt 2>/dev/null)\n"
                + "INIT_NS=$(readlink /proc/1/ns/mnt 2>/dev/null)\n"
                + "if [ -n \"$INIT_NS\" ] && [ \"$SELF_NS\" != \"$INIT_NS\" ] && command -v nsenter >/dev/null 2>&1; then\n"
                + "  exec nsenter --mount=/proc/1/ns/mnt -- sh -c " + shQuote(cmd) + "\n"
                + "fi\n"
                + cmd;
    }

    static ExecResult runGlobalRoot(String cmd) {
        String[] prefix = resolveGlobalSuPrefix();
        String wrapped = wrapForGlobalNamespace(cmd);
        String[] full = new String[prefix.length + 1];
        System.arraycopy(prefix, 0, full, 0, prefix.length);
        full[prefix.length] = wrapped;
        return execProcess(full);
    }

    static boolean hasRoot() {
        ExecResult r = runGlobalRoot("id");
        return r.exitCode == 0 && r.output.contains("uid=0");
    }

    static DiagnosticInfo checkDiagnostic() {
        String script = "ID_OUT=$(id 2>/dev/null)\n"
                + "SELF_NS=$(readlink /proc/self/ns/mnt 2>/dev/null || echo '')\n"
                + "INIT_NS=$(readlink /proc/1/ns/mnt 2>/dev/null || echo '')\n"
                + "if [ -n \"$INIT_NS\" ] && [ \"$SELF_NS\" = \"$INIT_NS\" ]; then NS_OK=1; else NS_OK=0; fi\n"
                + "VERIFIED=$(grep -c '/system/fonts/' /proc/1/mounts 2>/dev/null || echo 0)\n"
                + "DESC=''\n"
                + "if [ -f " + shQuote(MODULE_DIR + "/module.prop") + " ] && [ ! -f " + shQuote(MODULE_DIR + "/disable") + " ] && [ ! -f " + shQuote(MODULE_DIR + "/remove") + " ]; then\n"
                + "  DESC=$(grep '^description=' " + shQuote(MODULE_DIR + "/module.prop") + " 2>/dev/null | head -n 1)\n"
                + "fi\n"
                + "echo \"FLUIDLOCK_ID=$ID_OUT\"\n"
                + "echo \"FLUIDLOCK_GLOBAL_NS=$NS_OK\"\n"
                + "echo \"FLUIDLOCK_VERIFIED=$VERIFIED\"\n"
                + "echo \"FLUIDLOCK_DESC=$DESC\"\n";

        ExecResult r = runGlobalRoot(script);
        if (r.exitCode != 0 || r.output == null || !r.output.contains("uid=0")) {
            return new DiagnosticInfo(false, false, "aucun", 0, null);
        }
        boolean nsOk = parseIntMarker(r.output, "FLUIDLOCK_GLOBAL_NS=") == 1;
        int mounted = parseIntMarker(r.output, "FLUIDLOCK_VERIFIED=");
        String descLine = parseStringMarker(r.output, "FLUIDLOCK_DESC=");
        String installedName = null;
        if (descLine != null && descLine.startsWith("description=")) {
            String desc = descLine.substring("description=".length()).trim();
            int idx = desc.indexOf(':');
            installedName = (idx >= 0 && idx + 1 < desc.length())
                    ? desc.substring(idx + 1).trim()
                    : desc;
        }
        String method = nsOk ? cachedSuMethodLabel : "namespace isolé";
        return new DiagnosticInfo(true, nsOk, method, mounted, installedName);
    }

    static String readInstalledFontName() {
        return checkDiagnostic().installedFontName;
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

        StringBuilder primaryList = new StringBuilder();
        for (int i = 0; i < PRIMARY_FONTS.length; i++) {
            if (i > 0) primaryList.append(' ');
            primaryList.append(PRIMARY_FONTS[i]);
        }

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

        // Build target list: exact verified One UI 9 fonts first, plus any existing SamsungOne* / SEC* / Roboto-* in /system/fonts/
        script.append("TARGETS=\"").append(primaryList).append("\"\n");
        script.append("for f in /system/fonts/SamsungOne*.ttf /system/fonts/SamsungOne*.otf ")
                .append("/system/fonts/SEC*.ttf /system/fonts/SEC*.otf ")
                .append("/system/fonts/Roboto-*.ttf /system/fonts/Roboto-*.otf; do\n");
        script.append("  [ -f \"$f\" ] || continue\n");
        script.append("  base=$(basename \"$f\")\n");
        script.append("  case \" $TARGETS \" in\n");
        script.append("    *\" $base \"*) ;;\n");
        script.append("    *) TARGETS=\"$TARGETS $base\" ;;\n");
        script.append("  esac\n");
        script.append("done\n");

        // Copy chosen font to world-readable SELinux-labeled module path
        script.append("for target in $TARGETS; do\n");
        script.append("  cp -f \"$SRC\" \"$FONTS/$target\"\n");
        script.append("  chmod 0644 \"$FONTS/$target\"\n");
        script.append("done\n");
        script.append("chown -R 0:0 \"$MOD\" 2>/dev/null || true\n");
        script.append("chmod 0755 \"$MOD\" \"$MOD/system\" \"$FONTS\"\n");
        script.append("chmod 0644 \"$MOD/module.prop\"\n");
        script.append("chcon -R u:object_r:system_file:s0 \"$MOD/system\" 2>/dev/null || true\n");

        // Unmount any previous /system/fonts/* bind-mounts in /proc/1/ns/mnt, then bind-mount fresh
        script.append("set +e\n");
        script.append("while read -r _ mp _; do\n");
        script.append("  case \"$mp\" in\n");
        script.append("    /system/fonts/*) umount -l \"$mp\" 2>/dev/null || true ;;\n");
        script.append("  esac\n");
        script.append("done < /proc/1/mounts\n");

        script.append("ATTEMPTED=0\n");
        script.append("LAST_ERR=''\n");
        script.append("for target in $TARGETS; do\n");
        script.append("  if [ -f \"/system/fonts/$target\" ]; then\n");
        script.append("    if ERR=$(mount --bind \"$FONTS/$target\" \"/system/fonts/$target\" 2>&1); then\n");
        script.append("      ATTEMPTED=$((ATTEMPTED+1))\n");
        script.append("    elif [ -n \"$ERR\" ]; then\n");
        script.append("      LAST_ERR=\"$ERR\"\n");
        script.append("    fi\n");
        script.append("  fi\n");
        script.append("done\n");

        // Verify actual global mounts in /proc/1/mounts
        script.append("VERIFIED=$(grep -c '/system/fonts/' /proc/1/mounts 2>/dev/null || echo 0)\n");
        script.append("SELF_NS=$(readlink /proc/self/ns/mnt 2>/dev/null || echo '')\n");
        script.append("INIT_NS=$(readlink /proc/1/ns/mnt 2>/dev/null || echo '')\n");
        script.append("if [ -n \"$INIT_NS\" ] && [ \"$SELF_NS\" = \"$INIT_NS\" ]; then NS_OK=1; else NS_OK=0; fi\n");
        script.append("echo \"FLUIDLOCK_GLOBAL_NS=$NS_OK\"\n");
        script.append("echo \"FLUIDLOCK_ATTEMPTED=$ATTEMPTED\"\n");
        script.append("echo \"FLUIDLOCK_VERIFIED=$VERIFIED\"\n");
        script.append("if [ -n \"$LAST_ERR\" ]; then echo \"FLUIDLOCK_LAST_ERR=$LAST_ERR\"; fi\n");

        ExecResult res = runGlobalRoot(script.toString());
        if (res.exitCode != 0) {
            String err = res.output.isEmpty() ? "Code de sortie " + res.exitCode : res.output;
            return new ApplyResult(false, 0, err);
        }

        int verified = parseIntMarker(res.output, "FLUIDLOCK_VERIFIED=");
        int attempted = parseIntMarker(res.output, "FLUIDLOCK_ATTEMPTED=");
        boolean nsOk = parseIntMarker(res.output, "FLUIDLOCK_GLOBAL_NS=") == 1;
        String lastErr = parseStringMarker(res.output, "FLUIDLOCK_LAST_ERR=");

        if (verified <= 0) {
            StringBuilder diag = new StringBuilder();
            diag.append("Aucun montage global vérifié dans /proc/1/mounts (0/");
            diag.append(attempted).append(").\n");
            if (!nsOk) {
                diag.append("Cause : le shell root est resté dans un namespace isolé (su --mount-master / nsenter non appliqué).\n");
            } else {
                diag.append("Namespace global actif (").append(cachedSuMethodLabel).append("), mais mount --bind a échoué.\n");
            }
            if (lastErr != null && !lastErr.isEmpty()) {
                diag.append("Détail : ").append(lastErr).append("\n");
            }
            diag.append("Note : la police a tout de même été copiée dans ").append(MODULE_FONTS_DIR).append(".");
            return new ApplyResult(false, 0, diag.toString());
        }

        return new ApplyResult(true, verified, null);
    }

    static ApplyResult restoreStockFont() {
        if (!hasRoot()) {
            return new ApplyResult(false, 0, "Accès root requis pour restaurer la police d'origine.");
        }

        StringBuilder script = new StringBuilder();
        script.append("UNMOUNTED=0\n");
        script.append("while read -r _ mp _; do\n");
        script.append("  case \"$mp\" in\n");
        script.append("    /system/fonts/*)\n");
        script.append("      if umount -l \"$mp\" 2>/dev/null; then\n");
        script.append("        UNMOUNTED=$((UNMOUNTED+1))\n");
        script.append("      fi\n");
        script.append("      ;;\n");
        script.append("  esac\n");
        script.append("done < /proc/1/mounts\n");

        script.append("rm -rf ").append(shQuote(MODULE_DIR))
                .append(' ').append(shQuote("/data/adb/modules_update/" + MODULE_ID));
        for (String legacy : LEGACY_MODULES) {
            script.append(' ').append(shQuote(legacy));
        }
        script.append(" 2>/dev/null || true\n");
        script.append("REMAINING=$(grep -c '/system/fonts/' /proc/1/mounts 2>/dev/null || echo 0)\n");
        script.append("echo \"FLUIDLOCK_UNMOUNTED=$UNMOUNTED\"\n");
        script.append("echo \"FLUIDLOCK_VERIFIED=$REMAINING\"\n");

        ExecResult res = runGlobalRoot(script.toString());
        if (res.exitCode != 0) {
            String err = res.output.isEmpty() ? "Code de sortie " + res.exitCode : res.output;
            return new ApplyResult(false, 0, err);
        }
        return new ApplyResult(true, parseIntMarker(res.output, "FLUIDLOCK_UNMOUNTED="), null);
    }

    static ExecResult softReboot() {
        return runGlobalRoot("setprop ctl.restart zygote 2>/dev/null || killall zygote 2>/dev/null || killall -9 zygote");
    }

    private static int parseIntMarker(String output, String marker) {
        if (output == null) return 0;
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

    private static String parseStringMarker(String output, String marker) {
        if (output == null) return null;
        int idx = output.lastIndexOf(marker);
        if (idx < 0) return null;
        String rest = output.substring(idx + marker.length());
        int nl = rest.indexOf('\n');
        return (nl >= 0 ? rest.substring(0, nl) : rest).trim();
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
