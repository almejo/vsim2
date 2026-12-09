package cl.almejo.vsim.ui.panels;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.ui.theme.FlatLafInstaller;
import cl.almejo.vsim.ui.theme.ReadableColors;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import java.awt.Component;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class ConfigureDialogTest {

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();

    private static final Function<Map<String, Object>, Optional<String>> NOTHING_REFUSED = values -> Optional.empty();

    private ParameterForm notForm() {
        return new ParameterForm(registry.require(StandardComponentTypes.BUFFER), Map.of());
    }

    private static void typeInto(JSpinner spinner, String text) {
        ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField().setText(text);
    }

    @Test
    void theDialogShowsTheFormWithoutTheDescription() {
        ParameterForm form = new ParameterForm(registry.require(StandardComponentTypes.CLOCK), Map.of());

        JPanel content = ConfigureDialog.content(form, ConfigureDialog.newErrorLabel());

        assertThat(content.getComponents()).contains(form)
                .noneMatch(component -> component instanceof DescriptionBox);
    }

    @Test
    void okWithAnInvalidValueKeepsTheDialogOpenAndShowsTheError() {
        ParameterForm form = notForm();
        typeInto((JSpinner) form.editor("delay"), "0");
        JLabel error = new JLabel(" ");
        assertThat(ConfigureDialog.acceptChoice(JOptionPane.OK_OPTION, form, error, NOTHING_REFUSED)).isFalse();
        assertThat(error.getText()).contains("Retardo");
    }

    @Test
    void okAfterFixingTheValueClosesAndClearsTheError() {
        ParameterForm form = notForm();
        JLabel error = new JLabel(" ");
        typeInto((JSpinner) form.editor("delay"), "0");
        assertThat(ConfigureDialog.acceptChoice(JOptionPane.OK_OPTION, form, error, NOTHING_REFUSED)).isFalse();
        typeInto((JSpinner) form.editor("delay"), "4");
        assertThat(ConfigureDialog.acceptChoice(JOptionPane.OK_OPTION, form, error, NOTHING_REFUSED)).isTrue();
        assertThat(error.getText()).isEqualTo(" ");
        assertThat(form.rawValues()).containsEntry("delay", 4);
    }

    @Test
    void okWithAConstantThatDoesNotFitShowsTheMessageAndStaysOpen() {
        ParameterForm form = new ParameterForm(
                StandardComponentTypes.registry().require(StandardComponentTypes.CONSTANT),
                Map.of("width", 4, "value", "1"));
        ((JTextField) form.editor("value")).setText("0x1F");
        JLabel error = new JLabel(" ");
        assertThat(ConfigureDialog.acceptChoice(JOptionPane.OK_OPTION, form, error, NOTHING_REFUSED)).isFalse();
        assertThat(error.getText()).isEqualTo("No cabe en 4 bits");
    }

    @Test
    void okThatTheDocumentRefusesKeepsTheDialogOpenAndShowsWhy() {
        ParameterForm form = notForm();
        JLabel error = new JLabel(" ");

        assertThat(ConfigureDialog.acceptChoice(JOptionPane.OK_OPTION, form, error,
                values -> Optional.of("El pin b4 quedaría unido"))).isFalse();
        assertThat(error.getText()).isEqualTo("El pin b4 quedaría unido");
    }

    @Test
    void cancelAndCloseAlwaysCloseWithoutValidating() {
        ParameterForm form = notForm();
        typeInto((JSpinner) form.editor("delay"), "0");
        JLabel error = new JLabel(" ");
        assertThat(ConfigureDialog.acceptChoice(JOptionPane.CANCEL_OPTION, form, error, NOTHING_REFUSED)).isTrue();
        assertThat(ConfigureDialog.acceptChoice(JOptionPane.CLOSED_OPTION, form, error, NOTHING_REFUSED)).isTrue();
        assertThat(error.getText()).isEqualTo(" ");
    }

    @Test
    void theErrorLineIsInTheReadableErrorRedOfTheThemeShownNow() throws Exception {
        LookAndFeel previous = UIManager.getLookAndFeel();
        try {
            UIManager.setLookAndFeel(FlatLafInstaller.lookAndFeel("linux", true));
            assertThat(ConfigureDialog.newErrorLabel().getForeground()).isEqualTo(ReadableColors.errorText());
        } finally {
            UIManager.setLookAndFeel(previous);
        }
    }

    private static ConfigureDialog.OptionPane optionsWith(ParameterForm form) {
        return ConfigureDialog.OptionPane.of(ConfigureDialog.content(form, ConfigureDialog.newErrorLabel()));
    }

    /** The options of a dialog around {@code form}, with Enter in its one-line fields wired to «Aceptar». */
    private static ConfigureDialog.OptionPane enterWired(ParameterForm form) {
        ConfigureDialog.OptionPane options = optionsWith(form);
        ConfigureDialog.enterPresses(options.ok(), form);
        return options;
    }

    private static JTextField delayField(ParameterForm form) {
        return ((JSpinner.DefaultEditor) ((JSpinner) form.editor("delay")).getEditor()).getTextField();
    }

    /** Hands the key to the field's listeners (headless, a dispatched key would go to the focus owner, none). */
    private static void pressEnter(Component target, int modifiers) {
        KeyEvent enter = new KeyEvent(target, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), modifiers,
                KeyEvent.VK_ENTER, KeyEvent.CHAR_UNDEFINED);
        for (KeyListener listener : target.getKeyListeners()) {
            listener.keyPressed(enter);
        }
    }

    @Test
    void theOkButtonAcceptsAndTheOtherCancels() {
        ConfigureDialog.OptionPane options = optionsWith(notForm());
        options.ok().doClick(0);
        assertThat(options.pane().getValue()).isEqualTo(JOptionPane.OK_OPTION);

        ConfigureDialog.OptionPane other = optionsWith(notForm());
        ((JButton) other.pane().getOptions()[1]).doClick(0);
        assertThat(other.pane().getValue()).isEqualTo(JOptionPane.CANCEL_OPTION);
    }

    @Test
    void enterInANumberJustTypedAcceptsTheDialogAtOnce() {
        ParameterForm form = notForm();
        ConfigureDialog.OptionPane options = enterWired(form);
        delayField(form).setText("7");

        pressEnter(delayField(form), 0);

        assertThat(options.pane().getValue()).isEqualTo(JOptionPane.OK_OPTION);
        assertThat(form.rawValues()).containsEntry("delay", 7);
    }

    @Test
    void enterWithAModifierDoesNotAccept() {
        ParameterForm form = notForm();
        ConfigureDialog.OptionPane options = enterWired(form);

        pressEnter(delayField(form), InputEvent.SHIFT_DOWN_MASK);

        assertThat(options.pane().getValue()).isEqualTo(JOptionPane.UNINITIALIZED_VALUE);
    }
}
