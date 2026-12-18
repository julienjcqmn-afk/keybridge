package net.jackysheitan.keybridge;

import java.util.Objects;
import org.deepsymmetry.beatlink.DeviceFinder;

/** `Keybridge --selftest`: checks the key reading and values, the MIDI list and the network listener, without a window. */
final class SelfTest {
    private SelfTest() {}

    static int failures;

    static void check(String what, Object got, Object want) {
        boolean ok = Objects.equals(got, want);
        if (!ok) failures++;
        System.out.println((ok ? "ok   " : "FAIL ") + what + " -> " + got + (ok ? "" : " (want " + want + ")"));
    }

    static String p(String label) {
        Keys.Key k = Keys.parse(label);
        return k == null ? null : k.camelot() + " " + k.name();
    }

    static boolean run() {
        // rekordbox "Classic"
        check("Am", p("Am"), "8A A minor");
        check("F#m", p("F#m"), "11A F# minor");
        check("Db", p("Db"), "3B C# major");
        check("Bbm", p("Bbm"), "3A Bb minor");
        check("B", p("B"), "1B B major");
        check("Abm", p("Abm"), "1A Ab minor");
        check("E major", p("E major"), "12B E major");
        check("C min", p("C min"), "5A C minor");
        check("CM", p("CM"), "8B C major");
        check("Dm", p("Dm"), "7A D minor");
        check("G♯m", p("G♯m"), "1A Ab minor");
        // rekordbox "Alphanumeric" (Camelot)
        check("8A", p("8A"), "8A A minor");
        check("8B", p("8B"), "8B C major");
        check("12b", p("12b"), "12B E major");
        check("1A", p("1A"), "1A Ab minor");
        // all 24 Camelot codes come back as themselves
        for (int n = 1; n <= 12; n++) {
            for (String l : new String[] {"A", "B"}) check("round trip " + n + l, Keys.parse(n + l).camelot(), n + l);
        }
        // nothing / junk
        check("empty", p(""), null);
        check("null", p(null), null);
        check("13A", p("13A"), null);
        check("H", p("H"), null);
        check("Am7", p("Am7"), null);
        // values
        Keys.Key a = Keys.parse("Am");
        check("direct, from C", Keys.keyValue(a, false, 12, 0), 9);
        check("direct, from A", Keys.keyValue(a, false, 12, 9), 0);
        check("spread 12, A", Keys.keyValue(a, true, 12, 0), 104);
        check("spread 12, B", Keys.keyValue(Keys.parse("B"), true, 12, 0), 127);
        check("spread 12, C", Keys.keyValue(Keys.parse("C"), true, 12, 0), 0);

        int outs = Main.findOutputs().size();
        System.out.println("info MIDI outputs found: " + outs);
        try {
            DeviceFinder.getInstance().start();
            System.out.println("info network listener started: " + DeviceFinder.getInstance().isRunning());
            DeviceFinder.getInstance().stop();
        } catch (Exception e) {
            System.out.println("info network listener couldn't start here: " + e);
        }
        System.out.println(failures == 0 ? "SELFTEST OK" : "SELFTEST FAILED: " + failures);
        return failures == 0;
    }
}
