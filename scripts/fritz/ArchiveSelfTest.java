import org.levimc.launcher.util.FritzArchivePolicy;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public class ArchiveSelfTest {
    static int count;
    static void check(boolean result) { if (!result) throw new AssertionError("test " + (count+1)); count++; }
    public static void main(String[] args) throws Exception {
        check(FritzArchivePolicy.isBundle("game.apks"));
        check(FritzArchivePolicy.isBundle("Game.XAPK"));
        check(!FritzArchivePolicy.isBundle("game.apk"));
        check(!FritzArchivePolicy.isBundle(null));
        check(!FritzArchivePolicy.isBundle("game.xapk.exe"));
        check(FritzArchivePolicy.isBase("base.apk"));
        check(FritzArchivePolicy.isBase("nested/base.apk"));
        check(FritzArchivePolicy.isBase("com.mojang.minecraftpe.apk"));
        check(!FritzArchivePolicy.isBase("split_config.arm64_v8a.apk"));
        check(FritzArchivePolicy.safeEntry("splits/base.apk"));
        for (String unsafe : List.of("../base.apk", "a/../base.apk", "/base.apk", "a\\base.apk", "a//base.apk", "a/./base.apk", "C:/base.apk")) check(!FritzArchivePolicy.safeEntry(unsafe));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        FritzArchivePolicy.copyBounded(new ByteArrayInputStream(new byte[]{1,2,3}), out, 3);
        check(out.size()==3);
        try { FritzArchivePolicy.copyBounded(new ByteArrayInputStream(new byte[4]), new ByteArrayOutputStream(), 3); throw new AssertionError("limit not enforced"); } catch (IOException expected) { count++; }
        Path archive = Files.createTempFile("fritz-archive-test", ".zip");
        try {
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive))) {
                for (String name : List.of("lib/arm64-v8a/libminecraftpe.so", "lib/x86_64/libother.so", "lib/armeabi-v7a/libminecraftpe.so", "assets/lib/x86/libminecraftpe.so")) {
                    zip.putNextEntry(new ZipEntry(name)); zip.write(1); zip.closeEntry();
                }
            }
            try (ZipFile zip = new ZipFile(archive.toFile())) { check(FritzArchivePolicy.gameAbis(zip).equals(Set.of("arm64-v8a", "armeabi-v7a"))); }
        } finally { Files.deleteIfExists(archive); }
        System.out.println("ArchiveSelfTest: " + count + " PASS");
    }
}
