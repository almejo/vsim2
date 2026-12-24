package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.Cpu6502State;
import cl.almejo.vsim.core.computer.w65c02.W65c02Access;
import cl.almejo.vsim.core.computer.w65c02.W65c02Disassembler;
import cl.almejo.vsim.core.computer.w65c02.W65c02Mode;
import cl.almejo.vsim.core.computer.w65c02.W65c02Opcode;
import cl.almejo.vsim.core.computer.w65c02.W65c02Operation;
import cl.almejo.vsim.core.computer.w65c02.W65c02State;
import cl.almejo.vsim.core.simulation.Cpu6502Problem;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The words the «CPU 6502 (W65C02S)» says about what it does and what is wrong with it, shared by its drawing, its
 * accessible name and Problemas.
 */
public final class Cpu6502Texts {

    /** A key of the bundles is its prefix and the name of the enum constant (MessagesTest finds a missing one). */
    private static final String MODE_PREFIX = "cpu6502.mode.";
    private static final String SEQUENCE_PREFIX = "cpu6502.sequence.";
    private static final String VECTOR_PREFIX = "cpu6502.vector.";
    private static final String REASON_PREFIX = "cpu6502.reason.";
    private static final String PROBLEM_PREFIX = "cpu6502.problem.";
    private static final String ARROW = " → ";
    private static final String MINUS = "−";
    private static final String UNKNOWN_HIGH_BYTE = "··";
    private static final int WHOLE_ADDRESS = 2;
    private static final int LOW_BYTE = 0xFF;
    /** The instructions without an operand that work on the stack: their address, if any, comes from there. */
    private static final Set<W65c02Operation> STACK_OPERATIONS = Set.of(W65c02Operation.PHA, W65c02Operation.PHP,
            W65c02Operation.PHX, W65c02Operation.PHY, W65c02Operation.PLA, W65c02Operation.PLP, W65c02Operation.PLX,
            W65c02Operation.PLY, W65c02Operation.RTS, W65c02Operation.RTI);

    private Cpu6502Texts() {
    }

    /** {@code value} as four hexadecimal digits: «8003». */
    static String word(int value) {
        return String.format(Locale.ROOT, "%04X", value);
    }

    /** {@code value} as two hexadecimal digits: «A9». */
    static String byteOf(int value) {
        return String.format(Locale.ROOT, "%02X", value);
    }

    /** What the CPU is doing: the instruction as its program writes it, «Reinicio» or the interrupt it serves. */
    static String name(W65c02State state) {
        W65c02State.Kind kind = state.sequence().kind();
        return kind == W65c02State.Kind.INSTRUCTION ? W65c02Disassembler.text(state)
                : Messages.text(SEQUENCE_PREFIX + kind.name());
    }

    /**
     * How the address is found and what is known of it: «absoluto», then «absoluto → ··00» with its low byte, then
     * «absoluto → 6000»; a branch says its jump too («relativo −2 → 800A»).
     */
    static String addressing(W65c02State state) {
        W65c02State.Operands operands = state.operands();
        String how = how(state);
        return switch (operands.addressBytes()) {
            case 0 -> how;
            case WHOLE_ADDRESS -> how + ARROW + word(operands.address());
            default -> how + ARROW + UNKNOWN_HIGH_BYTE + byteOf(operands.address() & LOW_BYTE);
        };
    }

    private static String how(W65c02State state) {
        W65c02State.Kind kind = state.sequence().kind();
        if (kind != W65c02State.Kind.INSTRUCTION) {
            return Messages.text(VECTOR_PREFIX + kind.name());
        }
        W65c02Opcode opcode = W65c02Opcode.of(state.sequence().opcode());
        if (opcode.operation() == W65c02Operation.BRK) {
            return Messages.text("cpu6502.vector.BRK");
        }
        if (STACK_OPERATIONS.contains(opcode.operation())) {
            return Messages.text("cpu6502.mode.stack");
        }
        String mode = Messages.text(MODE_PREFIX + opcode.mode().name());
        int offset = opcode.mode() == W65c02Mode.RELATIVE ? state.operands().first()
                : opcode.mode() == W65c02Mode.ZERO_PAGE_RELATIVE ? state.operands().second()
                : W65c02State.Operands.NOT_READ;
        return offset == W65c02State.Operands.NOT_READ ? mode : mode + " " + signed((byte) offset);
    }

    private static String signed(int offset) {
        return offset < 0 ? MINUS + -offset : "+" + offset;
    }

    /** What the bus did: «RWB=1  8003 → A9» or «RWB=0  6000 ← 48»; a dropped read nobody answered has no byte. */
    static String access(W65c02Access access) {
        String address = word(access.address());
        if (access.kind() == W65c02Access.Kind.WRITE) {
            return Messages.format("cpu6502.bus.write", address, byteOf(access.value()));
        }
        return access.value() == W65c02Access.UNKNOWN ? Messages.format("cpu6502.bus.address", address)
                : Messages.format("cpu6502.bus.read", address, byteOf(access.value()));
    }

    /** What the pins show for the next cycle: a read says only its address, its byte has not come yet. */
    static String announced(W65c02Access next) {
        return next.kind() == W65c02Access.Kind.WRITE ? access(next)
                : Messages.format("cpu6502.bus.address", word(next.address()));
    }

    /** Why the CPU stopped by itself, short, for the instruction panel: «lectura sin respuesta en 9000». */
    static String reason(W65c02State state) {
        return state.problem().map(problem -> Messages.format(REASON_PREFIX + problem.kind().name(),
                word(problem.address()))).orElse("");
    }

    /** The bus let go by BE and the inputs that are not a 0 or a 1, one text each. */
    static List<String> notes(Cpu6502State shown) {
        List<String> notes = new ArrayList<>();
        if (shown.busReleased()) {
            notes.add(Messages.text("cpu6502.face.busReleased"));
        }
        for (String input : shown.undefinedInputs()) {
            notes.add(Messages.format("cpu6502.face.undefined", input));
        }
        return notes;
    }

    /** The sentence of a row of Problemas, about the part called {@code name}. */
    public static String sentence(Cpu6502Problem problem, String name) {
        String where = problem.address() == Cpu6502Problem.NO_ADDRESS ? problem.pin() : word(problem.address());
        return Messages.format(PROBLEM_PREFIX + problem.cause().name(), name, where);
    }
}
