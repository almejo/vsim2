/**
 * The RISC-V processor (RV32IMAC) as a pure machine, free of any AWT or Swing type and of the netlist:
 * {@link cl.almejo.vsim.core.computer.riscv.Rv32Core} does one clock edge per call, with at most one access to its
 * {@link cl.almejo.vsim.core.computer.riscv.Rv32Bus}, and its whole state, even in the middle of a load or of an
 * atomic operation, is one immutable {@link cl.almejo.vsim.core.computer.riscv.Rv32State}. Written here from the
 * official RISC-V manual.
 */
package cl.almejo.vsim.core.computer.riscv;
