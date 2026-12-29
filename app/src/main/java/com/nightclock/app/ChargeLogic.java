package com.nightclock.app;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Pure-Java charging-control logic and root shell scripts (no Android dependencies, so it can be
 * unit-tested on a desktop JVM and against a fake sysfs directory).
 *
 * Goal: stop charging once the battery reaches 80 %, resume charging once it has drained to 20 %.
 * Two kernel interfaces are supported, both requiring root:
 *   1) charge_control_start_threshold / charge_control_end_threshold (kernel does the hysteresis itself)
 *   2) a boolean charge switch such as charging_enabled / battery_charging_enabled / input_suspend,
 *      which the app toggles at 80 % and 20 %.
 */
public final class ChargeLogic {
    public static final int STOP_LEVEL = 80;
    public static final int RESUME_LEVEL = 20;
    public static final String DEFAULT_DIR = "/sys/class/power_supply/battery";

    public static final int STRAT_NONE = 0;
    public static final int STRAT_BOOL = 1;
    public static final int STRAT_THRESHOLDS = 2;

    public static final String TH_START = "charge_control_start_threshold";
    public static final String TH_END = "charge_control_end_threshold";

    /** Boolean nodes where 1 = charging enabled, 0 = charging disabled. */
    public static final String[] BOOL_NORMAL = {
            "charging_enabled", "battery_charging_enabled", "charge_enable", "charging_enable"
    };
    /** Boolean nodes where 1 = charging disabled / input suspended, 0 = charging enabled. */
    public static final String[] BOOL_INVERTED = {
            "input_suspend", "charge_disable", "charging_disabled"
    };

    private ChargeLogic() {
    }

    public static class Probe {
        public boolean root = false;
        public boolean dirExists = false;
        public int strategy = STRAT_NONE;
        public String node = "";
        public boolean inverted = false;
        /** Current physical charging state read from the boolean node during probing. */
        public boolean chargingOn = true;

        public boolean isReady() {
            return root && strategy != STRAT_NONE;
        }

        @Override
        public String toString() {
            return "Probe{root=" + root + ", dir=" + dirExists + ", strategy=" + strategy
                    + ", node=" + node + ", inverted=" + inverted + ", chargingOn=" + chargingOn + "}";
        }
    }

    /** Shell snippet that checks root, lists candidate nodes, and tests writability by writing back the current value. */
    public static String probeScript(String dir) {
        StringBuilder names = new StringBuilder();
        names.append(TH_START).append(' ').append(TH_END);
        for (String n : BOOL_NORMAL) names.append(' ').append(n);
        for (String n : BOOL_INVERTED) names.append(' ').append(n);

        StringBuilder sb = new StringBuilder();
        sb.append("D=\"").append(dir).append("\"; ");
        sb.append("echo \"UID=$(id -u 2>/dev/null)\"; ");
        sb.append("if [ ! -d \"$D\" ]; then echo NODIR; exit 0; fi; ");
        sb.append("for n in ").append(names).append("; do ");
        sb.append("if [ -e \"$D/$n\" ]; then ");
        sb.append("v=$(cat \"$D/$n\" 2>/dev/null | tr -d ' \\n'); ");
        sb.append("echo \"HAS $n $v\"; ");
        sb.append("if [ -n \"$v\" ] && echo \"$v\" > \"$D/$n\" 2>/dev/null; then echo \"WOK $n\"; else echo \"WNO $n\"; fi; ");
        sb.append("fi; done; ");
        sb.append("echo DONE");
        return sb.toString();
    }

    /** Parses the output of {@link #probeScript(String)} and picks the best supported strategy. */
    public static Probe parseProbe(String output) {
        Probe p = new Probe();
        Set<String> writable = new HashSet<String>();
        HashMap<String, String> values = new HashMap<String, String>();
        if (output == null) return p;

        String normalized = output.replace('\r', '\n');
        for (String raw : normalized.split("\n")) {
            String line = raw.trim();
            if (line.startsWith("UID=")) {
                String v = line.substring(4).trim();
                p.root = "0".equals(v) || v.endsWith(" 0");
            } else if (line.startsWith("HAS ")) {
                String[] parts = line.split(" ", 3);
                if (parts.length >= 2) {
                    values.put(parts[1], parts.length >= 3 ? parts[2].trim() : "");
                }
            } else if (line.startsWith("WOK ")) {
                String[] parts = line.split(" ");
                if (parts.length >= 2) writable.add(parts[1]);
            }
        }
        p.dirExists = !values.isEmpty();
        if (!p.root) return p;

        if (writable.contains(TH_START) && writable.contains(TH_END)) {
            p.strategy = STRAT_THRESHOLDS;
            p.node = TH_END;
            return p;
        }
        for (String n : BOOL_NORMAL) {
            if (writable.contains(n)) {
                p.strategy = STRAT_BOOL;
                p.node = n;
                p.inverted = false;
                p.chargingOn = isChargingFlagOn(values.get(n), false);
                return p;
            }
        }
        for (String n : BOOL_INVERTED) {
            if (writable.contains(n)) {
                p.strategy = STRAT_BOOL;
                p.node = n;
                p.inverted = true;
                p.chargingOn = isChargingFlagOn(values.get(n), true);
                return p;
            }
        }
        return p;
    }

    private static boolean isChargingFlagOn(String value, boolean inverted) {
        if (value == null) return true;
        String s = value.trim().toLowerCase(Locale.US);
        boolean flagSet = s.equals("1") || s.equals("on") || s.equals("enabled") || s.equals("true") || s.equals("y");
        boolean flagClear = s.equals("0") || s.equals("off") || s.equals("disabled") || s.equals("false") || s.equals("n");
        if (!flagSet && !flagClear) return true; // unknown format: assume charging
        return inverted ? flagClear : flagSet;
    }

    /** Script that enables or disables charging through a boolean node. */
    public static String boolWriteScript(String dir, String node, boolean enable, boolean inverted) {
        int v = enable ? (inverted ? 0 : 1) : (inverted ? 1 : 0);
        return "echo " + v + " > \"" + dir + "/" + node + "\" && cat \"" + dir + "/" + node + "\"";
    }

    /** Script that installs (20 start / 80 end) or restores (0 start / 100 end) the kernel threshold pair. */
    public static String thresholdScript(String dir, boolean enable) {
        if (enable) {
            // end first, so that start <= end always holds.
            return "echo " + STOP_LEVEL + " > \"" + dir + "/" + TH_END + "\" && echo " + RESUME_LEVEL
                    + " > \"" + dir + "/" + TH_START + "\"";
        }
        return "echo 100 > \"" + dir + "/" + TH_END + "\" && echo 0 > \"" + dir + "/" + TH_START + "\"";
    }

    /**
     * Hysteresis decision for a boolean switch.
     *
     * @return -1 when nothing has to change, 0 when charging should be stopped, 1 when it should be enabled.
     */
    public static int decisionForLevel(int level, int strategy, boolean chargingOn) {
        if (strategy != STRAT_BOOL || level < 0) return -1;
        if (level >= STOP_LEVEL && chargingOn) return 0;
        if (level <= RESUME_LEVEL && !chargingOn) return 1;
        return -1;
    }
}
