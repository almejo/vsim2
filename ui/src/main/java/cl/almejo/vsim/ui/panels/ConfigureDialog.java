package cl.almejo.vsim.ui.panels;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.theme.ErrorTextLabel;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Container;
import java.awt.Dialog;
import java.awt.Window;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Modal "Configure…" dialog. An OK with invalid values keeps it open and shows the error under the form.
 * The dialog needs a screen; its decision logic is {@link #acceptChoice}, which is unit-tested.
 */
public final class ConfigureDialog {

    private ConfigureDialog() {
    }

    /**
     * {@code scheme} gives the colours the canvas paints with now, for the colour swatches; {@code refusal} says why
     * the document refuses valid values (empty when it takes them), and OK then keeps the dialog open.
     */
    public static Optional<Map<String, Object>> show(java.awt.Component owner, ComponentType type,
                                                     Component component, Supplier<ColorScheme> scheme,
                                                     Function<Map<String, Object>, Optional<String>> refusal) {
        ParameterForm form = new ParameterForm(type, component.parameters(), scheme);
        JLabel error = newErrorLabel();
        JPanel content = content(form, error);

        OptionPane options = OptionPane.of(content);
        JOptionPane pane = options.pane();
        Window window = owner == null ? null : SwingUtilities.getWindowAncestor(owner);
        JDialog dialog = new JDialog(window, Messages.format("dialog.configure.title",
                Messages.componentName(type, component.parameters())), Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setContentPane(pane);
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        dialog.addWindowListener(WindowEvents.onClosing(() -> pane.setValue(JOptionPane.CLOSED_OPTION)));
        pane.addPropertyChangeListener(JOptionPane.VALUE_PROPERTY,
                event -> choiceMade(pane, dialog, form, error, refusal));
        dialog.getRootPane().setDefaultButton(options.ok());
        enterPresses(options.ok(), form);
        packKeepingEverythingInSight(dialog);
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
        dialog.dispose();
        return isOk(pane.getValue()) && form.hasChanges() ? Optional.of(form.rawValues()) : Optional.empty();
    }

    private static void choiceMade(JOptionPane pane, JDialog dialog, ParameterForm form, JLabel error,
                                   Function<Map<String, Object>, Optional<String>> refusal) {
        Object choice = pane.getValue();
        if (choice == JOptionPane.UNINITIALIZED_VALUE) {
            return;
        }
        if (acceptChoice(choice, form, error, refusal)) {
            dialog.setVisible(false);
        } else {
            pane.setValue(JOptionPane.UNINITIALIZED_VALUE);
            packKeepingEverythingInSight(dialog);
        }
    }

    /**
     * Packs the dialog and makes that size its minimum: shrinking it by hand never hides a field or the OK and Cancel
     * buttons (the user, 2026-12-08). Called again when the error line appears.
     */
    private static void packKeepingEverythingInSight(JDialog dialog) {
        dialog.setMinimumSize(null);
        dialog.pack();
        DialogButtons.fitToScreen(dialog); // the minimum must never be larger than the screen
        dialog.setMinimumSize(dialog.getSize());
    }

    /**
     * The dialog's option pane with its two buttons made here, so the dialog holds its «Aceptar» (the one Enter
     * presses) without looking for it; each button sets the pane's value as the pane's own OK and Cancel would.
     */
    record OptionPane(JOptionPane pane, JButton ok) {

        static OptionPane of(JPanel content) {
            JOptionPane pane = new JOptionPane(content, JOptionPane.PLAIN_MESSAGE, JOptionPane.OK_CANCEL_OPTION);
            JButton ok = choiceButton(pane, "OptionPane.okButtonText", JOptionPane.OK_OPTION);
            JButton cancel = choiceButton(pane, "OptionPane.cancelButtonText", JOptionPane.CANCEL_OPTION);
            pane.setOptions(new Object[] {ok, cancel});
            return new OptionPane(pane, ok);
        }

        private static JButton choiceButton(JOptionPane pane, String textKey, int option) {
            JButton button = new JButton(UIManager.getString(textKey, pane.getLocale()));
            button.addActionListener(event -> pane.setValue(option));
            return button;
        }
    }

    /**
     * Enter in a one-line field of the form presses {@code ok} at once, even right after typing: a number field would
     * otherwise take the first Enter to commit its own text (OK reads the typed text anyway). The rest of the editors
     * (switches, closed lists, the buttons themselves) leave Enter to the dialog's default button; a multi-line text
     * keeps Enter for its new lines. A key listener, not a key binding: it runs before the number field's own Enter
     * binding. ({@code java.awt.Component} is written whole: {@code Component} here is the document's part.)
     */
    static void enterPresses(JButton ok, Container form) {
        for (java.awt.Component child : form.getComponents()) {
            if (child instanceof JTextField field) {
                field.addKeyListener(new EnterPressesOk(field, ok));
            } else if (child instanceof Container inner) {
                enterPresses(ok, inner);
            }
        }
    }

    /** A plain Enter in {@code field} presses {@code ok}, unless the field edits a list whose choices are showing. */
    private static final class EnterPressesOk extends KeyAdapter {

        private final JTextField field;
        private final JButton ok;

        EnterPressesOk(JTextField field, JButton ok) {
            this.field = field;
            this.ok = ok;
        }

        @Override
        public void keyPressed(KeyEvent event) {
            boolean plainEnter = event.getKeyCode() == KeyEvent.VK_ENTER && event.getModifiersEx() == 0;
            if (plainEnter && !inOpenList(field)) {
                event.consume();
                ok.doClick(0);
            }
        }
    }

    /** True when {@code field} edits a list whose choices are showing: there Enter picks the choice. */
    private static boolean inOpenList(JTextField field) {
        return SwingUtilities.getAncestorOfClass(JComboBox.class, field) instanceof JComboBox<?> list
                && list.isPopupVisible();
    }

    /**
     * The dialog's body: the form and, under it, the error line. The part's «Descripción» stays in the Propiedades tab
     * only (the user, 2026-10-31): the dialog is for changing values quickly.
     */
    static JPanel content(ParameterForm form, JLabel error) {
        JPanel content = new JPanel(new BorderLayout(0, 8));
        content.add(form, BorderLayout.NORTH);
        content.add(error, BorderLayout.CENTER);
        return content;
    }

    /** The line under the form that shows why OK did not close the dialog, in the readable error red. */
    static JLabel newErrorLabel() {
        return new ErrorTextLabel(" ");
    }

    /**
     * What a button press or close does: true closes the dialog. An OK with invalid values, or with values the document
     * refuses ({@code refusal} gives why, e.g. {@link PinJoinRefusal}), shows the error in {@code error} and returns
     * false; a valid OK clears it.
     */
    static boolean acceptChoice(Object choice, ParameterForm form, JLabel error,
                                Function<Map<String, Object>, Optional<String>> refusal) {
        if (!isOk(choice)) {
            return true;
        }
        Optional<String> problem = form.validationError().or(() -> refusal.apply(form.rawValues()));
        error.setText(problem.orElse(" "));
        return problem.isEmpty();
    }

    private static boolean isOk(Object choice) {
        return choice instanceof Integer option && option == JOptionPane.OK_OPTION;
    }
}
