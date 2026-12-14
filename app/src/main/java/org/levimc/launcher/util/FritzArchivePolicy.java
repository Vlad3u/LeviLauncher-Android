package org.levimc.launcher.util;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Container inspection only; never establishes authenticity or game entitlement. */
public final class FritzArchivePolicy {
    private FritzArchivePolicy() {}
    public static final long MAX_APK_BYTES = 2L * 1024 * 1024 * 1024;
    public static boolean isBundle(String name) {
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        return n.endsWith(".apks") || n.endsWith(".xapk");
    }
    public static boolean isBase(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        return name.equals("base.apk") || name.equals("com.mojang.minecraftpe.apk");
    }
    public static boolean safeEntry(String path) {
        if (path.isEmpty() || path.startsWith("/") || path.contains("\\") || path.contains(":")) return false;
        for (String part : path.split("/", -1)) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) return false;
        }
        return true;
    }
    public static void copyBounded(InputStream in, OutputStream out, long limit) throws IOException {
        byte[] bytes = new byte[131072];
        long total = 0;
        int n;
        while ((n = in.read(bytes)) != -1) {
            if (n > limit - total) throw new IOException("Archive exceeds inspection limit");
            out.write(bytes, 0, n);
            total += n;
        }
    }
    public static Set<String> gameAbis(ZipFile zip) {
        Set<String> result = new TreeSet<>();
        zip.stream().filter(e -> !e.isDirectory()).map(ZipEntry::getName).forEach(name -> {
            String[] p = name.split("/", -1);
            if (p.length == 3 && p[0].equals("lib") && p[2].equals("libminecraftpe.so")) result.add(p[1]);
        });
        return result;
    }
}
