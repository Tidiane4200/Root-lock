package dev.flexy.fontstudio;

import android.content.Context;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

final class FontApplier {
    static final String MODULE_ID = "fluidlock_font";
    static final String MODULE_DIR = "/data/adb/modules/" + MODULE_ID;
    static final String MODULE_UPDATE_DIR = "/data/adb/modules_update/" + MODULE_ID;
    static final String MODULE_FONTS_DIR = MODULE_DIR + "/system/fonts";
    static final String KSUD_BIN = "/data/adb/ksud";

    // Exact verified One UI 9 system fonts targeted first for live bind-mount
    private static final String[] PRIMARY_FONTS = {
            "OneUISans-VF.ttf",
            "Roboto-Regular.ttf",
            "RobotoFlex-Regular.ttf",
            "RobotoStatic-Regular.ttf"
    };

    // Standard zFont 3-style One UI 7/8/9 module font entries inside flashable ZIP
    private static final String[] ZIP_FONT_TARGETS = {
            "OneUISans-VF.ttf",
            "Roboto-Regular.ttf",
            "RobotoFlex-Regular.ttf",
            "RobotoStatic-Regular.ttf",
            "SEC-Regular.ttf",
            "SamsungOne-400.ttf"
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
        final boolean ksudAvailable;
        final boolean ksudInstalled;
        final String ksudDetail;
        final String diagnostic;
        final String error;

        ApplyResult(boolean success, int mountedCount, boolean ksudAvailable, boolean ksudInstalled,
                    String ksudDetail, String diagnostic, String error) {
            this.success = success;
            this.mountedCount = mountedCount;
            this.ksudAvailable = ksudAvailable;
            this.ksudInstalled = ksudInstalled;
            this.ksudDetail = ksudDetail;
            this.diagnostic = diagnostic;
            this.error = error;
        }
    }

    static final class ExportZipResult {
        final boolean success;
        final File zipFile;
        final String savedPath;
        final String error;

        ExportZipResult(boolean success, File zipFile, String savedPath, String error) {
            this.success = success;
            this.zipFile = zipFile;
            this.savedPath = savedPath;
            this.error = error;
        }
    }

    static final class DiagnosticInfo {
        final boolean hasRoot;
        final boolean globalNsActive;
        final boolean ksudAvailable;
        final String nsMethod;
        final int mountedCount;
        final String installedFontName;

