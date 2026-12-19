/**
 * The processor of the Game Boy (the SM83) as a pure machine, free of any AWT or Swing type and of the netlist:
 * {@link cl.almejo.vsim.core.computer.sm83.Sm83Core} does one machine cycle per call, with at most one access to its
 * {@link cl.almejo.vsim.core.computer.sm83.Sm83Bus}, and its whole state, even in the middle of an instruction, is
 * one immutable {@link cl.almejo.vsim.core.computer.sm83.Sm83State}. The arithmetic comes from the user's own
 * emulator, OSOM; the execution, one bus access per cycle, is written here.
 */
package cl.almejo.vsim.core.computer.sm83;
