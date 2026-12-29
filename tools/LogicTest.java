import com.nightclock.app.ChargeLogic;
import com.nightclock.app.Hls;

import java.io.File;
import java.io.FileWriter;
import java.util.Random;

/** Desktop-JVM checks for the pure-Java helpers (HLS colour conversion and charging-control logic/scripts). */
public class LogicTest {
    private static int failures = 0;

    public static void main(String[] args) throws Exception {
        testHls();
        testChargeLogic();
        if (args.length > 0 && args[0].equals("--scripts")) {
            testScripts();
        }
        if (failures > 0) {
            System.out.println("FAILURES: " + failures);
            System.exit(1);
        }
        System.out.println("ALL TESTS PASSED");
    }

    private static void check(boolean cond, String msg) {
        if (!cond) {
            failures++;
            System.out.println("FAIL: " + msg);
        }
    }

    private static void testHls() {
        check(Hls.toColor(0, 100, 50) == 0xFFFF0000, "red");
        check(Hls.toColor(120, 100, 50) == 0xFF00FF00, "green");
        check(Hls.toColor(240, 100, 50) == 0xFF0000FF, "blue");
        check(Hls.toColor(0, 0, 100) == 0xFFFFFFFF, "white");
        check(Hls.toColor(200, 100, 0) == 0xFF000000, "black");
        check(Hls.toColor(0, 0, 50) == 0xFF808080, "grey50");
        check(Hls.toColor(360, 100, 50) == 0xFFFF0000, "hue wrap 360");
        check(Hls.toColor(-120, 100, 50) == 0xFF0000FF, "hue wrap negative");

        float[] hls = Hls.fromColor(0xFFFFB300);
        check(Math.round(hls[0]) == 42 && Math.round(hls[1]) == 100 && Math.round(hls[2]) == 50,
                "FFB300 -> " + hls[0] + "," + hls[1] + "," + hls[2]);
        hls = Hls.fromColor(0xFFFFFFFF);
        check(Math.round(hls[1]) == 0 && Math.round(hls[2]) == 100, "white hls");
        hls = Hls.fromColor(0xFF000000);
        check(Math.round(hls[1]) == 0 && Math.round(hls[2]) == 0, "black hls");
        hls = Hls.fromColor(0xFF808080);
        check(Math.round(hls[1]) == 0 && Math.round(hls[2]) == 50, "grey hls");

        int[] presets = {0xFFFFFFFF, 0xFFFFE7BA, 0xFFFFB300, 0xFFFF7043, 0xFFFF3B30, 0xFFFF5C9A,
                0xFFB388FF, 0xFF5B8DEF, 0xFF40C4FF, 0xFF00E5C7, 0xFF69F0AE, 0xFFC6FF6B};
        for (int c : presets) {
            int[] t = tenths(c);
            int back = Hls.toColor(t[0] / 10f, t[1] / 10f, t[2] / 10f);
            int diff = maxChannelDiff(c, back);
            System.out.println(String.format("preset #%06X -> H%.1f S%.1f L%.1f -> #%06X (max diff %d)",
                    c & 0xFFFFFF, t[0] / 10f, t[1] / 10f, t[2] / 10f, back & 0xFFFFFF, diff));
            check(diff <= 1, "preset roundtrip diff " + diff);
        }

        Random rnd = new Random(42);
        int worst = 0;
        double sum = 0;
        int n = 100000;
        for (int i = 0; i < n; i++) {
            int c = 0xFF000000 | rnd.nextInt(0x1000000);
            int[] t = tenths(c);
            int back = Hls.toColor(t[0] / 10f, t[1] / 10f, t[2] / 10f);
            int d = maxChannelDiff(c, back);
            worst = Math.max(worst, d);
            sum += d;
        }
        System.out.println(String.format("random roundtrip (0.1%% slider steps): n=%d worst channel diff=%d avg=%.3f", n, worst, sum / n));
        check(worst <= 2, "random roundtrip worst " + worst);
    }

    /** Simulates the slider quantisation: H in 0.1 deg steps (0..3600), S/L in 0.1 % steps (0..1000). */
    private static int[] tenths(int color) {
        float[] hls = Hls.fromColor(color);
        int h = Math.round(hls[0] * 10f) % 3600;
        int s = Math.round(hls[1] * 10f);
        int l = Math.round(hls[2] * 10f);
        return new int[]{h, Math.max(0, Math.min(1000, s)), Math.max(0, Math.min(1000, l))};
    }

