/**
 * «Convertir a circuito» (hito 5 of the state machines): a machine's states get codes
 * ({@link cl.almejo.vsim.core.machine.convert.StateCodes}), its arrows become a transition table with the excitation
 * of the chosen flip-flops ({@link cl.almejo.vsim.core.machine.convert.TransitionTable}), the table is minimized (or,
 * one flip-flop per state, read from the arrows), and the result is built as a user component with exactly the
 * machine's pins and checked against the machine by simulation
 * ({@link cl.almejo.vsim.core.machine.convert.MachineConversion}). Headless: no AWT or Swing.
 */
package cl.almejo.vsim.core.machine.convert;
