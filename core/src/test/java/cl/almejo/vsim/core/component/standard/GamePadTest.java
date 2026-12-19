package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinDirection;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.simulation.FlatCircuit;
import cl.almejo.vsim.core.simulation.FlatComponent;
import cl.almejo.vsim.core.simulation.FlatNet;
import cl.almejo.vsim.core.simulation.FlatPinRef;
import cl.almejo.vsim.core.simulation.SimulationEngine;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The game pad («Control de juego»): eight buttons that are 1 while held, as one bus or as eight pins. */
class GamePadTest {

    private static final List<String> BUTTONS = List.of("right", "left", "up", "down", "a", "b", "select", "start");

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();

    private FlatCircuit circuitWith(String output) {
        Map<String, Object> parameters = Map.of(GamePadTypes.OUTPUT, output);
        ComponentType pad = registry.require(StandardComponentTypes.GAME_PAD).specializedFor(parameters);
        List<FlatNet> nets = new ArrayList<>();
        if (output.equals(GamePadTypes.BUS)) {
            nets.add(new FlatNet("buttons", List.of(new FlatPinRef("pad", 0)), 8, false));
        } else {
            for (int index = 0; index < BUTTONS.size(); index++) {
                nets.add(new FlatNet(BUTTONS.get(index), List.of(new FlatPinRef("pad", index)), 1, false));
            }
        }
        // a clock, so that the history has events to go back through
        nets.add(new FlatNet("clock", List.of(new FlatPinRef("k", 0)), 1, false));
        return new FlatCircuit(List.of(new FlatComponent("pad", pad, parameters),
                new FlatComponent("k", registry.require(StandardComponentTypes.CLOCK),
                        Map.of("time-up", 2, "time-down", 3))), nets);
    }

    private SimulationEngine started(String output) {
        SimulationEngine engine = new SimulationEngine();
        engine.update(circuitWith(output));
        engine.runUntil(engine.now());
        return engine;
    }

    @Test
    void itIsAnInputOutputPartWithOneEightBitBusPinByDefault() {
        ComponentType pad = registry.require(StandardComponentTypes.GAME_PAD);

        assertThat(pad.category()).isEqualTo(ComponentCategory.INPUT_OUTPUT);
        assertThat(pad.pins()).hasSize(1);
        assertThat(pad.pin(0).direction()).isEqualTo(PinDirection.OUTPUT);
        assertThat(pad.pin(0).width()).isEqualTo(8);
        assertThat(pad.resolveParameters(Map.of()).get(GamePadTypes.OUTPUT)).isEqualTo(GamePadTypes.BUS);
    }

    @Test
    void withPinsItHasEightOneBitOutputsNamedAfterTheirButtons() {
        ComponentType pad = registry.require(StandardComponentTypes.GAME_PAD)
                .specializedFor(Map.of(GamePadTypes.OUTPUT, GamePadTypes.PINS));

        assertThat(pad.pins()).hasSize(8);
        assertThat(pad.pins().stream().map(pin -> pin.name()).toList()).isEqualTo(BUTTONS);
        assertThat(pad.pins()).allSatisfy(pin -> {
            assertThat(pin.width()).isEqualTo(1);
            assertThat(pin.direction()).isEqualTo(PinDirection.OUTPUT);
        });
    }

    @Test
    void itIsNeverMirrored() {
        assertThat(StandardComponentTypes.isMirrorable(StandardComponentTypes.GAME_PAD)).isFalse();
    }