    private static int maxChannelDiff(int a, int b) {
        int dr = Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF));
        int dg = Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF));
        int db = Math.abs((a & 0xFF) - (b & 0xFF));
        return Math.max(dr, Math.max(dg, db));
    }

    private static void testChargeLogic() {
        String out = "UID=0\nHAS charging_enabled 1\nWOK charging_enabled\nDONE";
        ChargeLogic.Probe p = ChargeLogic.parseProbe(out);
        check(p.root && p.isReady() && p.strategy == ChargeLogic.STRAT_BOOL && p.node.equals("charging_enabled")
                && !p.inverted && p.chargingOn, "normal bool probe: " + p);

        out = "UID=0\nHAS input_suspend 1\nWOK input_suspend\nDONE";
        p = ChargeLogic.parseProbe(out);
        check(p.isReady() && p.strategy == ChargeLogic.STRAT_BOOL && p.inverted && !p.chargingOn, "inverted probe off: " + p);

        out = "UID=0\nHAS input_suspend 0\nWOK input_suspend\nDONE";
        p = ChargeLogic.parseProbe(out);
        check(p.inverted && p.chargingOn, "inverted probe on: " + p);

        out = "UID=0\nHAS charge_control_start_threshold 0\nWOK charge_control_start_threshold\n"
                + "HAS charge_control_end_threshold 100\nWOK charge_control_end_threshold\n"
                + "HAS charging_enabled 1\nWOK charging_enabled\nDONE";
        p = ChargeLogic.parseProbe(out);
        check(p.strategy == ChargeLogic.STRAT_THRESHOLDS, "thresholds preferred: " + p);

        out = "UID=0\nHAS charge_control_end_threshold 100\nWOK charge_control_end_threshold\nDONE";
        p = ChargeLogic.parseProbe(out);
        check(!p.isReady() && p.root && p.dirExists, "single threshold alone not enough: " + p);

        out = "UID=2000\nHAS charging_enabled 1\nWOK charging_enabled\nDONE";
        p = ChargeLogic.parseProbe(out);
        check(!p.isReady() && !p.root, "non-root: " + p);

        out = "UID=0\nHAS charging_enabled 1\nWNO charging_enabled\nDONE";
        p = ChargeLogic.parseProbe(out);
        check(!p.isReady() && p.root && p.dirExists, "read-only node: " + p);

        out = "su: not found\n";
        p = ChargeLogic.parseProbe(out);
        check(!p.isReady(), "garbage output: " + p);

        int S = ChargeLogic.STRAT_BOOL;
        check(ChargeLogic.decisionForLevel(85, S, true) == 0, "85 on -> stop");
        check(ChargeLogic.decisionForLevel(80, S, true) == 0, "80 on -> stop");
        check(ChargeLogic.decisionForLevel(79, S, true) == -1, "79 on -> keep");
        check(ChargeLogic.decisionForLevel(50, S, false) == -1, "50 off -> keep off");
        check(ChargeLogic.decisionForLevel(50, S, true) == -1, "50 on -> keep on");
        check(ChargeLogic.decisionForLevel(21, S, false) == -1, "21 off -> keep off");
        check(ChargeLogic.decisionForLevel(20, S, false) == 1, "20 off -> resume");
        check(ChargeLogic.decisionForLevel(19, S, false) == 1, "19 off -> resume");
        check(ChargeLogic.decisionForLevel(20, S, true) == -1, "20 on -> keep");
        check(ChargeLogic.decisionForLevel(90, S, false) == -1, "90 off -> already stopped");
        check(ChargeLogic.decisionForLevel(90, ChargeLogic.STRAT_THRESHOLDS, true) == -1, "threshold strategy -> app no-op");

        check(ChargeLogic.boolWriteScript("/x", "charging_enabled", false, false).equals("echo 0 > \"/x/charging_enabled\" && cat \"/x/charging_enabled\""), "bool write normal");
        check(ChargeLogic.boolWriteScript("/x", "input_suspend", false, true).startsWith("echo 1 > "), "bool write inverted stop = 1");
        check(ChargeLogic.boolWriteScript("/x", "input_suspend", true, true).startsWith("echo 0 > "), "bool write inverted on = 0");
        check(ChargeLogic.thresholdScript("/x", true).contains("echo 80 > \"/x/charge_control_end_threshold\" && echo 20 > \"/x/charge_control_start_threshold\""), "threshold enable script");
        check(ChargeLogic.thresholdScript("/x", false).contains("echo 100 > \"/x/charge_control_end_threshold\" && echo 0 > \"/x/charge_control_start_threshold\""), "threshold disable script");
    }

    // ---------------------------------------------------------------------
    // Runs the generated shell scripts against fake sysfs directories through `sh`.
    // (Requires a POSIX sh on PATH, e.g. Git Bash on Windows.)
    // ---------------------------------------------------------------------
    private static void testScripts() throws Exception {
        File base = new File(System.getProperty("java.io.tmpdir"), "clock_fake_sysfs_" + System.nanoTime());
        check(base.mkdirs(), "mkdir " + base);

        // 1) normal boolean node "charging_enabled" currently 1
        File d1 = new File(base, "bool_normal");
        d1.mkdirs();
        write(d1, "charging_enabled", "1");
        String probe = sh(ChargeLogic.probeScript(path(d1)));
        ChargeLogic.Probe p = ChargeLogic.parseProbe(probe.replaceFirst("UID=\\d+", "UID=0"));
        check(p.isReady() && p.strategy == ChargeLogic.STRAT_BOOL && p.node.equals("charging_enabled") && p.chargingOn,
                "script probe normal: " + p + " raw=[" + probe + "]");
        check(read(d1, "charging_enabled").equals("1"), "probe must not change value");
        String w = sh(ChargeLogic.boolWriteScript(path(d1), "charging_enabled", false, false));
        check(read(d1, "charging_enabled").equals("0"), "stop writes 0, got " + read(d1, "charging_enabled") + " out=" + w);
        sh(ChargeLogic.boolWriteScript(path(d1), "charging_enabled", true, false));
        check(read(d1, "charging_enabled").equals("1"), "enable writes 1");

        // 2) inverted boolean node "input_suspend" currently 0 (charging)
        File d2 = new File(base, "bool_inverted");
        d2.mkdirs();
        write(d2, "input_suspend", "0");
        probe = sh(ChargeLogic.probeScript(path(d2)));
        p = ChargeLogic.parseProbe(probe.replaceFirst("UID=\\d+", "UID=0"));
        check(p.isReady() && p.inverted && p.chargingOn, "script probe inverted: " + p + " raw=[" + probe + "]");
        sh(ChargeLogic.boolWriteScript(path(d2), "input_suspend", false, true));
        check(read(d2, "input_suspend").equals("1"), "inverted stop writes 1");
        probe = sh(ChargeLogic.probeScript(path(d2)));
        p = ChargeLogic.parseProbe(probe.replaceFirst("UID=\\d+", "UID=0"));
        check(p.isReady() && p.inverted && !p.chargingOn, "probe sees suspended input: " + p);

        // 3) kernel threshold pair
        File d3 = new File(base, "thresholds");
        d3.mkdirs();
        write(d3, "charge_control_start_threshold", "0");
        write(d3, "charge_control_end_threshold", "100");
        write(d3, "charging_enabled", "1");
        probe = sh(ChargeLogic.probeScript(path(d3)));
        p = ChargeLogic.parseProbe(probe.replaceFirst("UID=\\d+", "UID=0"));
        check(p.isReady() && p.strategy == ChargeLogic.STRAT_THRESHOLDS, "script probe thresholds: " + p + " raw=[" + probe + "]");
        sh(ChargeLogic.thresholdScript(path(d3), true));
        check(read(d3, "charge_control_start_threshold").equals("20") && read(d3, "charge_control_end_threshold").equals("80"),
                "threshold enable values");
        sh(ChargeLogic.thresholdScript(path(d3), false));
        check(read(d3, "charge_control_start_threshold").equals("0") && read(d3, "charge_control_end_threshold").equals("100"),
                "threshold restore values");

        System.out.println("script tests: OK");
    }

    private static String path(File dir) {
        return dir.getAbsolutePath().replace('\\', '/');
    }

    private static void write(File dir, String name, String content) throws Exception {
        FileWriter fw = new FileWriter(new File(dir, name));
        fw.write(content);
        fw.close();
    }

    private static String read(File dir, String name) throws Exception {
        java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(new File(dir, name)));
        String line = br.readLine();
        br.close();
        return line == null ? "" : line.trim();
    }

    private static int scriptCounter = 0;

    private static String sh(String script) throws Exception {
        // Write the script to a file and run `sh <file>`: passing quoted scripts via -c from Java is unreliable on Windows/MSYS.
        File f = new File(System.getProperty("java.io.tmpdir"), "clock_test_" + (scriptCounter++) + ".sh");
        FileWriter fw = new FileWriter(f);
        fw.write("#!/bin/sh\n" + script + "\n");
        fw.close();
        Process p = new ProcessBuilder("sh", f.getAbsolutePath().replace('\\', '/')).redirectErrorStream(true).start();
        java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line).append('\n');
        p.waitFor();
        f.delete();
        return sb.toString();
    }
}
