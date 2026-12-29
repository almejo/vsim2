package cl.almejo.vsim.core.bundled.sm83;

import cl.almejo.vsim.core.bundled.GameBoyConsoleExample;
import cl.almejo.vsim.core.component.standard.GameBoyCartridgeTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.StickyColor;
import cl.almejo.vsim.core.document.StickyNote;
import cl.almejo.vsim.core.document.StickyText;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.netlist.PinRef;

/**
 * The «Game Boy por dentro» example of Archivo ▸ Ejemplos: the sheet of «Game Boy» with the CPU made of parts in the
 * place of its core. It is there to be opened level by level, not to be played: it draws about two pictures a second.
 */
public final class GameBoyInsideExample {

    /** The type of the CPU made of parts as a part of the circuit. */
    public static final String PROCESSOR_TYPE = SubcircuitTypes.typeIdOf(Sheet.CPU.id());

    static final String TITLE = "Game Boy por dentro";
    private static final String TRY = """
            Prueba: pulsa ▶ y haz doble clic en la «CPU hecha de piezas»;
            adentro, doble clic en «ALU», y así hasta las compuertas.
            Para ver un juego, haz clic en el «Cartucho» y, en Propiedades,
            pulsa «Abrir archivo…» y elige tu propia ROM (.gb). No viene
            ninguno: mientras esté vacío, Problemas lo avisa.""";
    private static final String ABOUT = """
            La misma Game Boy del ejemplo «Game Boy», pero aquí la CPU no es una pieza de VSim: está hecha de \
            registros, sumadores, memorias y compuertas. El video, el sistema, el sonido y la pantalla siguen siendo \
            piezas.

            Cómo mirar por dentro
            1. Doble clic en la CPU abre su hoja en otra pestaña; doble clic en una de sus cajas baja un nivel más. \
            Con Alt sobre una caja la ves por dentro sin entrar.
            2. Control: en cada ciclo lee una fila del microcódigo, que dice qué hace cada parte.
            3. Registers y Addresses: los registros y las direcciones. ALU: las cuentas, ocho veces «One bit».
            4. Los nombres de adentro están en inglés.

            Es lenta: unos 2 cuadros por segundo, cerca del 3 % de una Game Boy real, porque se simula cada \
            compuerta. Es para mirar, no para jugar; por eso el sonido viene en silencio y sin «Sonido continuo». \
            Para jugar, abre «Game Boy» o «Game Boy con DMG-CPU».""";

    private GameBoyInsideExample() {
    }

    public static CircuitBuilder console() {
        CircuitBuilder builder = GameBoyConsoleExample.circuit(TITLE);
        CircuitEdit edit = PartsCpuFile.convert(builder.document(), builder.registry(), ConsoleTexts.SPANISH);
        updateLinks(builder, edit);
        CircuitDocument document = builder.document();
        document.add(new StickyNote(document.newStickyNoteId(), new GridPoint(9, 146), 62, 38, StickyColor.YELLOW,
                new StickyText(ABOUT), false));
        builder.text(9, 188, TRY);
        return builder;
    }

    /** The joins of the console, as they are now: RST comes from the register and the cartridge's RD from a gate. */
    private static void updateLinks(CircuitBuilder builder, CircuitEdit edit) {
        builder.unlink(pin(edit, StandardComponentTypes.GAME_BOY_CARTRIDGE, GameBoyCartridgeTypes.PIN_RD));
        builder.relink(pin(edit, StandardComponentTypes.PUSH_BUTTON, "out"),
                pin(edit, StandardComponentTypes.REGISTER, "Q"));
        edit.joins().forEach(join -> builder.link(join.getFirst(), join.getLast()));
    }

    private static PinRef pin(CircuitEdit edit, String typeId, String name) {
        return edit.reference(new CircuitEdit.Pin(edit.only(typeId), name));
    }
}
