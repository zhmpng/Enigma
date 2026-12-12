import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.*;

/** Physical controls share one coordinate system with the engraved faceplate. */
final class Instrument extends JPanel {
    private String[] rows;
    private final Consumer<Character> press;
    private static final int W = 612, H = 528;
    private static final BufferedImage FRAME = texture(true), METAL = texture(false);
    private final List<Hotspot> controls = new ArrayList<>();
    private String windows = "AAA";
    private String[] order = {"I","II","III"};
    private Machine.Model model = Machine.Model.KD;
    private char lamp, lastKey;
    private final BiConsumer<Integer,Integer> turn;
    final PatchPanel panel;
    private String previous = "AAA";
    private long strike;
    private char held;
    private final Timer animation = new Timer(16,e -> {
        repaint();
        if (age()>680) ((Timer)e.getSource()).stop();
    });
    private double age() { return (System.nanoTime()-strike)/1_000_000.0; }
    private int heightDesign() { return model.fourRotors() ? 682 : H; }
    @Override public void removeNotify() { animation.stop(); super.removeNotify(); }

    Instrument(Consumer<Character> press, BiConsumer<Integer,Integer> turn, Consumer<String> patch) {
        this.turn = turn;
        setLayout(null);
        setOpaque(false);
        this.press = press;
        panel=new PatchPanel(patch);
        add(panel);
        configure(Machine.Model.KD, order);
    }

    private int centerX(int count, int i) {
        int pitch = model==Machine.Model.M4_RU ? 45 : 58;
        return W/2 - (count-1)*pitch/2 + i*pitch;
    }
    private int wheelX(int i) { return W/2 - (order.length-1)*28 + i*56; }

    void configure(Machine.Model model, String[] order) {
        this.model = model;
        panel.setVisible(model.fourRotors());
        this.order = order.clone();
        rows=model.keyboard();
        releaseAll();
        for (var b : controls) remove(b);
        controls.clear();
        for (int row = 0; row < rows.length; row++) {
            String letters = rows[row];
            for (int i = 0; i < letters.length(); i++) {
                char letter = letters.charAt(i);
                int x = centerX(letters.length(), i), y = 358 + row * 49;
                var key = addControl(String.valueOf(letter), x-22, y-22, 44, 44, null);
                key.getModel().addChangeListener(e -> {
                    if (key.getModel().isPressed() && key.getModel().isArmed()) {
                        if (hold(letter)) press.accept(letter);
                    } else release(letter);
                });
                key.setToolTipText("Ввести " + letter);
            }
        }
        for (int i = 0; i < order.length; i++) {
            int index = i, x = wheelX(i);
            for (int delta : new int[]{1,-1}) {
                String name = "Старт ротора " + (i+1) + (delta == 1 ? " вперёд" : " назад");
                var b = addControl(name, x-23, delta == 1 ? 55 : 96, 46, 41, () -> turn.accept(index, delta));
                b.setToolTipText(name);
            }
        }
        revalidate();
        repaint();
    }

    boolean hold(char key) {
        if (held==key) return false;
        held=key;
        repaint();
        return true;
    }
    void releaseAll() { held=0; repaint(); }
    void release(char key) {
        if (held==key) { held=0; repaint(); }
    }

    void display(String windows, char lamp, char lastKey, String from) {
        previous=from;
        strike=System.nanoTime();
        if (lastKey!=0 || !from.equals(windows)) animation.restart();
        this.windows = windows;
        this.lamp = lamp;
        this.lastKey = lastKey;
        repaint();
    }

    private final class Hotspot extends JButton {
        final Rectangle designBounds;
        Hotspot(String name, Rectangle bounds, Runnable action) {
            super(name);
            designBounds = bounds;
            getAccessibleContext().setAccessibleName(name);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            if (action!=null) addActionListener(e -> action.run());
            getModel().addChangeListener(e -> Instrument.this.repaint());
        }
        @Override protected void paintComponent(Graphics g) {
            if (isFocusOwner()) {
                g.setColor(new Color(210,172,99));
                g.drawRoundRect(1,1,getWidth()-3,getHeight()-3,9,9);
            }
        }
    }

    private Hotspot addControl(String name, int x, int y, int w, int h, Runnable action) {
        var b = new Hotspot(name, new Rectangle(x,y,w,h), action);
        controls.add(b);
        add(b);
        return b;
    }

