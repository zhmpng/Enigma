import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;

final class Machine {
    static final String ABC = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    static final String KD_PAIRS = "AK BO CT DV EP FN GL HM IJ QW RY SX UZ";
    enum Model {
        KD("Enigma KD"), M4("Enigma M4");
        private final String label;
        Model(String label) { this.label = label; }
        public String toString() { return label; }
    }

    private record Wheel(String forward, String notches) {
        int pass(int contact, int offset, boolean reverse) {
            int pin = Math.floorMod(contact + offset, 26);
            int wire = reverse ? forward.indexOf(ABC.charAt(pin)) : forward.charAt(pin) - 'A';
            return Math.floorMod(wire - offset, 26);
        }
    }

    private static Wheel kd(String wiring) { return new Wheel(wiring, "AEHLNQSUY"); }
    // British recovered wiring, Catalog of Enigma Cipher Machine Wirings, p. 157.
    private static final Map<String, Wheel> KD = Map.of(
        "I", kd("QHZSXNGYVMFKTLPUIAODJWERCB"),
        "II", kd("ICGZKWVEPDBQXJOFTANMSUYHLR"),
        "III", kd("RYUGFQNWKPEVHSMLJABOTDIXCZ"),
        "IV", kd("QDULKIXOFSCTYJPEBMWGNAVRHZ"),
        "V", kd("CVFNTQDMUBGLIWHXOSKJAZREPY"),
        "VI", kd("VCANIWOUPJHFSZTEQKDLRYMGXB"));
    private static final Map<String, Wheel> M4 = Map.of(
        "Beta", new Wheel("LEYJVCNIXWPBQMDRTAKZGFUHOS", ""),
        "Gamma", new Wheel("FSOKANUERHMBTIYCWLQPZXVGJD", ""),
        "I", new Wheel("EKMFLGDQVZNTOWYHXUSPAIBRCJ", "Q"),
        "II", new Wheel("AJDKSIRUXBLHWTMCQGZNPYFVOE", "E"),
        "III", new Wheel("BDFHJLCPRTXVZNYEIWGAKMUSQO", "V"),
        "IV", new Wheel("ESOVPZJAYQUIRHXLNFTGKDCMWB", "J"),
        "V", new Wheel("VZBRGITYUPSDNHLXAWMJQOFECK", "Z"),
        "VI", new Wheel("JPGVOUMFYQBENHZRDKASXLICTW", "ZM"),
        "VII", new Wheel("NZJHGRCXMYSWBOUFAIVLPEKQDT", "ZM"),
        "VIII", new Wheel("FKQHTLXOCBJSPDZRAMEWNIUYGV", "ZM"));
    private static final Map<String, String> THIN = Map.of(
        "B", "ENKQAUYWJICOPBLMDXZVFTHRGS", "C", "RDOBJNTKVEHMLFCWZAXGYIPSUQ");

    record Result(String text, String windows) {}
    private final String entry, reflector, plugs;
    private final Wheel[] wheels;
    private final int[] rings, start;

    Machine(Model model, String[] order, String ringLetters, String windowLetters,
            String reflectorKey, String plugPairs) {
        boolean naval = model == Model.M4;
        int count = naval ? 4 : 3;
        require(order.length == count && new HashSet<>(Arrays.asList(order)).size() == count,
                "Каждый ротор можно установить только один раз.");
        wheels = new Wheel[count];
        for (int i = 0; i < count; i++) {
            wheels[i] = (naval ? M4 : KD).get(order[i]);
            require(wheels[i] != null && (wheels[i].notches.isEmpty() == (naval && i == 0)),
                    "Проверьте набор и порядок роторов.");
        }
        rings = positions(ringLetters, count, "Кольца");
        start = positions(windowLetters, count, "Стартовые окна");
        entry = naval ? ABC : "QWERTZUIOASDFGHJKPYXCVBNML";
        reflector = naval ? THIN.get(reflectorKey) : pairs(reflectorKey, true);
        require(reflector != null, "Выберите тонкий рефлектор B или C.");
        require(naval || plugPairs.isBlank(), "У KD нет коммутационной панели.");
        plugs = naval ? pairs(plugPairs, false) : ABC;
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new IllegalArgumentException(message);
    }

    private static int[] positions(String letters, int count, String field) {
        require(letters.matches("[a-zA-Z]{" + count + "}"),
                field + " — введите " + count + " буквы A–Z слева направо.");
        return letters.toUpperCase(Locale.ROOT).chars().map(c -> c - 'A').toArray();
    }

    private static String pairs(String value, boolean full) {
        String compact = value.replaceAll("(?U)\\s+", "");
        require(compact.matches("(?:[A-Za-z]{2})*"), "Введите пары латинских букв, например AB CD.");
        String key = compact.toUpperCase(Locale.ROOT);
        char[] result = ABC.toCharArray();
        for (int i = 0; i < key.length(); i += 2) {
            char a = key.charAt(i), b = key.charAt(i + 1);
            require(a != b && result[a - 'A'] == a && result[b - 'A'] == b,
                    "Каждая буква может входить только в одну пару разных контактов.");
            result[a - 'A'] = b;
            result[b - 'A'] = a;
        }
        require(!full || (key.length() == 26 && result[1] == 'O'),
                "Для UKW-D задайте 13 пар в британской нотации, включая фиксированную BO.");
        return new String(result);
    }

    Result process(String message) {
        int[] windows = start.clone();
        StringBuilder output = new StringBuilder();
        for (int i = 0; i < message.length(); i++) {
            char c = message.charAt(i);
            if (Character.isWhitespace(c) || Character.isSpaceChar(c)) continue;
            if (c >= 'a' && c <= 'z') c -= 'a' - 'A';
            require(c >= 'A' && c <= 'Z', "Машина принимает только буквы A–Z. Пробелы и переносы допустимы.");
            step(windows);
            int contact = entry.indexOf(plugs.charAt(c - 'A'));
            for (int j = wheels.length - 1; j >= 0; j--)
                contact = wheels[j].pass(contact, windows[j] - rings[j], false);
            contact = reflector.charAt(contact) - 'A';
            for (int j = 0; j < wheels.length; j++)
                contact = wheels[j].pass(contact, windows[j] - rings[j], true);
            output.append(plugs.charAt(entry.charAt(contact) - 'A'));
        }
        StringBuilder end = new StringBuilder();
        for (int window : windows) end.append(ABC.charAt(window));
        return new Result(output.toString(), end.toString());
    }

    private void step(int[] windows) {
        int fast = wheels.length - 1, middle = fast - 1;
        boolean middleNotch = atNotch(middle, windows);
        boolean fastNotch = atNotch(fast, windows);
        if (middleNotch) advance(middle - 1, windows);
        if (middleNotch || fastNotch) advance(middle, windows);
        advance(fast, windows);
    }

    private boolean atNotch(int i, int[] windows) {
        return wheels[i].notches.indexOf(ABC.charAt(windows[i])) >= 0;
    }

    private static void advance(int i, int[] windows) {
        windows[i] = (windows[i] + 1) % 26;
    }
}
