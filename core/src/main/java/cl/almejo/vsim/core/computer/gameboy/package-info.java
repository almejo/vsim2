/**
 * The chips around the Game Boy's processor as pure machines, free of any AWT or Swing type and of the netlist: the
 * address table {@link cl.almejo.vsim.core.computer.gameboy.GameBoyMap} and the video
 * {@link cl.almejo.vsim.core.computer.gameboy.GameBoyVideo}, one machine cycle per call with its whole state one
 * immutable {@link cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState}. The video is adapted from the user's own
 * emulator, OSOM ({@code gpu/GPU.java}), to one machine cycle per clock edge.
 */
package cl.almejo.vsim.core.computer.gameboy;
