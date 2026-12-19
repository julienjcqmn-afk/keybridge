package net.jackysheitan.keybridge;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;
import javax.sound.midi.MidiDevice;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.Receiver;
import javax.sound.midi.Sequencer;
import javax.sound.midi.ShortMessage;
import javax.sound.midi.Synthesizer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import org.deepsymmetry.beatlink.CdjStatus;
import org.deepsymmetry.beatlink.DeviceFinder;
import org.deepsymmetry.beatlink.DeviceUpdate;
import org.deepsymmetry.beatlink.VirtualCdj;
import org.deepsymmetry.beatlink.data.CrateDigger;
import org.deepsymmetry.beatlink.data.MetadataFinder;
import org.deepsymmetry.beatlink.data.TrackMetadata;
import uk.co.xfactorylibrarians.coremidi4j.CoreMidiDeviceProvider;

/** Keybridge: sends the key of the track on the CDJs as MIDI CCs (key + scale). */
public final class Main {
    static final String VERSION = Main.class.getPackage().getImplementationVersion() != null
            ? Main.class.getPackage().getImplementationVersion() : "dev";
    static final Preferences PREFS = Preferences.userNodeForPackage(Main.class);
    static final String[] FOLLOW = {"Master player", "Player 1", "Player 2", "Player 3", "Player 4", "Player 5", "Player 6"};
    static final String[] KEY_MODES = {"0–11, one number per key", "Spread over 0–127 (mapped in Ableton)"};

    // what the user picks; read on the Swing thread only
    final JComboBox<String> follow = new JComboBox<>(FOLLOW);
    final JComboBox<String> output = new JComboBox<>();
    final JSpinner channel = spinner(1, 1, 16);
    final JSpinner keyCc = spinner(20, 0, 127);
    final JSpinner scaleCc = spinner(21, 0, 127);
    final JComboBox<String> keyMode = new JComboBox<>(KEY_MODES);
    final JSpinner keySteps = spinner(12, 2, 128);
    final JComboBox<String> firstNote = new JComboBox<>(Keys.NAMES);
    final JSpinner majorValue = spinner(0, 0, 127);
    final JSpinner minorValue = spinner(1, 0, 127);
    final JSpinner tryValue = spinner(64, 0, 127);

    final JLabel bigKey = new JLabel("–", SwingConstants.CENTER);
    final JLabel keyName = new JLabel("Waiting for a track", SwingConstants.CENTER);
    final JLabel track = new JLabel(" ", SwingConstants.CENTER);
    final JLabel status = new JLabel("Looking for CDJs on the network…");
    final JLabel sent = new JLabel(" ");

