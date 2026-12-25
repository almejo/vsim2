package cl.almejo.vsim.core.computer.riscv;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The addresses and official names of the control and status registers, and which ones this processor has. */
public final class Rv32Csr {

    public static final int MSTATUS = 0x300;
    public static final int MISA = 0x301;
    public static final int MIE = 0x304;
    public static final int MTVEC = 0x305;
    public static final int MCOUNTEREN = 0x306;
    public static final int MENVCFG = 0x30A;
    public static final int MSTATUSH = 0x310;
    public static final int MENVCFGH = 0x31A;
    public static final int MSCRATCH = 0x340;
    public static final int MEPC = 0x341;
    public static final int MCAUSE = 0x342;
    public static final int MTVAL = 0x343;
    public static final int MIP = 0x344;
    public static final int MCYCLE = 0xB00;
    public static final int MINSTRET = 0xB02;
    public static final int MCYCLEH = 0xB80;
    public static final int MINSTRETH = 0xB82;
    public static final int CYCLE = 0xC00;
    public static final int TIME = 0xC01;
    public static final int INSTRET = 0xC02;
    public static final int CYCLEH = 0xC80;
    public static final int TIMEH = 0xC81;
    public static final int INSTRETH = 0xC82;
    public static final int MVENDORID = 0xF11;
    public static final int MARCHID = 0xF12;
    public static final int MIMPID = 0xF13;
    public static final int MHARTID = 0xF14;
    public static final int MCONFIGPTR = 0xF15;

    /** The addresses have 12 bits. */
    private static final int ADDRESSES = 0x1000;
    private static final int FIRST_EVENT_COUNTER = 3;
    private static final int LAST_EVENT_COUNTER = 31;
    private static final int EVENT_COUNTERS = 0xB00;
    private static final int EVENT_COUNTERS_HIGH = 0xB80;
    private static final int EVENTS = 0x320;

    private static final String[] NAMES = names();
    private static final List<Integer> IMPLEMENTED = implemented();

    private Rv32Csr() {
    }

    private static String[] names() {
        String[] names = new String[ADDRESSES];
        names[MSTATUS] = "mstatus";
        names[MISA] = "misa";
        names[MIE] = "mie";
        names[MTVEC] = "mtvec";
        names[MCOUNTEREN] = "mcounteren";
        names[MENVCFG] = "menvcfg";
        names[MSTATUSH] = "mstatush";
        names[MENVCFGH] = "menvcfgh";
        names[MSCRATCH] = "mscratch";
        names[MEPC] = "mepc";
        names[MCAUSE] = "mcause";
        names[MTVAL] = "mtval";
        names[MIP] = "mip";
        names[MCYCLE] = "mcycle";
        names[MINSTRET] = "minstret";
        names[MCYCLEH] = "mcycleh";
        names[MINSTRETH] = "minstreth";
        names[CYCLE] = "cycle";
        names[TIME] = "time";
        names[INSTRET] = "instret";
        names[CYCLEH] = "cycleh";
        names[TIMEH] = "timeh";
        names[INSTRETH] = "instreth";
        names[MVENDORID] = "mvendorid";
        names[MARCHID] = "marchid";
        names[MIMPID] = "mimpid";
        names[MHARTID] = "mhartid";
        names[MCONFIGPTR] = "mconfigptr";
        for (int counter = FIRST_EVENT_COUNTER; counter <= LAST_EVENT_COUNTER; counter++) {
            names[EVENT_COUNTERS + counter] = "mhpmcounter" + counter;
            names[EVENT_COUNTERS_HIGH + counter] = "mhpmcounter" + counter + "h";
            names[EVENTS + counter] = "mhpmevent" + counter;
        }
        return names;
    }

    private static List<Integer> implemented() {
        List<Integer> addresses = new ArrayList<>();
        for (int address = 0; address < ADDRESSES; address++) {
            if (exists(address)) {
                addresses.add(address);
            }
        }
        return Collections.unmodifiableList(addresses);
    }

    /**
     * Whether this processor has the register: using any other is an illegal instruction. {@code time} has a name but
     * is not here, as the manual allows: programs read the timer in the memory.
     */
    public static boolean exists(int address) {
        return NAMES[address] != null && address != TIME && address != TIMEH;
    }

    /** The addresses of every register this processor has, in order. */
    public static List<Integer> addresses() {
        return IMPLEMENTED;
    }

    /** Whether it is one of the counters of events or what one counts: here they only read 0. */
    public static boolean isEventCounter(int address) {
        int counter = address & LAST_EVENT_COUNTER;
        int group = address - counter;
        return counter >= FIRST_EVENT_COUNTER
                && (group == EVENT_COUNTERS || group == EVENT_COUNTERS_HIGH || group == EVENTS);
    }

    /** The official name of the register, or its address in hexadecimal when it has none here. */
    public static String name(int address) {
        String name = NAMES[address];
        return name == null ? Rv32Disassembler.hexadecimal(address) : name;
    }
}
