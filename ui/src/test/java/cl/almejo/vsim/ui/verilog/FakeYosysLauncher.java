package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.ProcessLauncher;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** A Yosys that does what a test tells it: writes files in the working directory and prints something. */
final class FakeYosysLauncher implements ProcessLauncher {

    /** What the fake does in the working directory for one command. */
    @FunctionalInterface
    interface Behaviour {
        /** Returns the text the process prints; the exit code is 0 unless it throws {@link Failing}. */
        String run(List<String> command, Path directory) throws IOException;
    }

    /** Ends the process with a failure exit code and {@code output}. */
    static final class Failing extends IOException {
        private final String output;

        Failing(String output) {
            super(output);
            this.output = output;
        }
    }

    final List<List<String>> commands = new ArrayList<>();
    private final Behaviour behaviour;

    FakeYosysLauncher(Behaviour behaviour) {
        this.behaviour = behaviour;
    }

    @Override
    public synchronized Process start(List<String> command, Path workingDirectory) throws IOException {
        commands.add(command);
        try {
            return ended(behaviour.run(command, workingDirectory), 0);
        } catch (Failing failure) {
            return ended(failure.output, 1);
        }
    }

    private static Process ended(String output, int exitCode) {
        InputStream stream = new ByteArrayInputStream(output.getBytes(StandardCharsets.UTF_8));
        return new Process() {
            @Override
            public OutputStream getOutputStream() {
                return OutputStream.nullOutputStream();
            }

            @Override
            public InputStream getInputStream() {
                return stream;
            }

            @Override
            public InputStream getErrorStream() {
                return InputStream.nullInputStream();
            }

            @Override
            public int waitFor() {
                return exitCode;
            }

            @Override
            public boolean waitFor(long timeout, TimeUnit unit) {
                return true;
            }

            @Override
            public int exitValue() {
                return exitCode;
            }

            @Override
            public void destroy() {
            }
        };
    }
}