    List<MidiDevice.Info> outputs = new ArrayList<>();
    MidiDevice openDevice;
    Receiver receiver;
    Keys.Key lastSentKey;   // what went out last, so a key is only sent when it changes
    String lastSentSettings = "";
    volatile String networkProblem;

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("--selftest")) {
            System.exit(SelfTest.run() ? 0 : 1);
        }
        System.setProperty("apple.awt.application.name", "Keybridge");
        UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        Main app = new Main();
        SwingUtilities.invokeLater(app::show);
        app.startNetwork();
    }

    static JSpinner spinner(int value, int min, int max) {
        return new JSpinner(new SpinnerNumberModel(value, min, max, 1));
    }

    // ---------- the window ----------

    void show() {
        JFrame f = new JFrame("Keybridge " + VERSION);
        f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        bigKey.setFont(bigKey.getFont().deriveFont(Font.BOLD, 64f));
        keyName.setFont(keyName.getFont().deriveFont(Font.PLAIN, 20f));
        track.setForeground(Color.GRAY);
        status.setForeground(Color.GRAY);
        sent.setForeground(Color.GRAY);

        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        for (JComponent c : new JComponent[] {bigKey, keyName, track}) {
            c.setAlignmentX(0.5f);
            top.add(c);
        }
        top.setBorder(BorderFactory.createEmptyBorder(16, 16, 8, 16));

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 16));
        int[] row = {0};
        JButton refresh = new JButton("Refresh");
        refresh.addActionListener(e -> loadOutputs());
        JPanel outRow = new JPanel(new BorderLayout(6, 0));
        outRow.add(output, BorderLayout.CENTER);
        outRow.add(refresh, BorderLayout.EAST);
        addRow(form, row, "Follow", follow);
        addRow(form, row, "MIDI output", outRow);
        addRow(form, row, "MIDI channel", channel);
        addRow(form, row, "Key CC", keyCc);
        addRow(form, row, "Scale CC", scaleCc);
        addRow(form, row, "Key values", keyMode);
        addRow(form, row, "Keys in the plug-in's list", keySteps);
        addRow(form, row, "First key in that list", firstNote);
        addRow(form, row, "Value for major", majorValue);
        addRow(form, row, "Value for minor", minorValue);

        JButton sendNow = new JButton("Send key now");
        sendNow.addActionListener(e -> { lastSentKey = null; tick(); });
        JButton learnKey = new JButton("Send key CC only");
        learnKey.setToolTipText("For MIDI learn: sends only the key CC");
        learnKey.addActionListener(e -> learn(true));
        JButton learnScale = new JButton("Send scale CC only");
        learnScale.setToolTipText("For MIDI learn: sends only the scale CC");
        learnScale.addActionListener(e -> learn(false));
        JButton tryKey = new JButton("→ key CC");
        tryKey.addActionListener(e -> { if (sendCc(num(keyCc), num(tryValue))) sent.setText("Sent CC " + num(keyCc) + " = " + num(tryValue) + " (test)"); });
        JButton tryScale = new JButton("→ scale CC");
        tryScale.addActionListener(e -> { if (sendCc(num(scaleCc), num(tryValue))) sent.setText("Sent CC " + num(scaleCc) + " = " + num(tryValue) + " (test)"); });
        JPanel tryRow = new JPanel(new BorderLayout(6, 0));
        tryRow.add(tryValue, BorderLayout.CENTER);
        JPanel tryButtons = new JPanel(new java.awt.GridLayout(1, 2, 6, 0));
        tryButtons.add(tryKey);
        tryButtons.add(tryScale);
        tryRow.add(tryButtons, BorderLayout.EAST);
        tryRow.setToolTipText("Send any value, to find which value selects which key or scale in the plug-in");
        addRow(form, row, "Try a value", tryRow);

        JPanel buttons = new JPanel();
        buttons.add(sendNow);
        buttons.add(learnKey);
        buttons.add(learnScale);

        JPanel bottom = new JPanel();
        bottom.setLayout(new BoxLayout(bottom, BoxLayout.Y_AXIS));
        bottom.add(buttons);
        for (JLabel l : new JLabel[] {sent, status}) {
            l.setAlignmentX(0.5f);
            bottom.add(l);
        }
        bottom.add(Box.createVerticalStrut(10));

        f.getContentPane().add(top, BorderLayout.NORTH);
        f.getContentPane().add(form, BorderLayout.CENTER);
        f.getContentPane().add(bottom, BorderLayout.SOUTH);

        loadSettings();
        loadOutputs();
        keyMode.addActionListener(e -> keySteps.setEnabled(keyMode.getSelectedIndex() == 1));
        keySteps.setEnabled(keyMode.getSelectedIndex() == 1);
        output.addActionListener(e -> { openOutput(); saveSettings(); });
        for (JComboBox<?> c : List.of(follow, keyMode, firstNote)) c.addActionListener(e -> saveSettings());
        for (JSpinner s : List.of(channel, keyCc, scaleCc, keySteps, majorValue, minorValue)) s.addChangeListener(e -> saveSettings());

        f.pack();
        f.setLocationRelativeTo(null);
        f.setVisible(true);
        new Timer(300, e -> tick()).start();
    }

    static void addRow(JPanel p, int[] row, String label, JComponent c) {
        GridBagConstraints a = new GridBagConstraints();
        a.gridx = 0;
        a.gridy = row[0];
        a.anchor = GridBagConstraints.LINE_END;
        a.insets = new Insets(3, 0, 3, 10);
        p.add(new JLabel(label), a);
        GridBagConstraints b = new GridBagConstraints();
        b.gridx = 1;
        b.gridy = row[0]++;
        b.fill = GridBagConstraints.HORIZONTAL;
        b.weightx = 1;
        b.insets = new Insets(3, 0, 3, 0);
        p.add(c, b);
    }

    int num(JSpinner s) { return ((Number) s.getValue()).intValue(); }

    void loadSettings() {
        follow.setSelectedIndex(Math.max(0, Math.min(FOLLOW.length - 1, PREFS.getInt("follow", 0))));
        channel.setValue(PREFS.getInt("channel", 1));
        keyCc.setValue(PREFS.getInt("keyCc", 20));
        scaleCc.setValue(PREFS.getInt("scaleCc", 21));
        keyMode.setSelectedIndex(PREFS.getInt("keyMode", 1) == 1 ? 1 : 0);  // Auto-Tune reads a CC like a knob over 0-127
        keySteps.setValue(PREFS.getInt("keySteps", 12));
        firstNote.setSelectedIndex(Math.floorMod(PREFS.getInt("firstNote", 0), 12));
        majorValue.setValue(PREFS.getInt("majorValue", 0));
        minorValue.setValue(PREFS.getInt("minorValue", 1));
    }

    void saveSettings() {
        PREFS.putInt("follow", follow.getSelectedIndex());
        PREFS.putInt("channel", num(channel));
        PREFS.putInt("keyCc", num(keyCc));
        PREFS.putInt("scaleCc", num(scaleCc));
        PREFS.putInt("keyMode", keyMode.getSelectedIndex());
        PREFS.putInt("keySteps", num(keySteps));
        PREFS.putInt("firstNote", firstNote.getSelectedIndex());
        PREFS.putInt("majorValue", num(majorValue));
        PREFS.putInt("minorValue", num(minorValue));
        if (output.getSelectedItem() != null) PREFS.put("output", (String) output.getSelectedItem());
    }

    // ---------- MIDI ----------

    static String shortName(MidiDevice.Info i) {
        return i.getName().replaceFirst("^CoreMIDI4J - ", "");
    }

    static List<MidiDevice.Info> findOutputs() {
        MidiDevice.Info[] infos;
        try {
            infos = CoreMidiDeviceProvider.getMidiDeviceInfo();  // macOS: CoreMIDI, sees new ports without a restart
        } catch (Throwable t) {
            infos = MidiSystem.getMidiDeviceInfo();
        }
        List<MidiDevice.Info> out = new ArrayList<>();
        for (MidiDevice.Info i : infos) {
            try {
                MidiDevice d = MidiSystem.getMidiDevice(i);
                if (!(d instanceof Sequencer) && !(d instanceof Synthesizer) && d.getMaxReceivers() != 0) out.add(i);
            } catch (Exception ignored) {
                // a device that went away while we looked
            }
        }
        return out;
    }

    void loadOutputs() {
        String want = output.getSelectedItem() != null ? (String) output.getSelectedItem() : PREFS.get("output", "");
        outputs = findOutputs();
        ActionListenerPause pause = new ActionListenerPause(output);
        output.removeAllItems();
        for (MidiDevice.Info i : outputs) output.addItem(shortName(i));
        int at = -1;
        for (int n = 0; n < outputs.size(); n++) {
            if (shortName(outputs.get(n)).equals(want)) at = n;
        }
        if (at < 0) {  // the IAC bus is the usual way into Ableton
            for (int n = 0; n < outputs.size(); n++) {
                if (at < 0 && shortName(outputs.get(n)).contains("IAC")) at = n;
            }
        }
        if (at >= 0) output.setSelectedIndex(at);
        pause.resume();
        openOutput();
    }

    void openOutput() {
        closeOutput();
        int i = output.getSelectedIndex();
        if (i < 0 || i >= outputs.size()) return;
        try {
            openDevice = MidiSystem.getMidiDevice(outputs.get(i));
            openDevice.open();
            receiver = openDevice.getReceiver();
            lastSentKey = null;  // a new output gets the current key right away
        } catch (Exception e) {
            closeOutput();
            sent.setText("Couldn't open " + output.getSelectedItem() + ": " + e.getMessage());
        }
    }

    void closeOutput() {
        if (receiver != null) receiver.close();
        if (openDevice != null && openDevice.isOpen()) openDevice.close();
        receiver = null;
        openDevice = null;
    }

    boolean sendCc(int cc, int value) {
        if (receiver == null && output.getSelectedIndex() >= 0) openOutput();  // the port came back (cable, Ableton restart)
        if (receiver == null) {
            sent.setText("Choose a MIDI output first (for Ableton: IAC Driver Bus 1)");
            return false;
        }
        try {
            receiver.send(new ShortMessage(ShortMessage.CONTROL_CHANGE, num(channel) - 1, cc, value), -1);
            return true;
        } catch (Exception e) {
            closeOutput();  // reopened on the next try
            sent.setText("Sending failed (trying again): " + e.getMessage());
            return false;
        }
    }

    int keyValueFor(Keys.Key k) {
        return Keys.keyValue(k, keyMode.getSelectedIndex() == 1, num(keySteps), firstNote.getSelectedIndex());
    }

    void sendKey(Keys.Key k) {
        int kv = keyValueFor(k);
        int sv = k.minor() ? num(minorValue) : num(majorValue);
        if (sendCc(num(keyCc), kv) && sendCc(num(scaleCc), sv)) {
            lastSentKey = k;
            sent.setText(String.format("Sent %s: CC %d = %d, CC %d = %d, channel %d · %s", k.name(), num(keyCc), kv,
                    num(scaleCc), sv, num(channel), LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))));
        }
    }

    void learn(boolean key) {
        Keys.Key k = lastSentKey != null ? lastSentKey : new Keys.Key(0, false);
        int cc = key ? num(keyCc) : num(scaleCc);
        int v = key ? keyValueFor(k) : (k.minor() ? num(minorValue) : num(majorValue));
        if (sendCc(cc, v)) sent.setText("Sent only CC " + cc + " = " + v + " (for MIDI learn)");
    }

    // ---------- the CDJs ----------

    void startNetwork() {
        Thread t = new Thread(() -> {
            while (true) {  // keeps trying, so a cable or Wi-Fi change during a set doesn't need a restart
                try {
                    DeviceFinder finder = DeviceFinder.getInstance();
                    if (!finder.isRunning()) finder.start();
                    VirtualCdj v = VirtualCdj.getInstance();
                    if (!v.isRunning() && !finder.getCurrentDevices().isEmpty()) v.start();
                    if (v.isRunning()) {
                        if (!MetadataFinder.getInstance().isRunning()) MetadataFinder.getInstance().start();
                        if (!CrateDigger.getInstance().isRunning()) CrateDigger.getInstance().start();
                    }
                    networkProblem = null;
                } catch (Exception e) {
                    networkProblem = "Problem talking to the CDJs (trying again): " + e.getMessage();
                }
                try {
                    Thread.sleep(2000);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "network");
        t.setDaemon(true);
        t.start();
    }

    /** Which player to read: the tempo master, or the chosen player. 0 = none. */
    int watchedPlayer() {
        int f = follow.getSelectedIndex();
        if (f > 0) return f;
        DeviceUpdate m = VirtualCdj.getInstance().isRunning() ? VirtualCdj.getInstance().getTempoMaster() : null;
        return m instanceof CdjStatus ? m.getDeviceNumber() : 0;
    }

    void tick() {
        String settings = keyCc.getValue() + "/" + scaleCc.getValue() + "/" + channel.getValue() + "/" + keyMode.getSelectedIndex()
                + "/" + keySteps.getValue() + "/" + firstNote.getSelectedIndex() + "/" + majorValue.getValue() + "/" + minorValue.getValue();
        if (!settings.equals(lastSentSettings)) {  // new numbers: send the current key again with them
            lastSentSettings = settings;
            lastSentKey = null;
        }
        int players = DeviceFinder.getInstance().isRunning() ? DeviceFinder.getInstance().getCurrentDevices().size() : 0;
        boolean online = VirtualCdj.getInstance().isRunning();
        status.setText(networkProblem != null ? networkProblem
                : !online ? (players == 0 ? "Looking for CDJs on the network…" : "Connecting to the CDJs…")
                : players + (players == 1 ? " device" : " devices") + " on the network");
        if (!online) return;
        int p = watchedPlayer();
        TrackMetadata md = p > 0 && MetadataFinder.getInstance().isRunning() ? MetadataFinder.getInstance().getLatestMetadataFor(p) : null;
        String who = p > 0 ? "Player " + p + (follow.getSelectedIndex() == 0 ? " (master)" : "") : "No master player";
        if (md == null) {
            lastSentKey = null;  // the next key is sent even when it equals the one before
            bigKey.setText("–");
            keyName.setText(p > 0 ? "No track info yet" : "Waiting for a master player");
            track.setText(who);
            return;
        }
        String label = md.getKey() != null ? md.getKey().label : "";
        Keys.Key k = Keys.parse(label);
        String title = md.getTitle() != null ? md.getTitle() : "";
        String artist = md.getArtist() != null ? md.getArtist().label : "";
        track.setText(who + " · " + title + (artist.isEmpty() ? "" : " — " + artist));
        if (k == null) {
            lastSentKey = null;
            bigKey.setText("?");
            keyName.setText(label.isEmpty() ? "This track has no key (analyse it in rekordbox)" : "Unknown key: " + label);
            return;
        }
        bigKey.setText(k.camelot());
        keyName.setText(k.name());
        if (!k.equals(lastSentKey)) sendKey(k);
    }

    /** Stops a combo box's listeners from firing while we refill it. */
    static final class ActionListenerPause {
        final JComboBox<?> box;
        final java.awt.event.ActionListener[] listeners;

        ActionListenerPause(JComboBox<?> box) {
            this.box = box;
            this.listeners = box.getActionListeners();
            for (var l : listeners) box.removeActionListener(l);
        }

        void resume() {
            for (var l : listeners) box.addActionListener(l);
        }
    }
}
