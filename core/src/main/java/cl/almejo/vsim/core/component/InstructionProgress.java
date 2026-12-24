package cl.almejo.vsim.core.component;

/**
 * Where a CPU part is in its program, as the buttons on its face and the instruction search read it.
 *
 * @param begun           how many instructions have begun since the start (serving an interrupt counts as one)
 * @param beganAtLastEdge whether the last clock edge the part acted on began an instruction
 * @param stopped         whether the CPU is stopped by a problem and will begin nothing more
 */
public record InstructionProgress(long begun, boolean beganAtLastEdge, boolean stopped) {
}
