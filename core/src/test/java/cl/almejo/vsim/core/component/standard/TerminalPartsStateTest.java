package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.BlockHarness;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ParameterProfiles;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.TerminalState;
import cl.almejo.vsim.core.component.VisibleState.UartState;
import cl.almejo.vsim.core.terminal.GlyphCache;
import cl.almejo.vsim.core.terminal.TypingEdit;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The saved state of the Terminal, the Teclado and the UART 16550 («volver atrás», spec §4.2, §4.9): screens with
 * their scrollback, glyph scans, typing queues and registers come back, and a restored screen starts a new byte-log
 * epoch.
 */
class TerminalPartsStateTest {

    private static final int TERMINAL_DATA = 0;
    private static final int TERMINAL_CLOCK = 1;
    private static final int TERMINAL_WRITE_ENABLE = 2;
    private static final int READ_TIME = 10;

    private static final ComponentType TERMINAL = StandardComponentTypes.registry()
            .require(StandardComponentTypes.TERMINAL);
    private static final ComponentType KEYBOARD = StandardComponentTypes.registry()
            .require(StandardComponentTypes.KEYBOARD);
    private static final ComponentType UART = StandardComponentTypes.registry()
            .require(StandardComponentTypes.UART_16550);

    private static BlockHarness terminal(Map<String, Object> extra) {
        Map<String, Object> parameters = new HashMap<>(ParameterProfiles.apply(TERMINAL,
                Map.of(TerminalTypes.ROWS, 2, TerminalTypes.COLUMNS, 10), TerminalTypes.PROFILE_VT));
        parameters.putAll(extra);
        return new BlockHarness(StandardComponentTypes.TERMINAL, parameters).set(TERMINAL_WRITE_ENABLE, 1).settle();
    }

    private static void type(BlockHarness harness, String text) {
        for (byte value : text.getBytes(StandardCharsets.UTF_8)) {
            harness.set(TERMINAL_DATA, value & 0xFF).set(TERMINAL_CLOCK, 0).settle().set(TERMINAL_CLOCK, 1).settle();
        }
    }

    private static TerminalBehavior terminalBehavior(BlockHarness harness) {
        return (TerminalBehavior) harness.engine().terminal("dut").orElseThrow();
    }

    private static String screenText(BlockHarness harness) {
        return ((TerminalState) harness.state()).frame().text().stripTrailing();
    }

    @Test
    void aTerminalRewoundGetsBackItsScreenAndScrollbackInANewByteEpoch() {
        BlockHarness harness = terminal(Map.of());
        type(harness, "uno\r\ndos\r\ntres");
        TerminalBehavior terminal = terminalBehavior(harness);
        BehaviorState saved = terminal.saveState();
        String textThen = screenText(harness);
        long epochThen = terminal.screen().byteLog().epoch();

        type(harness, "\r\ncuatro\r\ncinco");
        terminal.restoreState(saved);

        assertThat(screenText(harness)).isEqualTo(textThen);
        assertThat(terminal.screen().history(10)).hasSize(1);
        assertThat(terminal.screen().byteLog().epoch()).isNotEqualTo(epochThen);
        assertThat(terminal.saveState()).isEqualTo(saved);
    }

    @Test
    void aGlyphScanRewoundInTheMiddleComesBackWithItsQueueAndScanNumber() {
        BlockHarness harness = terminal(Map.of(TerminalTypes.GLYPHS, TerminalTypes.GLYPHS_EXTERNAL,
                TerminalTypes.GLYPH_READ_TIME, READ_TIME));
        type(harness, "HO");
        TerminalBehavior terminal = terminalBehavior(harness);
        harness.engine().rereadTerminalGlyphs("dut");
        harness.advance(3L * READ_TIME);
        BehaviorState saved = terminal.saveState();
        GlyphCache glyphsThen = terminal.glyphs();

        harness.advance(40L * READ_TIME);
        assertThat(terminal.glyphs().size()).isGreaterThan(glyphsThen.size());
        terminal.restoreState(saved);

        assertThat(terminal.glyphs()).isEqualTo(glyphsThen);
        assertThat(terminal.saveState()).isEqualTo(saved);
    }

