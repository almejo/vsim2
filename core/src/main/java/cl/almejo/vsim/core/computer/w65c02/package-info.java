/**
 * The W65C02S, the 6502 that is still made: a core that does one cycle of {@code PHI2} at a time, each with its access
 * to the bus, written from WDC's datasheet (October 2018). What an instruction does in each cycle is a list of
 * {@link cl.almejo.vsim.core.computer.w65c02.W65c02Step}s, its microprogram. It knows nothing of the simulation: the
 * part joins it to its pins.
 */
package cl.almejo.vsim.core.computer.w65c02;
