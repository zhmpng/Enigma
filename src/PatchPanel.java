import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;

/** Paired sockets, with position-based cable dynamics in faceplate coordinates. */
final class PatchPanel extends JComponent {
    static final int W=574, H=176;
    private Machine.Model model=Machine.Model.M4;
    private String[] rows=model.keyboard();
    private final List<Cable> cables=new ArrayList<>();
    private final Consumer<String> changed;
    private final Timer physics;
    private Cable lifted;
    private char origin, cursor='Q', hover;
    private int settle;
    private Point down;

    private Point2D.Double socket(char ch) {
        for (int r=0;r<rows.length;r++) {
            int k=rows[r].indexOf(ch);
            if (k>=0) return new Point2D.Double(W/2.0+(k-(rows[r].length()-1)/2.0)*(model==Machine.Model.M4_RU?44:57),47+36*r);
        }
        throw new IllegalArgumentException("Unknown socket");
    }

    private final class Cable {
        static final int N=15;
        final double[] x=new double[N], y=new double[N], oldX=new double[N], oldY=new double[N];
        char a,b;
        double endX,endY,length;
        Cable(char a,char b) {
            this.a=a; this.b=b;
            var p=socket(a); var q=socket(b);
            endX=q.x; endY=q.y;
            length=(p.distance(q)+55)/(N-1);
            for (int i=0;i<N;i++) {
                double t=i/(double)(N-1);
                x[i]=oldX[i]=p.x+(q.x-p.x)*t;
                y[i]=oldY[i]=p.y+(q.y-p.y)*t+Math.sin(Math.PI*t)*22;
            }
        }
        void reverse() {
            char tmp=a; a=b; b=tmp;
            for (double[] points:new double[][]{x,y,oldX,oldY})
                for (int i=0;i<N/2;i++) { double n=points[i]; points[i]=points[N-1-i]; points[N-1-i]=n; }
            endX=x[N-1]; endY=y[N-1];
        }
        void tick() {
            var p=socket(a);
            double distance=Point2D.distance(p.x,p.y,endX,endY);
            double link=Math.max(length,distance/(N-1));
            for (int i=1;i<N-1;i++) {
                double vx=(x[i]-oldX[i])*.95, vy=(y[i]-oldY[i])*.95;
                oldX[i]=x[i]; oldY[i]=y[i]; x[i]+=vx; y[i]+=vy+.42;
            }
            x[0]=p.x; y[0]=p.y; x[N-1]=endX; y[N-1]=endY;
            for (int pass=0;pass<12;pass++) {
                for (int i=0;i<N-1;i++) {
                    double dx=x[i+1]-x[i], dy=y[i+1]-y[i], d=Math.max(.001,Math.hypot(dx,dy));
                    double f=(d-link)/d;
                    double w=i==0 || i==N-2 ? 1 : .5;
                    if (i>0) { x[i]+=w*f*dx; y[i]+=w*f*dy; }
                    if (i<N-2) { x[i+1]-=w*f*dx; y[i+1]-=w*f*dy; }
                }
                for (int i=1;i<N-1;i++) y[i]=Math.min(y[i],H-8);
            }
        }
        Shape curve() {
            Path2D path=new Path2D.Double();
            path.moveTo(x[0],y[0]);
            for (int i=1;i<N-1;i++)
                path.quadTo(x[i],y[i],(x[i]+x[i+1])/2,(y[i]+y[i+1])/2);
            path.lineTo(x[N-1],y[N-1]);
            return path;
        }
    }

    PatchPanel(Consumer<String> changed) {
        this.changed=changed;
        setFocusable(true);
        getAccessibleContext().setAccessibleName("Коммутационная панель M4");
        setToolTipText("Перетащите штекер между гнёздами. Отпустите на свободном месте, чтобы снять провод.");
        physics=new Timer(16,e->{
            for (Cable c:cables) c.tick();
            repaint();
            if (lifted==null && --settle<=0) ((Timer)e.getSource()).stop();
        });
        var mouse=new MouseAdapter(){
            @Override public void mousePressed(MouseEvent e) {
                if (!SwingUtilities.isLeftMouseButton(e)) return;
                requestFocusInWindow();
                down=e.getPoint();
                char at=hit(e);
                if (lifted!=null) { finish(at); down=null; }
                else if (at!=0) { cursor=at; pick(at); }
            }
            @Override public void mouseDragged(MouseEvent e) {
                if (lifted!=null) follow(e);
            }
            @Override public void mouseReleased(MouseEvent e) {
                if (lifted!=null && down!=null && (down.distance(e.getPoint())>4 || hit(e)!=origin))
                    finish(hit(e));
                down=null;
            }
            @Override public void mouseMoved(MouseEvent e) {
                hover=hit(e);
                if (lifted!=null) follow(e);
                setCursor(Cursor.getPredefinedCursor(hover!=0 || lifted!=null?Cursor.HAND_CURSOR:Cursor.DEFAULT_CURSOR));
                repaint();
            }
            @Override public void mouseExited(MouseEvent e) { hover=0; repaint(); }
        };
        addMouseListener(mouse); addMouseMotionListener(mouse);
        addKeyListener(new KeyAdapter(){
            @Override public void keyPressed(KeyEvent e) {
                int code=e.getKeyCode();
                char c=Character.toUpperCase(e.getKeyChar());
                if (model==Machine.Model.M4_RU && c==' ') c='␣';
                if (model.alphabet().indexOf(c)>=0) cursor=c;
                else if (code==KeyEvent.VK_ENTER || code==KeyEvent.VK_SPACE) {
                    if (lifted==null) pick(cursor); else finish(cursor);
                } else if (code==KeyEvent.VK_ESCAPE) cancelDrag();
                else if (code==KeyEvent.VK_BACK_SPACE || code==KeyEvent.VK_DELETE) {
                    if (lifted==null && occupied(cursor)!=null) pick(cursor);
                    if (lifted!=null) finish((char)0);
                } else return;
                e.consume(); repaint();
            }
        });
    }

