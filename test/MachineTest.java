public final class MachineTest {
    static void same(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected, actual))
            throw new AssertionError("Expected " + expected + ", got " + actual);
    }

    static void rejects(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Invalid input accepted");
    }

    public static void main(String[] args) {
        // U-264, 19 November 1942. Source and daily key in README.
        var m4 = new Machine(Machine.Model.M4, new String[]{"Beta","II","IV","I"},
                "AAAV", "VJNA", "B", "AT BL DF GJ HM NW OP QY RZ VX");
        String cipher = "NCZWVUSXPNYMINHZXMQXSFWXWLKJAHSHNMCOCCAKUQPMKCSMHKSEINJUSBLKIOSXCKUBHMLLXCSJUSRRDVKOHULXWCCBGVLIYXEOAHXRHKKFVDREWEZLXOBAFGYUJQUKGRTVUKAMEURBVEKSUHHVOYHABCJWMAKLFKLMYFVNRIZRVVRTKOFDANJMOLBGFFLEOPRGTFLVRHOWOPBEKVWMUQFMPWPARMFHAGKXIIBG";
        String plain = "VONVONJLOOKSJHFFTTTEINSEINSDREIZWOYYQNNSNEUNINHALTXXBEIANGRIFFUNTERWASSERGEDRUECKTYWABOSXLETZTERGEGNERSTANDNULACHTDREINULUHRMARQUANTONJOTANEUNACHTSEYHSDREIYZWOZWONULGRADYACHTSMYSTOSSENACHXEKNSVIERMBFAELLTYNNNNNNOOOVIERYSICHTEINSNULL";
        same(plain, m4.process(cipher).text());
        same(cipher, m4.process(plain).text());

        String[] standard = {"I","II","III"};
        var kd = new Machine(Machine.Model.KD, standard, "AAA", "AAA", Machine.KD_PAIRS, "");
        // First keypress: AAA -> BBB. Q -> ETW A -> X -> K -> J,
        // UKW J -> I, then T -> U -> K -> ETW S (checked against p. 157).
        same(new Machine.Result("S", "BBB"), kd.process("Q"));
        var settings = new Machine(Machine.Model.KD, new String[]{"VI","V","IV"},
                "BZR", "ZZZ", Machine.KD_PAIRS, "");
        String alphabet = Machine.ABC.repeat(10);
        same(alphabet, settings.process(settings.process(alphabet).text()).text());
        same(settings.process("WORD"), settings.process(" wO\nrD "));
        same("", kd.process("  ").text());
        var stepping = new Machine(Machine.Model.M4, new String[]{"Gamma","I","II","III"},
                "BCDE", "AADU", "C", "");
        same("AADV", stepping.process("A").windows());
        same("AAEW", stepping.process("AA").windows());
        same("ABFX", stepping.process("AAA").windows());
        rejects(() -> kd.process("Привет"));
        rejects(() -> kd.process("HI!"));
        rejects(() -> new Machine(Machine.Model.KD, standard, "AAA", "AAA", "AB", ""));
        rejects(() -> new Machine(Machine.Model.KD, standard, "AA", "AAA", Machine.KD_PAIRS, ""));
        rejects(() -> new Machine(Machine.Model.M4, new String[]{"Beta","I","I","II"},
                "AAAA", "AAAA", "B", ""));
        rejects(() -> new Machine(Machine.Model.M4, new String[]{"Gamma","I","II","III"},
                "AAAA", "AAAA", "C", "AB AC"));
        String[] ruOrder={"Beta","I","II","III"};
        var ru=new Machine(Machine.Model.M4_RU,ruOrder,"АААА","АААА","B","ЁЯ ЪЬ АМ ВК");
        same("ЫЙШЁПВЫЬВ!",ru.process("Съешь ещё!").text());
        same("СЪЕШЬ ЕЩЁ!",ru.process("ЫЙШЁПВЫЬВ!").text());
        String all="  "+Machine.RUS.replace('␣',' ')+" — 123, «Ё»!\n ";
        for (String reflector:new String[]{"B","C"}) {
            var alternate=new Machine(Machine.Model.M4_RU,new String[]{"Gamma","VIII","VII","VI"},
                    "Ё␣ЙЦ","ЪЯЭЬ",reflector,"␣Ё АЪ");
            same(all,alternate.process(alternate.process(all).text()).text());
            same("ЪЯЭЬ",alternate.process("—123!\n").windows());
        }
        rejects(()->ru.process("COC"));
        rejects(()->new Machine(Machine.Model.M4_RU,ruOrder,"AAAA","АААА","B",""));
        rejects(()->new Machine(Machine.Model.M4_RU,ruOrder,"АААА","АААА","B","ЁЖ ЁА"));
        System.out.println("M4-RU alphabet, both reflectors and reversible spacing passed.");
        System.out.println("Machine tests passed, including " + cipher.length() + " letters of U-264.");
    }
}
