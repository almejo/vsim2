package cl.almejo.vsim.core.bundled.sm83;

import java.util.Map;

/**
 * What is written on the console's sheet once the CPU made of parts is in it, in one language. The sheets inside the
 * CPU are always in English.
 *
 * @param labels            the labels the console already has, by the Spanish one, when they change
 * @param processor         the label of the CPU
 * @param startRom          the label of the {@link StartRom}
 * @param startSelected     the label of the gate that opens it
 * @param cartridgeSelected the label of the gate that opens the cartridge
 * @param startNote         the text that explains the start
 * @param resetRegister     the label of the {@link ResetRegister}
 */
record ConsoleTexts(Map<String, String> labels, String processor, String startRom, String startSelected,
                    String cartridgeSelected, String startNote, String resetRegister) {

    static final ConsoleTexts ENGLISH = new ConsoleTexts(
            Map.of("Reloj", "Clock", "Reinicio", "Reset", "Sistema", "System", "Pantalla", "Screen",
                    "Control", "Game pad", "RAM de trabajo", "Work RAM", "Sonido", "Sound", "Cartucho", "Cartridge"),
            Sheet.CPU.title(), "Start ROM", "the start's", "the cartridge's", """
            At 0000–00FF the Start ROM answers, not the cartridge, while BIOS is 1. Its program leaves the registers as
            the real start does and writes FF50: BIOS falls to 0 and the cartridge takes over at 0100.
            Do you have a BIOS of your own? Load its file into this ROM: nothing else changes.""", "Reset with CLK");

    static final ConsoleTexts SPANISH = new ConsoleTexts(Map.of(), "CPU hecha de piezas", "ROM de arranque",
            "el arranque", "el cartucho", """
            En 0000–00FF contesta la ROM de arranque, no el cartucho, mientras BIOS vale 1. Su programa deja los
            registros como el arranque real y escribe en FF50: BIOS baja a 0 y el cartucho sigue desde 0100.
            ¿Tienes una BIOS propia? Carga su archivo en esta ROM: nada más cambia.""", "Reinicio con CLK");
}
