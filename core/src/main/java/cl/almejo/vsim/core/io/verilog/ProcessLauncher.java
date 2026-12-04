package cl.almejo.vsim.core.io.verilog;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** Starts a process; the seam through which tests give {@link YosysRun} a fake Yosys. */
@FunctionalInterface
public interface ProcessLauncher {

    /**
     * Starts {@code command} with {@code workingDirectory} as its working directory. What the process writes (standard
     * output and standard error together) is read from {@link Process#getInputStream()}.
     */
    Process start(List<String> command, Path workingDirectory) throws IOException;

    /** The real one: a {@link ProcessBuilder} that merges the error stream into the output. */
    static ProcessLauncher system() {
        return (command, workingDirectory) -> new ProcessBuilder(command).directory(workingDirectory.toFile())
                .redirectErrorStream(true).start();
    }
}
