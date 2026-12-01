package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.io.importing.ImportResult;
import cl.almejo.vsim.core.netlist.PinRef;

import java.util.List;
import java.util.Set;

/**
 * An import with what the tests check beside the result: the pins each signal was meant to join (the glue's
 * signals, as the document's pins) and the layout's numbers.
 */
record Imported(ImportResult result, List<Set<PinRef>> intendedNets, VerilogLayout.Statistics statistics) {

    Imported {
        intendedNets = intendedNets.stream().map(Set::copyOf).toList();
    }
}
