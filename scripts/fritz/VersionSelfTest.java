import org.levimc.launcher.util.FritzVersion;
public class VersionSelfTest {
    private static int tests;
    private static void check(boolean pass) {
        tests++;
        if (!pass) throw new AssertionError("case " + tests);
    }
    public static void main(String[] args) {
        check(FritzVersion.compare("1.7.8-fritz.1", "1.7.3-fritz.3") > 0);
        check(FritzVersion.compare("1.7.8-fritz.2", "v1.7.8-fritz.1") > 0);
        check(FritzVersion.isForkVersion("1.7.8-fritz.1"));
        check(FritzVersion.compare("1.7.3-fritz.2", "1.7.3-fritz.1") > 0);
        check(FritzVersion.compare("v1.7.3-fritz.10", "1.7.3-fritz.2") > 0);
        check(FritzVersion.compare("1.7.3-fritz.1", "1.7.3-fritz.2") < 0);
        check(FritzVersion.compare("v1.7.3-fritz.2", "1.7.3-fritz.2") == 0);
        check(FritzVersion.compare("1.8.0-fritz.1", "1.7.3-fritz.99") > 0);
        check(FritzVersion.compare("1.7.3", "1.7.3-fritz.1") < 0);
        check(FritzVersion.compare("1.7.3.0-fritz.2", "1.7.3-fritz.2") == 0);
        check(FritzVersion.compare("1.7.3-fritz.999999999999999999999", "1.7.3-fritz.10") > 0);
        check(FritzVersion.isForkVersion("v1.7.3-fritz.2"));
        check(!FritzVersion.isForkVersion("v1.7.3"));
        check(!FritzVersion.isForkVersion("1.7.3-beta.1"));
        check(!FritzVersion.isForkVersion(null));
        check(!FritzVersion.isForkVersion("1.7.3-fritz."));
        try { FritzVersion.compare("bad", "1.7.3"); throw new AssertionError("accepted invalid version"); }
        catch (IllegalArgumentException expected) { tests++; }
        System.out.println("VersionSelfTest: " + tests + " PASS");
    }
}
