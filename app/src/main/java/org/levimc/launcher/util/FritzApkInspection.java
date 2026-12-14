package org.levimc.launcher.util;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.util.Log;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

/** Preflight diagnostics; the existing installer and launch authorization remain authoritative. */
public final class FritzApkInspection {
    private FritzApkInspection() {}
    public static final class Result {
        public final String version, error;
        Result(String version, String error) { this.version = version; this.error = error; }
    }
    private static Result failure(String reason) { return new Result(null, reason); }
    public static Result inspect(Context context, Uri uri, boolean bundle) {
        File archive = null;
        File base = null;
        Set<String> abis = new TreeSet<>();
        try {
            archive = File.createTempFile("fritz_inspect_", ".apk", context.getCacheDir());
            try (InputStream in = context.getContentResolver().openInputStream(uri);
                 OutputStream out = new FileOutputStream(archive)) {
                if (in == null) return failure("Cannot read selected file");
                FritzArchivePolicy.copyBounded(in, out, FritzArchivePolicy.MAX_APK_BYTES);
            }
            if (bundle) {
                // Read-only inspection of each member using generated temporary filenames.
                try (ZipFile outer = new ZipFile(archive)) {
                    Set<String> names = new HashSet<>();
                    long total = 0;
                    int count = 0;
                    Enumeration<? extends ZipEntry> entries = outer.entries();
                    while (entries.hasMoreElements()) {
                        ZipEntry entry = entries.nextElement();
                        if (entry.isDirectory()) continue;
                        String path = entry.getName();
                        if (!FritzArchivePolicy.safeEntry(path)) return failure("Unsafe archive entry");
                        if (path.toLowerCase(Locale.ROOT).endsWith(".obb")) return failure("OBB bundles are not supported");
                        if (!path.endsWith(".apk")) continue;
                        if (++count > 128 || !names.add(path.substring(path.lastIndexOf('/') + 1))) return failure("Too many or duplicate APK entries");
                        long size = entry.getSize();
                        if (size < 0 || size > FritzArchivePolicy.MAX_APK_BYTES - total) return failure("Bundle exceeds inspection limit");
                        total += size;
                        File member = File.createTempFile("fritz_member_", ".apk", context.getCacheDir());
                        boolean keep = false;
                        try {
                            try (InputStream in = outer.getInputStream(entry); OutputStream out = new FileOutputStream(member)) {
                                FritzArchivePolicy.copyBounded(in, out, size);
                            }
                            try (ZipFile apk = new ZipFile(member)) { abis.addAll(FritzArchivePolicy.gameAbis(apk)); }
                            if (FritzArchivePolicy.isBase(path)) {
                                if (base != null) return failure("Ambiguous base APK");
                                base = member;
                                keep = true;
                            }
                        } finally { if (!keep) member.delete(); }
                    }
                }
                if (base == null) return failure("Bundle is missing a recognized base APK");
            } else {
                try (ZipFile apk = new ZipFile(archive)) { abis.addAll(FritzArchivePolicy.gameAbis(apk)); }
                base = archive;
            }
            PackageInfo info = context.getPackageManager().getPackageArchiveInfo(base.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
            if (info == null) return failure("Invalid or unreadable APK manifest/signing information");
            Log.i("FritzApkImport", "Archive package=" + info.packageName + ", version=" + info.versionName + ", gameABIs=" + abis + ", certSHA256=" + fingerprints(info));
            if (!"com.mojang.minecraftpe".equals(info.packageName)) return failure("Not an official Minecraft package ID: " + info.packageName);
            if (info.versionName == null || info.versionName.isEmpty()) return failure("Missing version metadata");
            if (!abis.contains("arm64-v8a")) return failure("ARM64 Minecraft library missing. Found: " + abis);
            android.content.pm.ApplicationInfo launcher = context.getApplicationInfo();
            File nativeDir = launcher.nativeLibraryDir == null ? null : new File(launcher.nativeLibraryDir);
            // A library's presence does not establish that its hooks will work with this version.
            Log.i("FritzApkImport", "Preloader preflight: target=arm64-v8a, libraryFile="
                    + (nativeDir != null && new File(nativeDir, "libpreloader.so").isFile()) + ", runtimeCompatibility=UNTESTED");
            return new Result("Minecraft_" + info.versionName, null);
        } catch (IOException | RuntimeException e) {
            Log.w("FritzApkImport", "Archive preflight failed", e);
            return failure("Invalid, unreadable or incomplete APK archive");
        } finally {
            if (base != null && !base.equals(archive)) base.delete();
            if (archive != null) archive.delete();
        }
    }
    private static final java.util.concurrent.atomic.AtomicBoolean scanning = new java.util.concurrent.atomic.AtomicBoolean();

    /** Diagnostic candidates only: never register a different package as a playable instance. */
    public static void scanInstalled(Context context) {
        if (!scanning.compareAndSet(false, true)) return;
        Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                PackageManager pm = app.getPackageManager();
                android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_MAIN);
                intent.addCategory(android.content.Intent.CATEGORY_LAUNCHER);
                Set<String> seen = new HashSet<>();
                for (android.content.pm.ResolveInfo resolve : pm.queryIntentActivities(intent, 0)) {
                    if (resolve.activityInfo == null) continue;
                    String name = resolve.activityInfo.packageName;
                    if (!seen.add(name)) continue;
                    String label = String.valueOf(resolve.loadLabel(pm));
                    if (!name.toLowerCase(Locale.ROOT).contains("minecraft") && !label.toLowerCase(Locale.ROOT).contains("minecraft")) continue;
                    try {
                        PackageInfo info = pm.getPackageInfo(name, PackageManager.GET_SIGNING_CERTIFICATES);
                        Set<String> abis = new TreeSet<>();
                        if (info.applicationInfo != null) {
                            List<String> paths = new ArrayList<>();
                            paths.add(info.applicationInfo.sourceDir);
                            if (info.applicationInfo.splitSourceDirs != null) Collections.addAll(paths, info.applicationInfo.splitSourceDirs);
                            for (String path : paths) {
                                if (path == null) continue;
                                try (ZipFile zip = new ZipFile(path)) { abis.addAll(FritzArchivePolicy.gameAbis(zip)); }
                                catch (IOException ignored) { /* Not readable with Android package visibility. */ }
                            }
                        }
                        Log.i("FritzPackages", "Candidate package=" + name + ", version=" + info.versionName
                                + ", gameABIs=" + abis + ", certSHA256=" + fingerprints(info)
                                + ", officialId=" + "com.mojang.minecraftpe".equals(name));
                    } catch (PackageManager.NameNotFoundException | RuntimeException e) {
                        Log.w("FritzPackages", "Candidate metadata unavailable");
                    }
                }
            } catch (RuntimeException e) {
                Log.w("FritzPackages", "Installed package diagnostics unavailable", e);
            } finally { scanning.set(false); }
        }, "fritz-package-diagnostics").start();
    }

    public static String fingerprints(PackageInfo info) {
        if (info.signingInfo == null) return "unavailable";
        Signature[] signatures = info.signingInfo.getApkContentsSigners();
        if (signatures == null) return "unavailable";
        try {
            List<String> result = new ArrayList<>();
            for (Signature signature : signatures) {
                byte[] digest = MessageDigest.getInstance("SHA-256").digest(signature.toByteArray());
                StringBuilder hex = new StringBuilder();
                for (byte b : digest) hex.append(String.format(Locale.ROOT, "%02x", b & 255));
                result.add(hex.toString());
            }
            return result.toString();
        } catch (Exception e) { return "unavailable"; }
    }
}
