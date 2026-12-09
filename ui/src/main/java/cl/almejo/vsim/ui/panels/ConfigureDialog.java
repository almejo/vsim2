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
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;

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

        JOptionPane pane = new JOptionPane(content, JOptionPane.PLAIN_MESSAGE, JOptionPane.OK_CANCEL_OPTION);
        Window window = owner == null ? null : SwingUtilities.getWindowAncestor(owner);
        JDialog dialog = new JDialog(window, Messages.format("dialog.configure.title",
                Messages.componentName(type, component.parameters())), Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setContentPane(pane);
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        dialog.addWindowListener(WindowEvents.onClosing(() -> pane.setValue(JOptionPane.CLOSED_OPTION)));
        pane.addPropertyChangeListener(JOptionPane.VALUE_PROPERTY,
                event -> choiceMade(pane, dialog, form, error, refusal));
        JButton ok = okButton(pane);
        dialog.getRootPane().setDefaultButton(ok);
        enterPresses(ok, form);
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
        dialog.setMinimumSize(dialog.getSize());
    }

    /** The pane's «Aceptar» button, the one Enter presses. */
    static JButton okButton(JOptionPane pane) {
        String okText = UIManager.getString("OptionPane.okButtonText", pane.getLocale());
        return buttonsIn(pane).filter(button -> button.getText().equals(okText)).findFirst()
                .orElseThrow(() -> new IllegalStateException("The option pane has no OK button"));
    }

    private static Stream<JButton> buttonsIn(Container container) {
        return Arrays.stream(container.getComponents()).flatMap(child -> {
            Stream<JButton> inside = child instanceof Container inner ? buttonsIn(inner) : Stream.empty();
            return child instanceof JButton button ? Stream.concat(Stream.of(button), inside) : inside;
        });
    }

    /**
     * Enter in a one-line field of the form presses {@code ok} at once, even right after typing: a number field would
     * otherwise take the first Enter to commit its own text (OK reads the typed text anyway). The rest of the editors
     * (switches, closed lists, the buttons themselves) leave Enter to the dialog's default button; a multi-line text keeps
     * Enter for its new lines.
     */
    static void enterPresses(JButton ok, Container form) {
        for (java.awt.Component child : form.getComponents()) {
            if (child instanceof JTextField field) {
                field.addKeyListener(new KeyAdapter() {
                    @Override
                    public void keyPressed(KeyEvent event) {
                        if (event.getKeyCode() == KeyEvent.VK_ENTER && event.getModifiersEx() == 0
                                && !inOpenList(field)) {
                            event.consume();
                            ok.doClick(0);
                        }
                    }
                });
            } else if (child instanceof Container inner) {
                enterPresses(ok, inner);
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
