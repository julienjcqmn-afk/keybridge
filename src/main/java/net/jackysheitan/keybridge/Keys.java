package net.jackysheitan.keybridge;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Musical keys as rekordbox labels them, and the MIDI values Keybridge sends for them. */
public final class Keys {
    private Keys() {}

    /** A key: root 0-11 (0 = C), minor or major. */
    public record Key(int root, boolean minor) {
        public String noteName() { return NAMES[root]; }

        public String name() { return NAMES[root] + (minor ? " minor" : " major"); }

        public String camelot() {
            for (int n = 0; n < 12; n++) {
                if (CAMELOT[n][minor ? 0 : 1] == root) return (n + 1) + (minor ? "A" : "B");
            }
            return "?";
        }
    }

    public static final String[] NAMES = {"C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B"};

    /** Camelot number 1-12 → {root of the A (minor) key, root of the B (major) key}. */
    static final int[][] CAMELOT = {{8, 11}, {3, 6}, {10, 1}, {5, 8}, {0, 3}, {7, 10},
                                   {2, 5}, {9, 0}, {4, 7}, {11, 2}, {6, 9}, {1, 4}};

    private static final Map<String, Integer> NOTES = Map.ofEntries(
            Map.entry("C", 0), Map.entry("B#", 0), Map.entry("C#", 1), Map.entry("DB", 1), Map.entry("D", 2),
            Map.entry("D#", 3), Map.entry("EB", 3), Map.entry("E", 4), Map.entry("FB", 4), Map.entry("E#", 5),
            Map.entry("F", 5), Map.entry("F#", 6), Map.entry("GB", 6), Map.entry("G", 7), Map.entry("G#", 8),
            Map.entry("AB", 8), Map.entry("A", 9), Map.entry("A#", 10), Map.entry("BB", 10), Map.entry("B", 11),
            Map.entry("CB", 11));

    private static final Pattern CAMELOT_LABEL = Pattern.compile("(?i)(\\d{1,2})\\s*([AB])");
    private static final Pattern CLASSIC_LABEL = Pattern.compile("([A-Ga-g])([#b♯♭]?)\\s*(.*)");
    private static final Pattern MINOR_WORD = Pattern.compile("m|(?i:min|minor)");  // "m" is minor, "M" is major
    private static final Pattern MAJOR_WORD = Pattern.compile("|M|(?i:maj|major)");

    /**
     * Reads a rekordbox key label: "Classic" (Am, F#m, Db, Bbm) or "Alphanumeric" (8A, 12B).
     * Returns null for anything else (no key, empty, unknown).
     */
    public static Key parse(String label) {
        if (label == null) return null;
        String s = label.trim();
        if (s.isEmpty()) return null;
        Matcher m = CAMELOT_LABEL.matcher(s);
        if (m.matches()) {
            int n = Integer.parseInt(m.group(1));
            if (n < 1 || n > 12) return null;
            boolean minor = m.group(2).equalsIgnoreCase("A");
            return new Key(CAMELOT[n - 1][minor ? 0 : 1], minor);
        }
        m = CLASSIC_LABEL.matcher(s);
        if (!m.matches()) return null;
        String acc = switch (m.group(2)) { case "♯" -> "#"; case "♭" -> "b"; default -> m.group(2); };
        Integer root = NOTES.get((m.group(1) + acc).toUpperCase(Locale.ROOT));
        if (root == null) return null;
        String rest = m.group(3).trim();
        if (MINOR_WORD.matcher(rest).matches()) return new Key(root, true);
        if (MAJOR_WORD.matcher(rest).matches()) return new Key(root, false);
        return null;
    }

    /**
     * The CC value for the key.
     * direct: the plug-in's own list position (0, 1, 2 …), counted from firstNote.
     * spread: the list position spread over 0-127, for a parameter MIDI-mapped in Ableton with `steps` choices.
     */
    public static int keyValue(Key k, boolean spread, int steps, int firstNote) {
        int i = Math.floorMod(k.root() - firstNote, 12);
        if (!spread) return i;
        if (steps <= 1) return 0;
        return (int) Math.round(Math.min(i, steps - 1) * 127.0 / (steps - 1));
    }
}
