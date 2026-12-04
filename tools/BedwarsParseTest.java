import fr.allan.zenclient.module.bedwars.Bedwars;
import java.util.List;

/** Headless check of the Bed Wars text parsing (sidebar teams). Run like tools/ScanWorldTest (see CLAUDE.md). */
public class BedwarsParseTest {
    static int fails;

    static void check(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) {
        Bedwars.sidebar = List.of("11/28/26  m123A", "", "Diamond II in 4:32", "", "R Red: ✓", "B Blue: 2", "G Green: ✗", "Y Yellow: ✓ YOU", "", "Kills: 3", "www.hypixel.net");
        List<Bedwars.Team> t = Bedwars.teams();
        check(t.size() == 4, "4 teams parsed (got " + t.size() + ")");
        check(t.get(0).name().equals("Red") && t.get(0).status().equals("✓"), "Red has a bed");
        check(t.get(1).status().equals("2"), "Blue: no bed, 2 left");
        check(t.get(3).you() && t.get(3).name().equals("Yellow"), "Yellow is you");
        check(t.stream().noneMatch(x -> x.name().startsWith("Kills")), "'Kills: 3' is not a team");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    }
}
