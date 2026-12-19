package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.terminal.GlyphCache;
import cl.almejo.vsim.core.terminal.TerminalFrame;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A behaviour with state cannot forget the «volver atrás» contract: every registered component type is driven through
 * random events, saved, driven on and restored, and then it must show what it showed and save what it saved. A type
 * that keeps something it does not put in its {@link Behavior#saveState} fails here.
 */
class BehaviorStateCompletenessTest {

    @Test
    void everyRegisteredTypeRestoresWhatItSaved() {
        List<String> checked = new ArrayList<>();
        List<String> forgotten = new ArrayList<>();
        for (ComponentType type : StandardComponentTypes.registry().all()) {
            if (!canBeBuiltWithDefaults(type)) {
                continue;
            }
            checked.add(type.id());
            if (!restoresWhatItSaved(type)) {
                forgotten.add(type.id());
            }
        }

        assertThat(forgotten).as("types whose restore does not bring back what they saved").isEmpty();
        assertThat(checked).as("the walk really reached the stateful types").contains(StandardComponentTypes.CLOCK,
                StandardComponentTypes.COUNTER, StandardComponentTypes.REGISTER, StandardComponentTypes.LED,
                StandardComponentTypes.TIME_DIAGRAM, StandardComponentTypes.AND,
                StandardComponentTypes.RAM, StandardComponentTypes.KEYBOARD, StandardComponentTypes.TERMINAL,
                StandardComponentTypes.UART_16550, StandardComponentTypes.PIXEL_SCREEN);
    }

    private static boolean canBeBuiltWithDefaults(ComponentType type) {
        try {
            behaviorOf(type);
            return true;
        } catch (RuntimeException exception) {
            // A type that needs parameters nobody gave (a library part): the engine tests cover those.
            return false;
        }
    }

    private static Behavior behaviorOf(ComponentType type) {
        return type.createBehavior(Map.of());
    }

    private static boolean restoresWhatItSaved(ComponentType type) {
        BehaviorDriver driver = new BehaviorDriver(type, Map.of());
        Behavior behavior = driver.behavior();
        driver.defineInputs().randomSteps(11, 80);
        BehaviorState saved = behavior.saveState();
        VisibleState shown = behavior.visibleState();

        driver.randomSteps(12, 80);
        behavior.restoreState(saved);

        return behavior.saveState().equals(saved)
                && withoutVersions(behavior.visibleState()).equals(withoutVersions(shown));
    }

    /**
     * What a visible state shows, without the change counters a reader compares to tell that something changed: a
     * restore moves those forward on purpose (the Teclado's queue version, a Terminal screen's version), so the part's
     * picture, the Terminal window and the frame caches see that it went back. Everything else must be as it was.
     */
    private static Object withoutVersions(VisibleState state) {
        return switch (state) {
            case VisibleState.KeyboardState keyboard -> new VisibleState.KeyboardState(0, keyboard.queue(),
                    keyboard.size(), keyboard.cursor());
            case VisibleState.TerminalState terminal -> shownScreen(terminal);
            case VisibleState.PixelScreenState screen -> List.of(screen.image(), screen.cursorColumn(),
                    screen.cursorRow(), screen.outOfRange(), screen.writes());
            case VisibleState.UartState uart -> List.of(uart.registers(), uart.received(),
                    uart.screen().map(BehaviorStateCompletenessTest::shownScreen));
            default -> state;
        };
    }

    /** A Terminal state compares by version only; this compares the screen it shows instead. */
    private static ShownScreen shownScreen(VisibleState.TerminalState terminal) {
        TerminalFrame frame = terminal.frame();
        return new ShownScreen(terminal.owner(), new TerminalFrame(frame.rows(), frame.columns(), frame.cells(),
                frame.cursorRow(), frame.cursorColumn(), frame.cursorVisible(), frame.lastWritten(),
                frame.lastWrittenSerial(), 0, frame.bellCount(), frame.printedCount(), frame.scrollOrClearCount()),
                terminal.externalGlyphs(), terminal.glyphs());
    }

    /** A Terminal's picture without its version. */
    private record ShownScreen(long owner, TerminalFrame frame, boolean externalGlyphs, GlyphCache glyphs) {
    }
}
