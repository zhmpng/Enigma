import java.awt.*;
import java.awt.event.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.event.*;

public final class Enigma extends JPanel {
    static final Color BG=new Color(235,232,222), PAPER=new Color(249,247,237),
            INK=new Color(41,49,43), MUTED=new Color(86,92,81), LINE=new Color(192,190,173);
    private static final String[] ROMAN={"I","II","III","IV","V","VI","VII","VIII"};
    private record Key(Machine.Model model,List<String> order,String rings,String start,String reflector,String plugs) {
        Machine make() { return new Machine(model,order.toArray(String[]::new),rings,start,reflector,plugs); }
        Key wired(String pairs) { return new Key(model,order,rings,start,reflector,pairs); }
    }
    private record Stroke(Machine machine,String before,String after,char input,char output) {}
    private final List<Stroke> tape=new ArrayList<>();
    private final Instrument instrument;
    private final JTextArea input=new JTextArea(), output=new JTextArea();
    private final JButton reuse=button("Вывод во ввод"), clear=button("Очистить");
    private final JLabel inputCount=label("0",12), outputCount=label("0",12);
    private final JLabel state=label(" ",12), notice=label(" ",13);
    private final Signal signal=new Signal();
    private final JToggleButton kd=new JToggleButton("KD"), m4=new JToggleButton("M4");
    private final JToggleButton ru=new JToggleButton("M4-РУ");
    private final JLabel inputHint=label("",11);
    private Key key;
    private Machine machine;
    private String position;
    private boolean suppress;

    Enigma() {
        super(new BorderLayout(0,12));
        setBackground(BG);
        setBorder(new EmptyBorder(15,22,12,22));
        instrument=new Instrument(this::type,this::turn,this::patch);
        var header=transparent(new BorderLayout());
        var title=new JLabel("Энигма");
        title.setFont(new Font(Font.SERIF,Font.BOLD,37)); title.setForeground(INK);
        header.add(title,BorderLayout.WEST);
        var actions=transparent(new FlowLayout(FlowLayout.RIGHT,6,6));
        actions.add(label("Модель",13));
        var group=new ButtonGroup();
        for (var b:List.of(kd,m4,ru)) { group.add(b); actions.add(b); }
        var config=button("Настройки ключа"); actions.add(config);
        config.addActionListener(e->settings());
        header.add(actions,BorderLayout.EAST);
        header.setBorder(new MatteBorder(0,0,1,0,LINE));
        add(header,BorderLayout.NORTH);

        var body=transparent(new GridBagLayout());
        var cell=new GridBagConstraints();
        cell.gridy=0; cell.fill=GridBagConstraints.BOTH; cell.weighty=1; cell.weightx=.63;
        instrument.setPreferredSize(new Dimension(560,627));
        instrument.setMinimumSize(new Dimension(300,360));
        body.add(instrument,cell);
        cell.gridx=1; cell.weightx=.37; cell.insets=new Insets(0,18,0,0);
        var desk=transparent(new BorderLayout(0,10));
        desk.setPreferredSize(new Dimension(335,600));
        desk.setMinimumSize(new Dimension(250,360));
        var slips=transparent(new GridLayout(2,1,0,12));
        slips.add(slip("Ввод",input,inputCount,clear)); slips.add(slip("Вывод",output,outputCount,reuse));
        output.setEditable(false);
        desk.add(slips); desk.add(signal,BorderLayout.SOUTH);
        body.add(desk,cell);
        add(body);

        var footer=transparent(new BorderLayout(12,0));
        footer.setBorder(new CompoundBorder(new MatteBorder(1,0,0,0,LINE),new EmptyBorder(7,2,0,2)));
        state.setPreferredSize(new Dimension(135,18)); state.setHorizontalAlignment(SwingConstants.RIGHT);
        footer.add(notice); footer.add(state,BorderLayout.EAST);
        add(footer,BorderLayout.SOUTH);

        input.getDocument().addDocumentListener(new DocumentListener(){
            public void insertUpdate(DocumentEvent e) { edited(); }
            public void removeUpdate(DocumentEvent e) { edited(); }
            public void changedUpdate(DocumentEvent e) { edited(); }
        });
        input.addKeyListener(new KeyAdapter() {
            @Override public void keyTyped(KeyEvent e) {
                if (e.isMetaDown() || e.isControlDown() || e.isAltDown()) return;
                char c=Character.toUpperCase(e.getKeyChar());
                if (key.model==Machine.Model.M4_RU && c==' ') c='␣';
                if (key.model.alphabet().indexOf(c)<0) return;
                if (instrument.hold(c)) type(c);
                e.consume();
            }
            @Override public void keyReleased(KeyEvent e) { instrument.releaseAll(); }
        });
        input.addFocusListener(new FocusAdapter() {
            @Override public void focusLost(FocusEvent e) { instrument.releaseAll(); }
        });
        clear.addActionListener(e->{ input.setText(""); resetTape(); edited(); input.requestFocusInWindow(); });
        reuse.addActionListener(e->reverse());
        kd.addActionListener(e->load(defaults(Machine.Model.KD)));
        m4.addActionListener(e->load(defaults(Machine.Model.M4)));
        ru.addActionListener(e->load(defaults(Machine.Model.M4_RU)));
        load(defaults(Machine.Model.M4));
    }