        DiagnosticInfo(boolean hasRoot, boolean globalNsActive, boolean ksudAvailable,
                       String nsMethod, int mountedCount, String installedFontName) {
            this.hasRoot = hasRoot;
            this.globalNsActive = globalNsActive;
            this.ksudAvailable = ksudAvailable;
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
                + "if [ -x " + shQuote(KSUD_BIN) + " ]; then KSUD_OK=1; else KSUD_OK=0; fi\n"
                + "VERIFIED=$(grep -c '/system/fonts/' /proc/1/mounts 2>/dev/null || echo 0)\n"
                + "DESC=''\n"
                + "if [ -f " + shQuote(MODULE_UPDATE_DIR + "/module.prop") + " ] && [ ! -f " + shQuote(MODULE_DIR + "/disable") + " ] && [ ! -f " + shQuote(MODULE_DIR + "/remove") + " ]; then\n"
                + "  DESC=$(grep '^description=' " + shQuote(MODULE_UPDATE_DIR + "/module.prop") + " 2>/dev/null | head -n 1)\n"
                + "elif [ -f " + shQuote(MODULE_DIR + "/module.prop") + " ] && [ ! -f " + shQuote(MODULE_DIR + "/disable") + " ] && [ ! -f " + shQuote(MODULE_DIR + "/remove") + " ]; then\n"
                + "  DESC=$(grep '^description=' " + shQuote(MODULE_DIR + "/module.prop") + " 2>/dev/null | head -n 1)\n"
                + "fi\n"
                + "echo \"FLUIDLOCK_ID=$ID_OUT\"\n"
                + "echo \"FLUIDLOCK_GLOBAL_NS=$NS_OK\"\n"
                + "echo \"FLUIDLOCK_KSUD=$KSUD_OK\"\n"
                + "echo \"FLUIDLOCK_VERIFIED=$VERIFIED\"\n"
                + "echo \"FLUIDLOCK_DESC=$DESC\"\n";

        ExecResult r = runGlobalRoot(script);
        if (r.exitCode != 0 || r.output == null || !r.output.contains("uid=0")) {
            return new DiagnosticInfo(false, false, false, "aucun", 0, null);
        }
        boolean nsOk = parseIntMarker(r.output, "FLUIDLOCK_GLOBAL_NS=") == 1;
        boolean ksudOk = parseIntMarker(r.output, "FLUIDLOCK_KSUD=") == 1;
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
        return new DiagnosticInfo(true, nsOk, ksudOk, method, mounted, installedName);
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
        try (InputStream in = new FileInputStream(file)) {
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

    /**
     * Builds a proven zFont 3-style flashable KernelSU Next / Magisk module ZIP using pure JDK ZipOutputStream.
     * Saved to /sdcard/Download/FluidLock_Font_<SafeName>.zip with fallback to ctx.getExternalFilesDir(null).
     */
    static ExportZipResult exportKsuModuleZip(Context ctx, File sourceFontFile, String displayName) {
        if (sourceFontFile == null || !sourceFontFile.isFile()) {
            return new ExportZipResult(false, null, null, "Fichier de police introuvable.");
        }
        String safeFileToken = sanitizeFileNameToken(displayName);
        String zipFileName = "FluidLock_Font_" + safeFileToken + ".zip";

        File downloadDir = new File("/sdcard/Download");
        File primaryOut = new File(downloadDir, zipFileName);

        // 1. Try writing directly to /sdcard/Download/FluidLock_Font_<SafeName>.zip
        try {
            if (!downloadDir.exists()) {
                //noinspection ResultOfMethodCallIgnored
                downloadDir.mkdirs();
            }
            writeKsuModuleZip(sourceFontFile, displayName, primaryOut);
            if (primaryOut.isFile() && primaryOut.length() > 0) {
                return new ExportZipResult(true, primaryOut, primaryOut.getAbsolutePath(), null);
            }
        } catch (Throwable ignored) {
            // Fall through to app-external fallback (Android 11+ scoped storage)
        }

        // 2. Fallback to ctx.getExternalFilesDir(null)
        File fallbackDir = ctx != null ? ctx.getExternalFilesDir(null) : sourceFontFile.getParentFile();
        if (fallbackDir == null && ctx != null) {
            fallbackDir = ctx.getCacheDir();
        }
        if (fallbackDir == null) {
            return new ExportZipResult(false, null, null, "Aucun dossier accessible pour enregistrer le ZIP.");
        }
        if (!fallbackDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            fallbackDir.mkdirs();
        }
        File fallbackOut = new File(fallbackDir, zipFileName);
        try {
            writeKsuModuleZip(sourceFontFile, displayName, fallbackOut);
        } catch (Throwable t) {
            return new ExportZipResult(false, null, null, "Impossible de créer le ZIP : " + t.getMessage());
        }

        // 3. If root is available, mirror to /sdcard/Download so it's immediately visible in KernelSU Next Manager
        if (hasRoot()) {
            String cpCmd = "mkdir -p /sdcard/Download && cp -f "
                    + shQuote(fallbackOut.getAbsolutePath()) + " "
                    + shQuote(primaryOut.getAbsolutePath())
                    + " && chmod 0644 " + shQuote(primaryOut.getAbsolutePath());
            ExecResult cpRes = runGlobalRoot(cpCmd);
            if (cpRes.exitCode == 0) {
                return new ExportZipResult(true, primaryOut, primaryOut.getAbsolutePath(), null);
            }
        }

        return new ExportZipResult(true, fallbackOut, fallbackOut.getAbsolutePath(), null);
    }

    static ExecResult installKsuModuleZip(File zipFile) {
        if (zipFile == null || !zipFile.isFile()) {
            return new ExecResult(-1, "Fichier ZIP introuvable.");
        }
        String tmpZip = "/data/local/tmp/fluidlock_font_manual.zip";
        String script = "if [ ! -x " + shQuote(KSUD_BIN) + " ]; then echo 'ksud introuvable'; exit 127; fi\n"
                + "cp -f " + shQuote(zipFile.getAbsolutePath()) + " " + shQuote(tmpZip) + "\n"
                + "chmod 0644 " + shQuote(tmpZip) + "\n"
                + shQuote(KSUD_BIN) + " module install " + shQuote(tmpZip) + "\n"
                + "RC=$?\n"
                + "rm -f " + shQuote(tmpZip) + " 2>/dev/null || true\n"
                + "exit $RC\n";
        return runGlobalRoot(script);
    }

    private static void writeKsuModuleZip(File sourceFontFile, String displayName, File destZip) throws IOException {
        String safePropName = sanitizePropValue(displayName);
        String moduleProp = "id=" + MODULE_ID + "\n"
                + "name=Fluid Lock Font (" + safePropName + ")\n"
                + "version=v2.0\n"
                + "versionCode=2\n"
                + "author=Fluid Lock\n"
                + "description=Police systeme One UI : " + safePropName + "\n";

        String updateBinary = "#!/sbin/sh\n"
                + "umask 022\n"
                + "ui_print() { echo \"$1\"; }\n"
                + "require_new_magisk() {\n"
                + "  ui_print \"*******************************\"\n"
                + "  ui_print \" Please install Magisk v20.4+! \"\n"
                + "  ui_print \"*******************************\"\n"
                + "  exit 1\n"
                + "}\n"
                + "OUTFD=$2\n"
                + "ZIPFILE=$3\n"
                + "mount /data 2>/dev/null\n"
                + "[ -f /data/adb/magisk/util_functions.sh ] || require_new_magisk\n"
                + ". /data/adb/magisk/util_functions.sh\n"
                + "[ $MAGISK_VER_CODE -lt 20400 ] && require_new_magisk\n"
                + "install_module\n"
                + "exit 0\n";

        String updaterScript = "#MAGISK\n";

        String customizeSh = "#!/system/bin/sh\n"
                + "ui_print \"- Installation de Fluid Lock Font (" + safePropName + ")...\"\n"
                + "set_perm_recursive \"$MODPATH\" 0 0 0755 0644\n"
                + "if [ -d \"$MODPATH/system/fonts\" ]; then\n"
                + "  set_perm_recursive \"$MODPATH/system/fonts\" 0 0 0755 0644 u:object_r:system_file:s0\n"
                + "  chmod 0644 \"$MODPATH/system/fonts/\"* 2>/dev/null || true\n"
                + "  chcon -R u:object_r:system_file:s0 \"$MODPATH/system/fonts\" 2>/dev/null || true\n"
                + "fi\n"
                + "ui_print \"- Module Fluid Lock Font installe avec succes !\"\n";

        String postFsDataSh = "#!/system/bin/sh\n"
                + "MODDIR=${0%/*}\n"
                + "if [ -d \"$MODDIR/system/fonts\" ]; then\n"
                + "  chmod 0755 \"$MODDIR/system\" \"$MODDIR/system/fonts\" 2>/dev/null || true\n"
                + "  chmod 0644 \"$MODDIR/system/fonts/\"* 2>/dev/null || true\n"
                + "  chcon -R u:object_r:system_file:s0 \"$MODDIR/system/fonts\" 2>/dev/null || true\n"
                + "fi\n";

        byte[] buffer = new byte[16384];
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(destZip))) {
            putTextEntry(zos, "module.prop", moduleProp);
            putTextEntry(zos, "META-INF/com/google/android/update-binary", updateBinary);
            putTextEntry(zos, "META-INF/com/google/android/updater-script", updaterScript);
            putTextEntry(zos, "customize.sh", customizeSh);
            putTextEntry(zos, "post-fs-data.sh", postFsDataSh);

            for (String targetFont : ZIP_FONT_TARGETS) {
                putFileEntry(zos, "system/fonts/" + targetFont, sourceFontFile, buffer);
            }
            zos.finish();
        }
    }

