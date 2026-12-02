package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.YosysFailure;
import cl.almejo.vsim.ui.i18n.Messages;

/** What the user reads for each way running Yosys can fail; the failure's own message is for the log only. */
final class YosysFailureTexts {

    private YosysFailureTexts() {
    }

    /** A short sentence that completes «No pude ejecutar Yosys: …». */
    static String why(YosysFailure.Reason reason) {
        return Messages.text(switch (reason) {
            case NOT_FOUND -> VerilogImportTexts.YOSYS_WHY_NOT_FOUND;
            case TIMEOUT -> VerilogImportTexts.YOSYS_WHY_TIMEOUT;
            case CANCELLED -> VerilogImportTexts.YOSYS_WHY_CANCELLED;
            case IO -> VerilogImportTexts.YOSYS_WHY_IO;
            case REJECTED -> VerilogImportTexts.YOSYS_WHY_REJECTED;
        });
    }
}
