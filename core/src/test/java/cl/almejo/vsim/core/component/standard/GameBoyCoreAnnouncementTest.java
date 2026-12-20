package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The part's key claim: what the pins announce after an edge is what the core then does at the next one. The part
 * learns it by running the cycle on a probe bus first; a long program with calls, the CB prefix, a read-modify-write,
 * an interrupt with its IACK and HALT checks it at every edge.
 */
class GameBoyCoreAnnouncementTest {

    /**
     * 0000 LD SP,FFFE · EI · CALL 0020 · SWAP A · LD HL,C000 · LD (HL),A · INC (HL) · BIT 0,(HL) · PUSH BC · POP DE ·
     * HALT · JR -2; 0020 LD A,0F · RET; 0040 (the interrupt) INC A · RETI.
     */
    private static final String PROGRAM = "31 FE FF FB CD 20 00 CB 37 21 00 C0 77 34 CB 46 C5 D1 76 18 FE "
            + "@20 3E 0F C9 @40 3C D9";
    private static final int EDGES = 80;
    private static final int INTERRUPT_REQUESTED_AT_EDGE = 12;
    private static final int INTERRUPT_ENDED_AT_EDGE = 22;

    @Test
    void whatThePinsAnnounceIsWhatTheNextEdgeDoes() {
        GameBoyRig rig = new GameBoyRig(Map.of(), PROGRAM, true);
        Set<String> seen = new HashSet<>();
        boolean interruptServed = false;
        for (int edge = 1; edge <= EDGES; edge++) {
            if (edge == INTERRUPT_REQUESTED_AT_EDGE) {
                rig.set("irq", Value.of(5, 1));
            } else if (edge == INTERRUPT_ENDED_AT_EDGE) {
                rig.set("irq", Value.of(5, 0));
            }
            Announced announced = announcedOn(rig);
            assertThat(announcedOf(rig.shown().next())).as("what the face says follows at edge %d", edge)
                    .isEqualTo(announced.access());
            rig.edge();
            GameBoyCoreState shown = rig.shown();

            assertThat(announcedOf(shown)).as("the access done at edge %d", edge).isEqualTo(announced.access());
            assertThat(shown.interruptTaken()).as("IACK at edge %d", edge).isEqualTo(announced.acknowledged());
            seen.add(shown.access().kind() + (shown.state().instruction().prefixed() ? " CB" : ""));
            interruptServed |= shown.interruptTaken() != 0;
        }

        assertThat(interruptServed).as("the interrupt was served").isTrue();
        assertThat(rig.shown().state().mode()).as("it ended in the HALT").isEqualTo(Sm83State.Mode.HALTED);
        assertThat(seen).as("reads, writes, internal cycles and CB were all there")
                .contains("READ", "WRITE", "NONE", "READ CB");
    }

    /** What the pins say now about the cycle the next edge runs. */
    private record Announced(Sm83Access access, int acknowledged) {
    }

    /** The access done, as the pins can say it: a read's byte only comes with DI, so it is compared as 0. */
    private static Sm83Access announcedOf(GameBoyCoreState shown) {
        return announcedOf(shown.access());
    }

    private static Sm83Access announcedOf(Sm83Access done) {
        return new Sm83Access(done.address(), done.kind() == Sm83Access.Kind.WRITE ? done.value() : 0, done.kind());
    }

    /** The value of a write is on DO; a read's byte is not known until DI answers, so it is compared as 0. */
    private static Announced announcedOn(GameBoyRig rig) {
        int address = (int) rig.net("address").bits();
        Sm83Access.Kind kind = rig.net("read").equals(Value.ONE) ? Sm83Access.Kind.READ
                : rig.net("write").equals(Value.ONE) ? Sm83Access.Kind.WRITE : Sm83Access.Kind.NONE;
        int value = kind == Sm83Access.Kind.WRITE ? (int) rig.net("dataOut").bits() : 0;
        return new Announced(new Sm83Access(address, value, kind), (int) rig.net("iack").bits());
    }
}