    @Override public javax.accessibility.AccessibleContext getAccessibleContext() {
        if (accessibleContext==null) accessibleContext=new AccessibleJComponent(){};
        return accessibleContext;
    }

    void setPairs(Machine.Model next,String pairs) {
        model=next;
        rows=model.keyboard();
        cursor=rows[0].charAt(0); hover=0;
        getAccessibleContext().setAccessibleName("Коммутационная панель "+model);
        cables.clear(); lifted=null; origin=0;
        String packed=pairs.replaceAll("(?U)\\s+","");
        for (int i=0;i<packed.length();i+=2) cables.add(new Cable(packed.charAt(i),packed.charAt(i+1)));
        for (int n=0;n<45;n++) for (Cable c:cables) c.tick();
        repaint();
    }

    private void follow(MouseEvent e) {
        lifted.endX=Math.max(0,Math.min(W,e.getX()*(double)W/getWidth()));
        lifted.endY=Math.max(0,Math.min(H,e.getY()*(double)H/getHeight()));
        hover=hit(e);
        wake();
    }

    private char hit(MouseEvent e) {
        double x=e.getX()*(double)W/getWidth(), y=e.getY()*(double)H/getHeight();
        for (char ch:model.alphabet().toCharArray()) if (socket(ch).distance(x,y)<15) return ch;
        return 0;
    }

    private Cable occupied(char ch) {
        for (Cable c:cables) if (c.a==ch || c.b==ch) return c;
        return null;
    }

    private void pick(char ch) {
        lifted=occupied(ch);
        origin=ch;
        if (lifted==null) {
            lifted=new Cable(ch,ch); lifted.b=0; cables.add(lifted);
        } else {
            if (lifted.a==ch) lifted.reverse();
            lifted.b=0; notifyChange();
        }
        wake();
    }

    void cancelDrag() {
        if (lifted!=null) finish(origin);
    }

    private void finish(char target) {
        if (target!=0 && occupied(target)!=null && target!=lifted.a)
            target=origin; // Occupied drop: restore the original connection.
        if (target==0 || target==lifted.a) cables.remove(lifted);
        else {
            var q=socket(target);
            lifted.b=target; lifted.endX=q.x; lifted.endY=q.y;
            lifted.length=(socket(lifted.a).distance(q)+55)/(Cable.N-1);
        }
        lifted=null; origin=0; notifyChange(); wake();
    }

    private void notifyChange() {
        var pairs=new ArrayList<String>();
        for (Cable c:cables) if (c.b!=0) pairs.add(""+c.a+c.b);
        changed.accept(String.join(" ",pairs));
    }

    private void wake() { settle=90; physics.start(); }
    @Override public void removeNotify() { physics.stop(); super.removeNotify(); }

    @Override protected void paintComponent(Graphics graphics) {
        var g=(Graphics2D)graphics.create();
        g.scale(getWidth()/(double)W,getHeight()/(double)H);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setPaint(new GradientPaint(0,0,new Color(30,34,32),0,H,new Color(50,53,46)));
        g.fillRoundRect(0,0,W,H,5,5);
        g.setColor(new Color(147,149,130));
        g.setFont(new Font(Font.MONOSPACED,0,10));
        g.drawString("Ш Т Е К Е Р Н А Я   П А Н Е Л Ь",18,16);
        g.drawString(model.toString(),W-47,16);
        for (char ch:model.alphabet().toCharArray()) {
            var p=socket(ch); int x=(int)p.x,y=(int)p.y;
            g.setColor(ch==hover || (isFocusOwner() && cursor==ch)?new Color(245,205,127):new Color(150,145,119));
            g.fillOval(x-8,y-7,16,15);
            g.setColor(new Color(12,16,14)); g.fillOval(x-6,y-5,12,11);
        }
        for (Cable c:cables) {
            Shape curve=c.curve();
            g.translate(1,2);
            g.setStroke(new BasicStroke(6.6f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            g.setColor(new Color(0,0,0,110)); g.draw(curve); g.translate(-1,-2);
            g.setStroke(new BasicStroke(5.5f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            g.setColor(new Color(18,20,17)); g.draw(curve);
            g.setStroke(new BasicStroke(2.2f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            g.setColor(c==lifted?new Color(182,150,99):new Color(92,88,71)); g.draw(curve);
            plug(g,c.x[0],c.y[0]); plug(g,c.endX,c.endY);
        }
        g.setFont(new Font(Font.MONOSPACED,Font.BOLD,12));
        for (char ch:model.alphabet().toCharArray()) {
            var p=socket(ch);
            int x=(int)p.x,y=(int)p.y;
            g.setColor(new Color(37,41,36)); g.fillRoundRect(x-7,y-23,14,14,3,3);
            g.setColor(new Color(224,218,191)); g.drawString(""+ch,x-4,y-12);
        }
        g.dispose();
    }
    private static void plug(Graphics2D g,double x,double y) {
        g.setColor(new Color(18,21,18)); g.fillRoundRect((int)x-6,(int)y-5,12,15,4,4);
        g.setColor(new Color(115,112,92));
        for (int n=1;n<9;n+=3) g.drawLine((int)x-4,(int)y+n,(int)x+3,(int)y+n);
    }
}