    @Test
    void anUnknownOutputIsRefused() {
        ComponentType pad = registry.require(StandardComponentTypes.GAME_PAD);

        assertThatThrownBy(() -> pad.specializedFor(Map.of(GamePadTypes.OUTPUT, "nonsense")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theBusHasBitZeroForRightAndBitSevenForStart() {
        SimulationEngine engine = started(GamePadTypes.BUS);
        assertThat(engine.netValue("buttons")).isEqualTo(Value.of(8, 0));

        for (int bit = 0; bit < 8; bit++) {
            engine.setInput("pad", Value.of(8, 1L << bit));
            assertThat(engine.netValue("buttons")).as(BUTTONS.get(bit)).isEqualTo(Value.of(8, 1L << bit));
        }
    }

    @Test
    void severalButtonsCanBeHeldAtOnce() {
        SimulationEngine engine = started(GamePadTypes.BUS);

        engine.setInput("pad", Value.of(8, 0b0001_0101));

        assertThat(engine.netValue("buttons")).isEqualTo(Value.of(8, 0b0001_0101));
        assertThat(engine.snapshot().componentState("pad"))
                .isEqualTo(new VisibleState.SwitchState(Value.of(8, 0b0001_0101)));
    }

    @Test
    void withPinsEachButtonDrivesItsOwnPin() {
        SimulationEngine engine = started(GamePadTypes.PINS);
        assertThat(BUTTONS).allSatisfy(name -> assertThat(engine.netValue(name)).isEqualTo(Value.ZERO));

        engine.setInput("pad", Value.of(8, 0b1000_0010));

        assertThat(engine.netValue("left")).isEqualTo(Value.ONE);
        assertThat(engine.netValue("start")).isEqualTo(Value.ONE);
        assertThat(List.of("right", "up", "down", "a", "b", "select"))
                .allSatisfy(name -> assertThat(engine.netValue(name)).isEqualTo(Value.ZERO));
    }

    @Test
    void aValueOfAnotherWidthIsRefused() {
        SimulationEngine engine = started(GamePadTypes.BUS);

        assertThatThrownBy(() -> engine.setInput("pad", Value.ONE)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aRestartReleasesEveryButtonInBothOutputs() {
        for (String output : List.of(GamePadTypes.BUS, GamePadTypes.PINS)) {
            SimulationEngine engine = started(output);
            engine.setInput("pad", Value.of(8, 0xFF));

            engine.restart(circuitWith(output), Map.of());

            assertThat(engine.snapshot().componentState("pad"))
                    .as(output).isEqualTo(new VisibleState.SwitchState(Value.of(8, 0)));
        }
    }

    @Test
    void goingBackReplaysThePressesAndTheReleases() {
        SimulationEngine engine = started(GamePadTypes.BUS);
        engine.setHistoryEnabled(true, 64L * 1024 * 1024);
        engine.advance(10);
        engine.setInput("pad", Value.of(8, 0b0100_0001));
        engine.advance(10);
        engine.setInput("pad", Value.of(8, 0));
        engine.advance(10);

        while (engine.now() > 15) {
            engine.rewind(RewindKind.EVENT).orElseThrow();
        }

        assertThat(engine.netValue("buttons")).as("back in the press").isEqualTo(Value.of(8, 0b0100_0001));
        engine.advance(30);
        assertThat(engine.netValue("buttons")).as("and forward, the release").isEqualTo(Value.of(8, 0));
    }

    @Test
    void anEditThatDiscardsTheReleaseLetsEveryButtonGo() {
        SimulationEngine engine = started(GamePadTypes.BUS);
        engine.setHistoryEnabled(true, 64L * 1024 * 1024);
        engine.advance(10);
        engine.setInput("pad", Value.of(8, 0b0000_0110));
        engine.advance(10);
        engine.setInput("pad", Value.of(8, 0));
        engine.advance(10);
        while (engine.now() > 15) {
            engine.rewind(RewindKind.EVENT).orElseThrow();
        }
        assertThat(engine.netValue("buttons")).isEqualTo(Value.of(8, 0b0000_0110));

        FlatCircuit plain = circuitWith(GamePadTypes.BUS);
        List<FlatComponent> parts = new ArrayList<>(plain.components());
        parts.add(new FlatComponent("l", registry.require(StandardComponentTypes.LED), Map.of()));
        engine.update(new FlatCircuit(parts, plain.nets()));

        assertThat(engine.snapshot().componentState("pad")).isEqualTo(new VisibleState.SwitchState(Value.of(8, 0)));
    }

    @Test
    void itIsNotInteractiveSoAClickNeverTogglesItsBits() {
        ComponentType pad = registry.require(StandardComponentTypes.GAME_PAD);

        assertThat(pad.createBehavior(Map.of()).isInteractive()).isFalse();
        assertThat(pad.createBehavior(Map.of()).keepsValueOnRestart()).isFalse();
        assertThat(MultiBitLayout.isMultiBit(pad)).as("not drawn as a row of bit cells").isFalse();
    }
}