    private static Key defaults(Machine.Model model) {
        if (model==Machine.Model.KD) return new Key(model,List.of("I","II","III"),"AAA","AAA",Machine.KD_PAIRS,"");
        if (model==Machine.Model.M4_RU) return new Key(model,List.of("Beta","I","II","III"),
                "АААА","АААА","B","ЁЯ ЪЬ АМ ВК");
        return new Key(model,List.of("Beta","II","IV","I"),"AAAV","VJNA","B","AT BL DF GJ HM NW OP QY RZ VX");
    }

    private static JPanel transparent(LayoutManager layout) {
        var p=new JPanel(layout); p.setOpaque(false); return p;
    }
    private static JLabel label(String s,int size) {
        var l=new JLabel(s); l.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,size)); l.setForeground(MUTED); return l;
    }
    private static JButton button(String name) {
        var b=new JButton(name); b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); return b;
    }

    private JPanel slip(String title,JTextArea area,JLabel count,JButton action) {
        var paper=new JPanel(new BorderLayout(0,8));
        paper.setBackground(PAPER);
        paper.setBorder(new CompoundBorder(new LineBorder(LINE),new EmptyBorder(13,15,12,15)));
        var heading=transparent(new BorderLayout());
        var name=new JLabel(title);
        name.setForeground(INK); name.setFont(new Font(Font.SERIF,Font.BOLD,24)); name.setLabelFor(area);
        count.setHorizontalAlignment(SwingConstants.RIGHT); count.setPreferredSize(new Dimension(95,18));
        heading.add(name); heading.add(count,BorderLayout.EAST);
        heading.setBorder(new CompoundBorder(new MatteBorder(0,0,1,0,LINE),new EmptyBorder(0,0,6,0)));
        paper.add(heading,BorderLayout.NORTH);
        area.getAccessibleContext().setAccessibleName(title);
        area.setBackground(PAPER); area.setForeground(INK); area.setCaretColor(INK);
        area.setFont(new Font(Font.MONOSPACED,Font.PLAIN,20));
        area.setLineWrap(true); area.setWrapStyleWord(false);
        var scroll=new JScrollPane(area);
        scroll.setBorder(null); scroll.getViewport().setBackground(PAPER); paper.add(scroll);
        var tools=transparent(new BorderLayout());
        if (area==input) tools.add(inputHint,BorderLayout.WEST);
        tools.add(action,BorderLayout.EAST);
        paper.add(tools,BorderLayout.SOUTH);
        return paper;
    }

    private static final class Signal extends JPanel {
        private final JLabel[] values=new JLabel[5];
        private final Timer pulse;
        private int active;
        Signal() {
            super(new GridLayout(6,1,0,3));
            setBorder(new EmptyBorder(11,14,12,14)); setBackground(new Color(44,53,47));
            var title=label("Путь сигнала",17); title.setForeground(PAPER);
            title.setFont(new Font(Font.SERIF,Font.BOLD,19)); add(title);
            String[] labels={"Клавиша → вход","Роторы ←","Рефлектор","Роторы →","Выход → лампа"};
            for (int i=0;i<5;i++) {
                var row=transparent(new BorderLayout());
                var label=label(labels[i],12); label.setForeground(new Color(199,203,185)); row.add(label,BorderLayout.WEST);
                values[i]=new JLabel("—"); values[i].setFont(new Font(Font.MONOSPACED,Font.BOLD,13));
                values[i].setHorizontalAlignment(SwingConstants.RIGHT); row.add(values[i]); add(row);
            }
            pulse=new Timer(48,e->{ active++; shade(); if (active>=5) ((Timer)e.getSource()).stop(); });
        }
        void showTrace(List<String> path) {
            pulse.stop(); active=path.isEmpty()?5:0;
            for (int i=0;i<5;i++) {
                String value=path.isEmpty()?"—":path.get(i);
                if (!path.isEmpty() && (i==1 || i==3)) value=String.join(" · ",value.split(""));
                values[i].setText(value);
            }
            shade(); if (!path.isEmpty()) pulse.start();
        }
        private void shade() {
            for (int i=0;i<5;i++) values[i].setForeground(i==active?new Color(255,200,101):PAPER);
        }
        @Override public void removeNotify() { pulse.stop(); super.removeNotify(); }
    }

    private void resetTape() { tape.clear(); position=key.start; }
    private void load(Key next) {
        key=next; machine=key.make();
        kd.setSelected(key.model==Machine.Model.KD); m4.setSelected(key.model==Machine.Model.M4);
        ru.setSelected(key.model==Machine.Model.M4_RU);
        inputHint.setText(ru.isSelected()?"А–Я, Ё и пробел":"Латиница A–Z");
        instrument.configure(key.model,key.order.toArray(String[]::new));
        instrument.panel.setPairs(key.model,key.plugs);
        resetTape(); edited();
    }
    private void patch(String pairs) {
        key=key.wired(pairs); machine=key.make();
        idle("Панель переключена. Новый ключ действует со следующей буквы.");
    }
    private void turn(int wheel,int delta) {
        String before=position;
        char[] chars=position.toCharArray();
        chars[wheel]=key.model.rotate(chars[wheel],delta);
        position=new String(chars);
        clear.setEnabled(true);
        signal.showTrace(List.of());
        instrument.display(position,(char)0,(char)0,before);
        status("Ротор переставлен вручную.",false);
    }
    private void idle(String message) {
        signal.showTrace(List.of());
        instrument.display(position,(char)0,(char)0,position);
        status(message,false);
    }
    private void status(String message,boolean error) {
        state.setText("Окна   "+position);
        notice.setForeground(error?new Color(151,57,38):MUTED);
        notice.setText(message);
        notice.setToolTipText(message);
    }

    private void type(char c) {
        input.replaceSelection(machine.forDisplay(String.valueOf(c)));
        input.requestFocusInWindow();
    }
    private Stroke strike(Machine config,String start,char c,List<String> path) {
        int[] w=start.chars().map(config.alphabet::indexOf).toArray();
        char out=config.press(c,w,path);
        return new Stroke(config,start,config.letters(w),c,out);
    }
    private void edited() {
        if (suppress) return;
        String raw=input.getText();
        clear.setEnabled(!raw.isEmpty() || !position.equals(key.start));
        String text;
        try { text=machine.normalize(raw); }
        catch (IllegalArgumentException ex) {
            output.setText(""); inputCount.setText("—"); outputCount.setText("—"); reuse.setEnabled(false);
            signal.showTrace(List.of()); instrument.display(position,(char)0,(char)0,position);
            status(ex.getMessage(),true); return;
        }
        int keep=0;
        while (keep<text.length() && keep<tape.size() && tape.get(keep).input==text.charAt(keep)) keep++;
        if (keep<tape.size()) {
            position=tape.get(keep).before;
            tape.subList(keep,tape.size()).clear();
        }
        var path=new ArrayList<String>();
        for (int i=keep;i<text.length();i++) {
            var stroke=strike(machine,position,text.charAt(i),i==text.length()-1?path:null);
            tape.add(stroke); position=stroke.after;
        }
        render(path);
    }

    private void render(List<String> path) {
        var out=new StringBuilder(tape.size());
        for (var stroke:tape) out.append(stroke.output);
        output.setText(machine.forDisplay(out.toString()));
        String n=(ru.isSelected()?"Знаков: ":"Букв: ")+tape.size();
        inputCount.setText(n); outputCount.setText(n); reuse.setEnabled(!tape.isEmpty());
        if (tape.isEmpty()) {
            idle(key.model.fourRotors()?"Нажмите клавишу или перетащите штекер между гнёздами.":"Нажмите клавишу машины или введите текст.");
        } else {
            var last=tape.get(tape.size()-1);
            if (machine.alphabet.indexOf(last.input)<0) {
                idle("Цифры и пунктуация сохраняются без шага роторов.");
                return;
            }
            if (path.isEmpty()) {
                path=new ArrayList<>();
                strike(last.machine,last.before,last.input,path);
            }
            signal.showTrace(path); instrument.display(position,last.output,last.input,last.before);
            status("Последнее нажатие   "+last.input+" → "+last.output,false);
        }
    }

    private void reverse() {
        // Replay the exact key and windows of each stroke, including mid-message repatching.
        var prior=List.copyOf(tape);
        var path=new ArrayList<String>();
        String cipher=output.getText();
        suppress=true;
        try { input.setText(cipher); } finally { suppress=false; }
        tape.clear();
        for (int i=0;i<prior.size();i++) {
            var stroke=prior.get(i);
            tape.add(strike(stroke.machine,stroke.before,stroke.output,i==prior.size()-1?path:null));
        }
        render(path); input.requestFocusInWindow();
    }

    private void settings() {
        instrument.panel.cancelDrag();
        var form=new JPanel(new GridLayout(0,2,8,7));
        boolean naval=key.model.fourRotors();
        var rotors=new ArrayList<JComboBox<String>>();
        for (int i=0;i<key.order.size();i++) {
            var box=new JComboBox<>(naval && i==0?new String[]{"Beta","Gamma"}:Arrays.copyOf(ROMAN,naval?8:6));
            box.setSelectedItem(key.order.get(i));
            form.add(new JLabel("Ротор "+(i+1)+" слева")); form.add(box); rotors.add(box);
        }
        var rings=new JTextField(key.rings); var start=new JTextField(key.start);
        form.add(new JLabel("Кольца")); form.add(rings);
        form.add(new JLabel("Стартовые окна")); form.add(start);
        var thin=new JComboBox<>(new String[]{"B","C"}); thin.setSelectedItem(key.reflector);
        var pairs=new JTextField(naval?key.plugs:key.reflector,31);
        if (naval) { form.add(new JLabel("Тонкий рефлектор")); form.add(thin); }
        form.add(new JLabel(naval?"Штекерные пары":"UKW-D · 13 пар, включая BO")); form.add(pairs);
        String[] actions={"Применить к сообщению","Отмена"};
        while (JOptionPane.showOptionDialog(this,form,"Настройки ключа · "+key.model,
                JOptionPane.OK_CANCEL_OPTION,JOptionPane.PLAIN_MESSAGE,null,actions,actions[0])==0) {
            String wiring=pairs.getText().strip().toUpperCase(Locale.ROOT);
            var next=new Key(key.model,rotors.stream().map(b->(String)b.getSelectedItem()).toList(),
                    rings.getText().strip().toUpperCase(Locale.ROOT), start.getText().strip().toUpperCase(Locale.ROOT),
                    naval?(String)thin.getSelectedItem():wiring,naval?wiring:"");
            try { next.make(); load(next); return; }
            catch (IllegalArgumentException bad) { JOptionPane.showMessageDialog(this,bad.getMessage()); }
        }
    }

    public static void main(String[] args) {
        System.setProperty("apple.awt.application.name","Энигма");
        SwingUtilities.invokeLater(()->{
            try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); }
            catch (ReflectiveOperationException | UnsupportedLookAndFeelException ignored) { }
            var window=new JFrame("Энигма");
            var iconResource=Enigma.class.getResource("/enigma.png");
            if (iconResource!=null) {
                Image icon=new ImageIcon(iconResource).getImage();
                window.setIconImage(icon);
                if (Taskbar.isTaskbarSupported()) {
                    Taskbar taskbar=Taskbar.getTaskbar();
                    if (taskbar.isSupported(Taskbar.Feature.ICON_IMAGE)) taskbar.setIconImage(icon);
                }
            }
            var app=new Enigma(); window.setContentPane(app);
            window.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            var desktop=GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
            window.setMinimumSize(new Dimension(Math.min(800,desktop.width),Math.min(570,desktop.height)));
            window.setSize(Math.min(1090,desktop.width),Math.min(800,desktop.height));
            window.setLocationRelativeTo(null); window.setVisible(true); app.input.requestFocusInWindow();
        });
    }
}
