import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.JTextComponent;

public final class Enigma extends JPanel {
    private static final String[] ROMAN = {"I","II","III","IV","V","VI","VII","VIII"};
    private final JComboBox<Machine.Model> model = new JComboBox<>(Machine.Model.values());
    private final List<JComboBox<String>> rotors = new ArrayList<>();
    private final JPanel rotorRow = row();
    private final JTextField rings = new JTextField(6), windows = new JTextField(6);
    private final JComboBox<String> thin = new JComboBox<>(new String[]{"B", "C"});
    private final JTextField wiring = new JTextField(26);
    private final JLabel wiringLabel = new JLabel();
    private final JPanel reflectorBox = new JPanel(new BorderLayout());
    private final JTextArea input = new JTextArea(5, 50), output = new JTextArea(5, 50);
    private final JButton run = new JButton("Преобразовать"), reuse = new JButton("Результат во ввод");
    private final JLabel status = new JLabel(" ");
    private final Color accent = new Color(32, 90, 75);

    Enigma() {
        super(new BorderLayout(0, 14));
        setBorder(new EmptyBorder(20, 24, 18, 24));
        var settings = new JPanel();
        settings.setLayout(new BoxLayout(settings, BoxLayout.Y_AXIS));
        JPanel heading = row();
        var title = new JLabel("Энигма");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 30f));
        heading.add(title);
        heading.add(Box.createHorizontalStrut(18));
        heading.add(field("Модель", model));
        settings.add(heading);
        settings.add(Box.createVerticalStrut(10));
        JPanel key = row();
        key.add(field("Роторы слева направо", rotorRow));
        key.add(field("Кольца", rings));
        key.add(field("Стартовые окна", windows));
        reflectorBox.add(field("Рефлектор", thin));
        key.add(reflectorBox);
        settings.add(key);
        var connections = new JPanel(new BorderLayout(0, 4));
        connections.setBorder(new EmptyBorder(9, 4, 0, 4));
        wiringLabel.setLabelFor(wiring);
        connections.add(wiringLabel, BorderLayout.NORTH);
        connections.add(wiring);
        settings.add(connections);
        add(settings, BorderLayout.NORTH);

        var messages = new JPanel(new GridLayout(2, 1, 0, 12));
        messages.add(editor("Сообщение  ·  A–Z", input));
        messages.add(editor("Результат", output));
        output.setEditable(false);
        add(messages);

        var controls = new JPanel(new BorderLayout(0, 4));
        JPanel buttons = row();
        buttons.add(run);
        buttons.add(reuse);
        controls.add(buttons, BorderLayout.NORTH);
        controls.add(status);
        add(controls, BorderLayout.SOUTH);

        run.addActionListener(e -> transform());
        reuse.addActionListener(e -> {
            String result = output.getText();
            input.setText(result);
            input.requestFocusInWindow();
        });
        thin.addActionListener(e -> invalidateResult());
        for (var field : List.of(wiring, rings, windows, input)) watch(field);
        model.addActionListener(e -> configure());
        configure();
    }

    private static JPanel row() {
        return new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 2));
    }

    private static JPanel field(String caption, JComponent control) {
        var box = new JPanel(new BorderLayout(0, 3));
        var label = new JLabel(caption);
        label.setLabelFor(control);
        box.add(label, BorderLayout.NORTH);
        box.add(control);
        return box;
    }

    private static JPanel editor(String caption, JTextArea area) {
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 17));
        area.setMargin(new Insets(8, 10, 8, 10));
        var box = field(caption, new JScrollPane(area));
        area.getAccessibleContext().setAccessibleName(caption);
        return box;
    }

    private void configure() {
        boolean naval = model.getSelectedItem() == Machine.Model.M4;
        rotorRow.removeAll();
        rotors.clear();
        if (naval) addRotor(new String[]{"Beta","Gamma"}, "Beta");
        var choices = java.util.Arrays.copyOf(ROMAN, naval ? 8 : 6);
        for (String wheel : (naval ? new String[]{"II","IV","I"} : new String[]{"I","II","III"}))
            addRotor(choices, wheel);
        reflectorBox.setVisible(naval);
        thin.setSelectedIndex(0);
        rings.setText(naval ? "AAAV" : "AAA");
        windows.setText(naval ? "VJNA" : "AAA");
        wiringLabel.setText(naval ? "Коммутационная панель · пары букв"
                                  : "Рефлектор UKW-D · 13 пар, фиксированная BO (нотация BP)");
        wiring.setText(naval ? "AT BL DF GJ HM NW OP QY RZ VX" : Machine.KD_PAIRS);
        invalidateResult();
        revalidate();
        repaint();
    }

    private void addRotor(String[] choices, String selected) {
        var rotor = new JComboBox<>(choices);
        rotor.setSelectedItem(selected);
        rotor.getAccessibleContext().setAccessibleName("Ротор " + (rotors.size() + 1) + " слева");
        rotor.addActionListener(e -> invalidateResult());
        rotorRow.add(rotor);
        rotors.add(rotor);
    }

    private void watch(JTextComponent field) {
        field.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { invalidateResult(); }
            public void removeUpdate(DocumentEvent e) { invalidateResult(); }
            public void changedUpdate(DocumentEvent e) { invalidateResult(); }
        });
    }

    private void invalidateResult() {
        output.setText("");
        reuse.setEnabled(false);
        status.setForeground(UIManager.getColor("Label.foreground"));
        status.setText("Каждое сообщение начинается со стартовых окон.");
    }

    private void transform() {
        var selected = (Machine.Model) model.getSelectedItem();
        boolean naval = selected == Machine.Model.M4;
        try {
            String[] order = rotors.stream().map(r -> (String) r.getSelectedItem()).toArray(String[]::new);
            var machine = new Machine(selected, order, rings.getText().strip(), windows.getText().strip(),
                    naval ? (String) thin.getSelectedItem() : wiring.getText(), naval ? wiring.getText() : "");
            var result = machine.process(input.getText());
            if (result.text().isEmpty()) throw new IllegalArgumentException("Введите сообщение из букв A–Z.");
            output.setText(result.text());
            output.setCaretPosition(0);
            reuse.setEnabled(true);
            status.setForeground(accent);
            status.setText("Обработано букв: " + result.text().length() + "     Окна после сообщения: " + result.windows());
        } catch (IllegalArgumentException ex) {
            invalidateResult();
            status.setForeground(new Color(160, 49, 37));
            status.setText(ex.getMessage());
        }
    }

    public static void main(String[] args) {
        System.setProperty("apple.awt.application.name", "Энигма");
        SwingUtilities.invokeLater(() -> {
            try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); }
            catch (ReflectiveOperationException | UnsupportedLookAndFeelException ignored) { }
            var window = new JFrame("Энигма");
            var app = new Enigma();
            window.setContentPane(app);
            window.getRootPane().setDefaultButton(app.run);
            window.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            window.pack();
            window.setMinimumSize(new Dimension(Math.max(800, window.getWidth()), 560));
            window.setLocationByPlatform(true);
            window.setVisible(true);
            app.input.requestFocusInWindow();
        });
    }
}