    @Test
    void aTecladoRewoundGetsBackItsQueueAndItsCursor() {
        KeyboardBehavior keyboard = new KeyboardBehavior(KEYBOARD.resolveParameters(Map.of()));
        QuietContext context = new QuietContext();
        keyboard.initialize(context);
        keyboard.acceptBytes(context, new byte[]{'a'});
        keyboard.acceptBytes(context, new byte[]{'b'});
        keyboard.editTyping(context, TypingEdit.CURSOR_LEFT);
        BehaviorState saved = keyboard.saveState();

        keyboard.acceptBytes(context, new byte[]{'x'});
        keyboard.editTyping(context, TypingEdit.CURSOR_END);
        long versionBefore = ((VisibleState.KeyboardState) keyboard.visibleState()).version();
        keyboard.restoreState(saved);

        VisibleState.KeyboardState shown = (VisibleState.KeyboardState) keyboard.visibleState();
        assertThat(keyboard.contents()).containsExactly((int) 'a', (int) 'b');
        assertThat(shown.cursor()).isEqualTo(1);
        assertThat(shown.version()).isGreaterThan(versionBefore);
        assertThat(keyboard.saveState()).isEqualTo(saved);
    }

    @Test
    void aUartRewoundGetsBackItsRegistersItsQueueAndItsScreen() {
        Map<String, Object> parameters = new HashMap<>(UART.resolveParameters(Map.of(TerminalTypes.ROWS, 4,
                TerminalTypes.COLUMNS, 20)));
        BlockHarness harness = new BlockHarness(StandardComponentTypes.UART_16550, parameters)
                .set(UartPinout.CHIP_SELECT, 1).settle();
        writeRegister(harness, Uart16550Behavior.SCRATCH, 0x5A);
        writeRegister(harness, Uart16550Behavior.RECEIVER_OR_TRANSMITTER, 'h');
        harness.typeText("k");
        Uart16550Behavior uart = (Uart16550Behavior) harness.engine().terminal("dut").orElseThrow();
        BehaviorState saved = uart.saveState();
        UartState shownThen = (UartState) uart.visibleState();

        writeRegister(harness, Uart16550Behavior.SCRATCH, 0x11);
        writeRegister(harness, Uart16550Behavior.LINE_CONTROL, 0x83);
        writeRegister(harness, Uart16550Behavior.RECEIVER_OR_TRANSMITTER, 0x07);
        harness.typeText("zz");
        uart.restoreState(saved);

        UartState shown = (UartState) uart.visibleState();
        assertThat(shown.registers()).isEqualTo(shownThen.registers());
        assertThat(shown.received()).isEqualTo(shownThen.received());
        assertThat(uart.screen().frame().text().stripTrailing()).isEqualTo("h");
        assertThat(uart.saveState()).isEqualTo(saved);
    }

    /** A CPU store: the register's address and the byte, WR for one clock edge. */
    private static void writeRegister(BlockHarness harness, int register, int value) {
        harness.set(UartPinout.ADDRESS, register).set(UartPinout.DATA, value).set(UartPinout.WRITE, 1).settle();
        harness.set(UartPinout.CLOCK, 1).settle().set(UartPinout.CLOCK, 0).settle();
        harness.set(UartPinout.WRITE, 0).settle();
    }

    /** A context whose inputs are all Z and that drops what the behaviour drives or schedules. */
    private static final class QuietContext implements BehaviorContext {
        @Override
        public Value input(int pinIndex) {
            return Value.HIGH_IMPEDANCE;
        }

        @Override
        public void drive(int pinIndex, Value value, long delay) {
            // the queue is what is under test
        }

        @Override
        public void schedule(long delay, Runnable action) {
            // nothing scheduled matters here
        }

        @Override
        public long now() {
            return 0;
        }
    }
}