    private double scale() { return Math.min(getWidth()/(double) W, getHeight()/(double) heightDesign()); }
    @Override public void doLayout() {
        double s = scale(), dx = (getWidth()-W*s)/2, dy = (getHeight()-heightDesign()*s)/2;
        panel.setBounds((int)Math.round(dx+19*s),(int)Math.round(dy+485*s),
                (int)Math.round(574*s),(int)Math.round(176*s));
        for (var c : controls) {
            var r = c.designBounds;
            c.setBounds((int)Math.round(dx+s*r.x), (int)Math.round(dy+s*r.y),
                    (int)Math.round(r.width*s), (int)Math.round(r.height*s));
        }
    }

    private static BufferedImage texture(boolean wood) {
        int w = wood ? W : 128, h = wood ? H : 128;
        var image = new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        var random = new Random(1928);
        for (int y=0; y<h; y++) {
            double grain = random.nextDouble()*9;
            for (int x=0; x<w; x++) {
                double n = random.nextDouble();
                int tone = wood ? (int)(grain + 7*Math.sin(y*0.49 + 3*Math.sin(x*0.013+y*0.029))
                        + 4*Math.sin(y*2.7 + x*0.01) + n*6) : (int)(n*9);
                Color color = wood ? new Color(96+tone,58+tone,33+tone/2)
                                   : new Color(39+tone,47+tone,46+tone);
                image.setRGB(x,y,color.getRGB());
            }
        }
        return image;
    }

    private static Color c(String hex) { return Color.decode("#"+hex); }

    private static void grad(Graphics2D g, int y1, int y2, String a, String b) {
        g.setPaint(new GradientPaint(0,y1,c(a),0,y2,c(b)));
    }

    private static void center(Graphics2D g, String s, int x, int baseline) {
        g.drawString(s,x-g.getFontMetrics().stringWidth(s)/2,baseline);
    }

    private static void screw(Graphics2D g, int x, int y) {
        g.setColor(c("121716")); g.fillOval(x-5,y-4,10,10);
        grad(g,y-4,y+4,"b1ae95","51564e"); g.fillOval(x-4,y-4,8,8);
        g.setColor(c("373a34")); g.drawLine(x-2,y+2,x+2,y-2);
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        var g = (Graphics2D)graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        double s = scale();
        g.translate((getWidth()-W*s)/2,(getHeight()-heightDesign()*s)/2);
        g.scale(s,s);
        int h=heightDesign();
        g.setColor(new Color(38,28,17,45)); g.fillRoundRect(2,5,W-4,h-6,13,13);
        g.setPaint(new TexturePaint(FRAME,new Rectangle(0,0,W,H)));
        g.fillRoundRect(2,1,W-4,h-6,10,10);
        g.setColor(c("ac8762")); g.drawRoundRect(5,3,W-11,h-12,7,7);
        g.setColor(c("472f20")); g.drawRoundRect(12,10,W-25,h-26,5,5);
        g.setColor(c("161918")); g.fillRoundRect(15,13,W-30,h-32,10,10);
        g.setPaint(new TexturePaint(METAL,new Rectangle(0,0,128,128)));
        g.fillRoundRect(19,17,W-38,h-40,8,8);
        g.setPaint(new GradientPaint(0,20,new Color(144,154,140,38),0,488,new Color(0,0,0,30)));
        g.fillRoundRect(19,17,W-38,h-40,8,8);
        for (int x : new int[]{33,W-33}) for (int y : new int[]{32,154,319,489}) screw(g,x,y);
        for (int y : new int[]{156,318}) {
            g.setColor(c("161b19")); g.drawLine(23,y,W-23,y);
            g.setColor(c("58605a")); g.drawLine(23,y+1,W-23,y+1);
        }
        for (int i=0; i<order.length; i++) drawWheel(g,i);
        g.setFont(new Font(Font.SERIF,Font.ITALIC|Font.BOLD,22)); g.setColor(c("d6cfb7"));
        center(g,"Enigma",105,96);
        g.setFont(new Font(Font.MONOSPACED,0,11)); center(g,"— "+model+" —",105,113);
        // Knurled retaining knob on the cover.
        g.setColor(c("141a18")); g.fillOval(493,76,39,39);
        grad(g,76,113,"a3a29a","535d56"); g.fillOval(495,75,35,35);
        g.setColor(c("202825")); g.fillOval(500,80,25,25);
        g.setColor(c("849082")); g.drawLine(506,98,518,86);
        g.setFont(new Font(Font.MONOSPACED,0,10)); g.setColor(c("c5c6b6"));
        center(g,"Л А М П Ы",W/2,179);
        int k = 0;
        for (int row=0; row<rows.length; row++) {
            String letters=rows[row];
            for (int i=0; i<letters.length(); i++) {
                char ch = letters.charAt(i);
                int x=centerX(letters.length(),i);
                drawLamp(g,x,204+row*43,ch);
                var state = controls.get(k++).getModel();
                drawKey(g,x,358+row*49,ch,state.isPressed(),state.isRollover());
            }
        }
        if (!panel.isVisible()) {
        grad(g,483,502,"bfb296","8f8168"); g.fillRoundRect(241,482,130,21,3,3);
        g.setColor(c("35352d")); g.setFont(new Font(Font.MONOSPACED,Font.BOLD,12));
        center(g,"E N I G M A",W/2,497);
        screw(g,250,492); screw(g,362,492);
        }
        g.dispose();
    }

