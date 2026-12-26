import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The address only lives in this process. The caller supplies a kernel HID instance. */
final class KeyboardTarget {
    static final String NAME = "OPPO Pad 3 Pro Keyboard";
    private static final Pattern ID = Pattern.compile(
            "(?i)I: Bus=0005 Vendor=22d9 Product=3869 Version=[0-9a-f]{4}");
    private static final Pattern PATH = Pattern.compile(
            "(?i)/devices/virtual/misc/uhid/(0005:22d9:3869\\.[0-9a-f]{4,8})/input/input[0-9]+");
    private static final Pattern ADDRESS = Pattern.compile("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}");
    private static final Pattern DETACH = Pattern.compile(
            "^\\[\\s*([0-9]+)\\.[0-9]+\\]\\s+POGO_KB:send uevent:pogopin_status=0 "
            + "mac_addr=([0-9a-fA-F]{12}) keyboard_ble_name=" + Pattern.quote(NAME) + "\\s*$");

    // Kernel log timestamps and SystemClock.uptimeMillis both exclude deep sleep.
    static String recentDetach(String line, long uptimeSeconds) {
        if (line == null) return null;
        Matcher event = DETACH.matcher(line);
        if (!event.matches() || event.group(1).length() > 12) return null;
        long age = uptimeSeconds - Long.parseLong(event.group(1));
        if (age < 0 || age > 120) return null;
        String hex = event.group(2).toUpperCase(Locale.ROOT);
        if (hex.matches("0{12}|F{12}")) return null;
        return hex.replaceAll("..(?!$)", "$0:");
    }

    final String session;
    final String address;

    private KeyboardTarget(String session, String address) {
        this.session = session;
        this.address = address;
    }

    private static String field(String block, String key) {
        for (String line : block.split("\n")) {
            if (line.startsWith(key)) return line.substring(key.length()).trim();
        }
        return "";
    }

    private static BigInteger bits(String block, String key) {
        BigInteger value = BigInteger.ZERO;
        for (String word : field(block, key).split(" +")) {
            if (!word.matches("[0-9a-fA-F]{1,16}")) return BigInteger.ZERO;
            value = value.shiftLeft(64).or(new BigInteger(word, 16));
        }
        return value;
    }

    static KeyboardTarget select(String inputs, String expected) {
        if (inputs.contains("N: Name=\"pogo_touchpad\"") ||
                inputs.contains("I: Bus=0019 Vendor=22d9 Product=3869")) return null;
        KeyboardTarget selected = null;
        for (String block : inputs.split("\n\\s*\n")) {
            if (!ID.matcher(block.split("\n", 2)[0]).matches()
                    || !field(block, "N: Name=").equals("\"" + NAME + " Touchpad\"")) continue;
            Matcher path = PATH.matcher(field(block, "S: Sysfs="));
            String address = field(block, "U: Uniq=").toUpperCase(Locale.ROOT);
            BigInteger axes = bits(block, "B: ABS=");
            BigInteger keys = bits(block, "B: KEY=");
            if (selected != null || !path.matches() || !ADDRESS.matcher(address).matches()
                    || address.replace(":", "").matches("0{12}|F{12}")
                    || !bits(block, "B: PROP=").testBit(0)
                    || !axes.testBit(47) || !axes.testBit(53) || !axes.testBit(54) || !axes.testBit(57)
                    || !keys.testBit(330) || !keys.testBit(325)
                    || !field(block, "H: Handlers=").matches(".*\\bevent[0-9]+\\b.*")) return null;
            selected = new KeyboardTarget(path.group(1), address);
        }
        return selected != null && selected.session.equals(expected) ? selected : null;
    }

    static KeyboardTarget current(String expected) throws IOException {
        KeyboardTarget target = select(Files.readString(Path.of("/proc/bus/input/devices")), expected);
        if (target == null) return null;
        String parent = Files.readString(Path.of("/sys/bus/hid/devices", target.session, "uevent"));
        if (!field(parent, "HID_ID=").equalsIgnoreCase("0005:000022D9:00003869")
                || !field(parent, "DRIVER=").equals("hid-multitouch")
                || !field(parent, "HID_NAME=").equals(NAME)
                || !field(parent, "HID_UNIQ=").equalsIgnoreCase(target.address)) return null;
        return target;
    }
}
