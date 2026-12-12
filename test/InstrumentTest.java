import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

/** Repatch a running M4 and reverse a tape with two different plugboards. */
final class InstrumentTest {
    private static <T> List<T> components(Container root,Class<T> type) {
        List<T> result=new ArrayList<>();
        for (Component child:root.getComponents()) {
            if (type.isInstance(child)) result.add(type.cast(child));
            if (child instanceof Container box) result.addAll(components(box,type));
        }
        return result;
    }

    private static void mouse(PatchPanel panel,int event,int x,int y) {
        panel.dispatchEvent(new MouseEvent(panel,event,System.currentTimeMillis(),0,x,y,1,false,
                event==MouseEvent.MOUSE_DRAGGED?MouseEvent.NOBUTTON:MouseEvent.BUTTON1));
    }

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(()->{
            var app=new Enigma();
            var fields=components(app,JTextArea.class);
            var input=fields.get(0); var output=fields.get(1);
            input.setText("NCZW VUSX PNYM");
            MachineTest.same("VONVONJLOOKS",output.getText());
            var panel=components(app,PatchPanel.class).get(0);
            panel.setSize(PatchPanel.W,PatchPanel.H);
            mouse(panel,MouseEvent.MOUSE_PRESSED,87,83); // A of AT
            mouse(panel,MouseEvent.MOUSE_DRAGGED,400,140);
            mouse(panel,MouseEvent.MOUSE_RELEASED,487,83); // K
            MachineTest.same("VONVONJLOOKS",output.getText());
            input.append("AAAAAA");
            var changed=new Machine(Machine.Model.M4,new String[]{"Beta","II","IV","I"},
                    "AAAV","VJNM","B","KT BL DF GJ HM NW OP QY RZ VX");
            MachineTest.same("VONVONJLOOKS"+changed.process("AAAAAA").text(),output.getText());
            components(app,JButton.class).stream().filter(b->b.getText().equals("Вывод во ввод"))
                    .findFirst().orElseThrow().doClick();
            MachineTest.same("NCZWVUSXPNYMAAAAAA",output.getText());
        });
        System.out.println("M4 live patch panel and reversible transcript passed.");
    }
}