    private void drawWheel(Graphics2D g,int i) {
        int x=wheelX(i);
        g.setColor(c("111613")); g.fillRoundRect(x-25,48,50,91,21,21);
        grad(g,48,136,"8a9082","454d46"); g.fillRoundRect(x-24,48,48,88,22,22);
        g.setColor(c("323a33")); g.fillRoundRect(x-17,58,31,66,8,8);
        grad(g,59,80,"7e7867","eee3c5"); g.fillRect(x-14,60,24,21);
        grad(g,80,101,"f7edd1","cdbfa3"); g.fillRect(x-14,81,24,22);
        grad(g,104,121,"c5bba0","7f7c69"); g.fillRect(x-14,104,24,16);
        char letter=i<windows.length()?windows.charAt(i):'A';
        double fraction = Math.min(1,age()/145);
        double offset=0;
        if (i<previous.length() && previous.charAt(i)!=letter) {
            boolean reverse=model.rotate(letter,1)==previous.charAt(i);
            offset=(reverse?20:-20)*(1-fraction);
        }
        Shape clip=g.getClip();
        g.clipRect(x-14,60,24,60);
        g.translate(0,offset);
        g.setFont(new Font(Font.MONOSPACED,0,12)); g.setColor(c("716b5a"));
        center(g,String.valueOf(model.rotate(letter,1)),x-2,75);
        center(g,String.valueOf(model.rotate(letter,-1)),x-2,116);
        g.setFont(new Font(Font.MONOSPACED,Font.BOLD,22)); g.setColor(c("292a23"));
        center(g,String.valueOf(letter),x-2,100);
        g.translate(0,-offset); g.setClip(clip);
        g.setColor(c("191f1a")); g.fillRoundRect(x+15,57,7,69,4,4);
        for (int y=59; y<125; y+=5) {g.setColor(c("858578")); g.drawLine(x+16,y,x+20,y);}
        g.setFont(new Font(Font.MONOSPACED,Font.BOLD,10)); g.setColor(c("d1ccba"));
        center(g,order[i],x,148);
    }

    private void drawLamp(Graphics2D g,int x,int y,char ch) {
        boolean on = lamp==ch && age()>75 && (held==lastKey || age()<420);
        if (on) {
            g.setPaint(new RadialGradientPaint(x,y,31,new float[]{0,.58f,1},
                    new Color[]{c("ffcf71"),new Color(255,182,68,85),new Color(255,182,68,0)}));
            g.fillOval(x-31,y-31,62,62);
        }
        grad(g,y-16,y+16,"111512","798076"); g.fillOval(x-17,y-17,34,34);
        grad(g,y-15,y+15,on?"fff0aa":"333b35",on?"e2a947":"1c221f");
        g.fillOval(x-15,y-15,30,30);
        g.setColor(on?c("553819"):c("c8caba")); g.setFont(new Font(Font.SANS_SERIF,Font.BOLD,17));
        center(g,String.valueOf(ch),x,y+6);
    }

    private void drawKey(Graphics2D g,int x,int y,char ch,boolean down,boolean hover) {
        g.setColor(new Color(5,8,6,120)); g.fillOval(x-23,y-17,47,45);
        if (down || held==ch || (lastKey==ch && age()<135)) y+=3;
        g.setColor(c("0f1311")); g.fillOval(x-22,y-20,44,45);
        grad(g,y-22,y+20,ch==lastKey?"f2d89e":"d4d0b9",ch==lastKey?"a78e5b":"78796a");
        g.fillOval(x-22,y-23,44,44);
        grad(g,y-21,y+19,hover?"54584a":"41463d","181d19"); g.fillOval(x-20,y-21,40,40);
        g.setColor(c("8b8b79")); g.drawOval(x-18,y-19,36,36);
        g.setFont(new Font(Font.SERIF,Font.BOLD,21)); g.setColor(c("f0ead8"));
        center(g,String.valueOf(ch),x,y+6);
    }
}