    private static void putTextEntry(ZipOutputStream zos, String entryName, String content) throws IOException {
        ZipEntry entry = new ZipEntry(entryName);
        zos.putNextEntry(entry);
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private static void putFileEntry(ZipOutputStream zos, String entryName, File file, byte[] buffer) throws IOException {
        ZipEntry entry = new ZipEntry(entryName);
        zos.putNextEntry(entry);
        try (FileInputStream fis = new FileInputStream(file)) {
            int n;
            while ((n = fis.read(buffer)) >= 0) {
                if (n > 0) {
                    zos.write(buffer, 0, n);
                }
            }
        }
        zos.closeEntry();
    }

    static ApplyResult applyFontFile(File sourceFontFile, String displayName) {
        if (sourceFontFile == null || !sourceFontFile.isFile()) {
            return new ApplyResult(false, 0, false, false, null, null, "Fichier de police introuvable.");
        }
        if (!hasRoot()) {
            return new ApplyResult(false, 0, false, false, null, null,
                    "Accès root requis. Autorisez Fluid Lock dans KernelSU / Magisk.");
        }

        String safeName = sanitizePropValue(displayName);
        String srcPath = shQuote(sourceFontFile.getAbsolutePath());

        // Prepare a temporary KSU/Magisk module ZIP for native `ksud module install`
        File tempZip = null;
        try {
            File parentDir = sourceFontFile.getParentFile();
            if (parentDir != null && parentDir.isDirectory()) {
                tempZip = new File(parentDir, "fluidlock_font_apply_tmp.zip");
                writeKsuModuleZip(sourceFontFile, displayName, tempZip);
            }
        } catch (Throwable ignored) {
            tempZip = null;
        }

        StringBuilder primaryList = new StringBuilder();
        for (int i = 0; i < PRIMARY_FONTS.length; i++) {
            if (i > 0) primaryList.append(' ');
            primaryList.append(PRIMARY_FONTS[i]);
        }

        StringBuilder script = new StringBuilder();
        script.append("SRC=").append(srcPath).append("\n");
        script.append("MOD=").append(shQuote(MODULE_DIR)).append("\n");
        script.append("FONTS=").append(shQuote(MODULE_FONTS_DIR)).append("\n");
        script.append("KSUD=").append(shQuote(KSUD_BIN)).append("\n");
        script.append("KSUD_AVAIL=0\n");
        script.append("KSUD_OK=0\n");
        script.append("KSUD_MSG=''\n");

        // Clean legacy modules so they don't conflict
        script.append("rm -rf");
        for (String legacy : LEGACY_MODULES) {
            script.append(' ').append(shQuote(legacy));
        }
        script.append(" 2>/dev/null || true\n");

        // Step 1: Native KernelSU Next module installation via `ksud module install <zip>`
        if (tempZip != null && tempZip.isFile()) {
            String tmpRootZip = "/data/local/tmp/fluidlock_font_apply.zip";
            script.append("if [ -x \"$KSUD\" ]; then\n");
            script.append("  KSUD_AVAIL=1\n");
            script.append("  cp -f ").append(shQuote(tempZip.getAbsolutePath())).append(" ").append(shQuote(tmpRootZip)).append(" 2>/dev/null || true\n");
            script.append("  chmod 0644 ").append(shQuote(tmpRootZip)).append(" 2>/dev/null || true\n");
            script.append("  if KSUD_OUT=$(\"$KSUD\" module install ").append(shQuote(tmpRootZip)).append(" 2>&1); then\n");
            script.append("    KSUD_OK=1\n");
            script.append("    KSUD_MSG=$(printf '%s' \"$KSUD_OUT\" | tr '\\n' ' ' | cut -c1-180)\n");
            script.append("  else\n");
            script.append("    KSUD_OK=0\n");
            script.append("    KSUD_MSG=$(printf '%s' \"$KSUD_OUT\" | tr '\\n' ' ' | cut -c1-180)\n");
            script.append("  fi\n");
            script.append("  rm -f ").append(shQuote(tmpRootZip)).append(" 2>/dev/null || true\n");
            script.append("fi\n");
        } else {
            script.append("if [ -x \"$KSUD\" ]; then KSUD_AVAIL=1; fi\n");
        }

        // Step 2: Prepare persistent module directory & SELinux context for live bind-mount
        script.append("mkdir -p \"$FONTS\"\n");
        script.append("rm -f \"$MOD/disable\" \"$MOD/remove\" 2>/dev/null || true\n");
        script.append("cat <<'EOF' > \"$MOD/module.prop\"\n");
        script.append("id=").append(MODULE_ID).append("\n");
        script.append("name=Fluid Lock Font (").append(safeName).append(")\n");
        script.append("version=v2.0\n");
        script.append("versionCode=2\n");
        script.append("author=Fluid Lock\n");
        script.append("description=Police systeme One UI : ").append(safeName).append("\n");
        script.append("EOF\n");

        // Build target list: verified One UI 9 fonts first, plus any existing SamsungOne* / SEC* / Roboto-* in /system/fonts/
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
        script.append("chmod 0755 \"$MOD\" \"$MOD/system\" \"$FONTS\" 2>/dev/null || true\n");
        script.append("chmod 0644 \"$MOD/module.prop\" 2>/dev/null || true\n");
        script.append("chcon -R u:object_r:system_file:s0 \"$MOD/system\" 2>/dev/null || true\n");

        // Step 3: Global /proc/1/ns/mnt bind-mount over real One UI 9 font files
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
        script.append("      chcon u:object_r:system_file:s0 \"/system/fonts/$target\" 2>/dev/null || true\n");
        script.append("      ATTEMPTED=$((ATTEMPTED+1))\n");
        script.append("    elif [ -n \"$ERR\" ]; then\n");
        script.append("      LAST_ERR=\"$ERR\"\n");
        script.append("    fi\n");
        script.append("  fi\n");
        script.append("done\n");

        // Step 4: Verify actual global mounts in /proc/1/mounts
        script.append("VERIFIED=$(grep -c '/system/fonts/' /proc/1/mounts 2>/dev/null || echo 0)\n");
        script.append("SELF_NS=$(readlink /proc/self/ns/mnt 2>/dev/null || echo '')\n");
        script.append("INIT_NS=$(readlink /proc/1/ns/mnt 2>/dev/null || echo '')\n");
        script.append("if [ -n \"$INIT_NS\" ] && [ \"$SELF_NS\" = \"$INIT_NS\" ]; then NS_OK=1; else NS_OK=0; fi\n");
        script.append("echo \"FLUIDLOCK_KSUD_AVAIL=$KSUD_AVAIL\"\n");
        script.append("echo \"FLUIDLOCK_KSUD_OK=$KSUD_OK\"\n");
        script.append("echo \"FLUIDLOCK_KSUD_MSG=$KSUD_MSG\"\n");
        script.append("echo \"FLUIDLOCK_GLOBAL_NS=$NS_OK\"\n");
        script.append("echo \"FLUIDLOCK_ATTEMPTED=$ATTEMPTED\"\n");
        script.append("echo \"FLUIDLOCK_VERIFIED=$VERIFIED\"\n");
        script.append("if [ -n \"$LAST_ERR\" ]; then echo \"FLUIDLOCK_LAST_ERR=$LAST_ERR\"; fi\n");

        ExecResult res;
        try {
            res = runGlobalRoot(script.toString());
        } finally {
            if (tempZip != null) {
                //noinspection ResultOfMethodCallIgnored
                tempZip.delete();
            }
        }

        if (res.exitCode != 0 && (res.output == null || !res.output.contains("FLUIDLOCK_VERIFIED="))) {
            String err = (res.output == null || res.output.isEmpty())
                    ? "Code de sortie " + res.exitCode
                    : res.output;
            return new ApplyResult(false, 0, false, false, null, null, err);
        }

        boolean ksudAvail = parseIntMarker(res.output, "FLUIDLOCK_KSUD_AVAIL=") == 1;
        boolean ksudOk = parseIntMarker(res.output, "FLUIDLOCK_KSUD_OK=") == 1;
        String ksudMsg = parseStringMarker(res.output, "FLUIDLOCK_KSUD_MSG=");
        int verified = parseIntMarker(res.output, "FLUIDLOCK_VERIFIED=");
        int attempted = parseIntMarker(res.output, "FLUIDLOCK_ATTEMPTED=");
        boolean nsOk = parseIntMarker(res.output, "FLUIDLOCK_GLOBAL_NS=") == 1;
        String lastErr = parseStringMarker(res.output, "FLUIDLOCK_LAST_ERR=");

        StringBuilder diag = new StringBuilder();
        if (ksudAvail) {
            diag.append("• KernelSU Next (ksud) : ")
                    .append(ksudOk ? "Module installé avec succès ✓" : "Échec de ksud module install")
                    .append("\n");
            if (!ksudOk && ksudMsg != null && !ksudMsg.isEmpty()) {
                diag.append("  Détail ksud : ").append(ksudMsg).append("\n");
            }
        } else {
            diag.append("• KernelSU CLI (/data/adb/ksud) : non détecté (module copié dans ")
                    .append(MODULE_DIR).append(")\n");
        }
        diag.append("• Montages live (/proc/1/mounts) : ")
                .append(verified).append(" actif(s)")
                .append(nsOk ? " (namespace global " + cachedSuMethodLabel + ")" : " (namespace isolé)");
        if (verified <= 0 && lastErr != null && !lastErr.isEmpty()) {
            diag.append("\n  Détail mount : ").append(lastErr);
        }

        if (ksudOk || verified > 0) {
            return new ApplyResult(true, verified, ksudAvail, ksudOk, ksudMsg, diag.toString(), null);
        }

        StringBuilder errBuilder = new StringBuilder();
        errBuilder.append("Aucun montage global vérifié dans /proc/1/mounts (0/")
                .append(attempted).append(") et ksud n'a pas installé le module.\n\n")
                .append(diag)
                .append("\n\nAstuce : utilisez le bouton \"📦 Exporter ZIP KernelSU / Magisk\" pour flasher le module manuellement dans KernelSU Next.");
        return new ApplyResult(false, 0, ksudAvail, false, ksudMsg, diag.toString(), errBuilder.toString());
    }

    static ApplyResult restoreStockFont() {
        if (!hasRoot()) {
            return new ApplyResult(false, 0, false, false, null, null,
                    "Accès root requis pour restaurer la police d'origine.");
        }

        StringBuilder script = new StringBuilder();
        script.append("if [ -x ").append(shQuote(KSUD_BIN)).append(" ]; then\n");
        script.append("  ").append(shQuote(KSUD_BIN)).append(" module uninstall ").append(shQuote(MODULE_ID)).append(" 2>/dev/null || true\n");
        script.append("fi\n");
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
                .append(' ').append(shQuote(MODULE_UPDATE_DIR));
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
            return new ApplyResult(false, 0, false, false, null, null, err);
        }
        int unmounted = parseIntMarker(res.output, "FLUIDLOCK_UNMOUNTED=");
        return new ApplyResult(true, unmounted, false, false, null, null, null);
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
        return value.replace('\n', ' ').replace('\r', ' ').replace('\'', ' ').replace('"', ' ').trim();
    }

    private static String sanitizeFileNameToken(String value) {
        if (value == null || value.trim().isEmpty()) {
            return "Custom";
        }
        String cleaned = value.trim().replaceAll("[^a-zA-Z0-9_-]+", "_");
        cleaned = cleaned.replaceAll("^_+|_+$", "");
        return cleaned.isEmpty() ? "Custom" : cleaned;
    }
}
