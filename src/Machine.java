import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;

final class Machine {
    static final String ABC = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    static final String KD_PAIRS = "AK BO CT DV EP FN GL HM IJ QW RY SX UZ";
    static final String RUS = "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ␣";
    enum Model {
        KD("KD"), M4("M4"), M4_RU("M4-РУ");
        private final String label;
        Model(String label) { this.label = label; }
        String alphabet() { return this==M4_RU ? RUS : ABC; }
        boolean fourRotors() { return this!=KD; }
        char rotate(char c,int delta) {
            String abc=alphabet();
            return abc.charAt(Math.floorMod(abc.indexOf(c)+delta,abc.length()));
        }
        String[] keyboard() {
            return this==M4_RU ? new String[]{"ЙЦУКЕНГШЩЗХЪ","ФЫВАПРОЛДЖЭЁ","ЯЧСМИТЬБЮ␣"}
                                : new String[]{"QWERTZUIO","ASDFGHJK","PYXCVBNML"};
        }
        public String toString() { return label; }
    }

    private record Wheel(String forward, String notches) {
        int pass(String alphabet, int contact, int offset, boolean reverse) {
            int pin = Math.floorMod(contact + offset, alphabet.length());
            int wire = reverse ? forward.indexOf(alphabet.charAt(pin)) : alphabet.indexOf(forward.charAt(pin));
            return Math.floorMod(wire - offset, alphabet.length());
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

    // Fixed wirings of the original 34-contact Russian adaptation, revision 1.
    private static final Map<String, Wheel> RU_WHEELS = Map.of(
        "Beta", new Wheel("СЧЕКДЯЬХУМИЖЛЦЪРЭТШЫФЩПОАЗЮЁВ␣НЙБГ", ""),
        "Gamma", new Wheel("АНРКЭДЗМПЙЧЬЮЁЩС␣ЫИГШЛЦЯВУТФХОЕБЪЖ", ""),
        "I", new Wheel("ХРЦМУЬПБЮНЁЪТСЫВОШЯЭИЩКЛДЗЖ␣ФГЙЧАЕ", "Р"),
        "II", new Wheel("ШЫТОГЁЬБЕЯСВКЪФЖРЩЧУЗАЭЙЛЦИП␣НЮМХД", "Е"),
        "III", new Wheel("ЩФВИЕПЁЯКЙЖОРЛАГЮУБШ␣ЦТЪЬЗНМДЧХЫСЭ", "Ц"),
        "IV", new Wheel("ЖЕРЦЧГЮМФЁЗХИСЯЩЙШЬДБОАТУЪПВЛК␣ЫЭН", "И"),
        "V", new Wheel("ПЗУЦЭКНДОТЩЙЮЬФ␣ГРАМСИЪЁЛЧЖШЯВЫХБЕ", "Я"),
        "VI", new Wheel("ИРЁЮПЫЗЬСТМОДФЦЕНЛЩЙШВГКЭЖХ␣ЯБЪАУЧ", "ОЯ"),
        "VII", new Wheel("␣ЯСЭАБМТЩОЪЛРШВЦКЕНФЧИГДЁПЫЮУХЬЗЖЙ", "ОЯ"),
        "VIII", new Wheel("␣ФЯЦМПТШВГУКЗЙЧЕЮЖАЭЩЁБЫСДЪОНЛРХЬИ", "ОЯ"));
    private static final Map<String,String> RU_REFLECTORS = Map.of(
        "B", "ЦЮСДГУЛЙНТЖПЁШЗРКОВИЕЭЯАЪМ␣ЧЬЫФБХЩ", "C", "ИУЖХМЗЩВЕА␣ОЭДЧКЬЫЮШБЪГЯНТЁФРПЛСЦЙ");

    record Result(String text, String windows) {}
    private final Model model;
    final String alphabet;
    private final String entry, reflector, plugs;
    private final Wheel[] wheels;
    private final int[] rings, start;

    Machine(Model model, String[] order, String ringLetters, String windowLetters,
            String reflectorKey, String plugPairs) {
        this.model = model;
        alphabet = model.alphabet();
        boolean naval = model.fourRotors();
        var wheelSet = switch(model) {case KD -> KD; case M4 -> M4; case M4_RU -> RU_WHEELS;};
        int count = naval ? 4 : 3;
        require(order.length == count && new HashSet<>(Arrays.asList(order)).size() == count,
                "Каждый ротор можно установить только один раз.");
        wheels = new Wheel[count];
        for (int i = 0; i < count; i++) {
            wheels[i] = wheelSet.get(order[i]);
            require(wheels[i] != null && (wheels[i].notches.isEmpty() == (naval && i == 0)),
                    "Проверьте набор и порядок роторов.");
        }
        rings = positions(ringLetters, count, "Кольца");
        start = positions(windowLetters, count, "Стартовые окна");
        entry = naval ? alphabet : "QWERTZUIOASDFGHJKPYXCVBNML";
        reflector = naval ? (model==Model.M4_RU ? RU_REFLECTORS : THIN).get(reflectorKey) : pairs(reflectorKey, true);
        require(reflector != null, "Выберите тонкий рефлектор B или C.");
        require(naval || plugPairs.isBlank(), "У KD нет коммутационной панели.");
        plugs = naval ? pairs(plugPairs, false) : alphabet;
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new IllegalArgumentException(message);
    }

    private int[] positions(String letters, int count, String field) {
        int[] values = letters.toUpperCase(Locale.ROOT).chars().map(alphabet::indexOf).toArray();
        require(values.length==count && Arrays.stream(values).allMatch(pos -> pos>=0),
                field + " — введите " + count + " знака слева направо: " + alphabet);
        return values;
    }

    private String pairs(String value, boolean full) {
        String key = value.replaceAll("(?U)\\s+", "").toUpperCase(Locale.ROOT);
        require(key.length()%2==0 && key.chars().allMatch(c -> alphabet.indexOf(c)>=0),
                "Введите пары контактов из алфавита модели: " + alphabet);
        char[] result = alphabet.toCharArray();
        for (int i = 0; i < key.length(); i += 2) {
            char a = key.charAt(i), b = key.charAt(i + 1);
            require(a != b && result[alphabet.indexOf(a)] == a && result[alphabet.indexOf(b)] == b,
                    "Каждая буква может входить только в одну пару разных контактов.");
            result[alphabet.indexOf(a)] = b;
            result[alphabet.indexOf(b)] = a;
        }
        require(!full || (key.length() == 26 && result[1] == 'O'),
                "Для UKW-D задайте 13 пар в британской нотации, включая фиксированную BO.");
        return new String(result);
    }

    Result process(String message) {
        int[] windows = start.clone();
        StringBuilder output = new StringBuilder();
        String text = normalize(message);
        for (int i=0;i<text.length();i++) output.append(press(text.charAt(i),windows,null));
        return new Result(forDisplay(output.toString()), letters(windows));
    }

    String normalize(String message) {
        var normalized = new StringBuilder(message.length());
        for (char raw : message.toCharArray()) {
            char c=Character.toUpperCase(raw);
            if (model==Model.M4_RU) {
                if (c==' ') c='␣';
                boolean formatting=Character.isDigit(raw) || Character.isWhitespace(raw)
                        || Character.isSpaceChar(raw) || switch (Character.getType(raw)) {
                    case Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION,
                         Character.START_PUNCTUATION, Character.END_PUNCTUATION,
                         Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION,
                         Character.OTHER_PUNCTUATION -> true;
                    default -> false;
                };
                require(alphabet.indexOf(c)>=0 || formatting,
                        "В M4-РУ используйте русские буквы, пробелы, цифры и знаки препинания.");
            } else {
                if (Character.isWhitespace(raw) || Character.isSpaceChar(raw)) continue;
                require((raw>='a' && raw<='z') || (raw>='A' && raw<='Z'), "Для ввода используйте латинские буквы A–Z.");
            }
            normalized.append(c);
        }
        return normalized.toString();
    }

    String forDisplay(String contacts) { return contacts.replace('␣',' '); }

    String letters(int[] windows) {
        StringBuilder end = new StringBuilder();
        for (int window : windows) end.append(alphabet.charAt(window));
        return end.toString();
    }

    // One physical keystroke. Both the batch API and the instrument use this path.
    char press(char c, int[] windows, java.util.List<String> trace) {
        if (alphabet.indexOf(c)<0) return c; // Punctuation in Russian text does not step the wheels.
        step(windows);
        char plugged = plugs.charAt(alphabet.indexOf(c));
        int contact = entry.indexOf(plugged);
        if (trace != null) trace.add("" + c + " → " + plugged + " → " + alphabet.charAt(contact));
        StringBuilder path = trace == null ? null : new StringBuilder();
        for (int j = wheels.length - 1; j >= 0; j--) {
            contact = wheels[j].pass(alphabet,contact, windows[j] - rings[j], false);
            if (path != null) path.append(alphabet.charAt(contact));
        }
        if (trace != null) { trace.add(path.toString()); path.setLength(0); }
        contact = alphabet.indexOf(reflector.charAt(contact));
        if (trace != null) trace.add(String.valueOf(alphabet.charAt(contact)));
        for (int j = 0; j < wheels.length; j++) {
            contact = wheels[j].pass(alphabet,contact, windows[j] - rings[j], true);
            if (path != null) path.append(alphabet.charAt(contact));
        }
        if (trace != null) trace.add(path.toString());
        char end = entry.charAt(contact);
        char out = plugs.charAt(alphabet.indexOf(end));
        if (trace != null) trace.add(end + " → " + out);
        return out;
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
        return wheels[i].notches.indexOf(alphabet.charAt(windows[i])) >= 0;
    }

    private void advance(int i, int[] windows) {
        windows[i] = (windows[i] + 1) % alphabet.length();
    }
}
