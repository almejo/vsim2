package cl.almejo.vsim.core.io.verilog;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** A stand-in for Yosys: a {@link ProcessLauncher} whose process says what it is told and may hang until stopped. */
final class FakeYosys implements ProcessLauncher {

    /** What the fake does inside the working directory before it ends (writes the JSON files). */
    @FunctionalInterface
    interface Work {
        void run(List<String> command, Path directory) throws IOException;
    }

    /** One started process. */
    static final class FakeProcess extends Process {
        private final InputStream output;
        private final int exitCode;
        private final CountDownLatch stopped = new CountDownLatch(1);
        private final boolean hangs;
        volatile boolean destroyed;

        FakeProcess(String output, int exitCode, boolean hangs) {
            this.output = hangs ? blockingStream(output, this) : new ByteArrayInputStream(
                    output.getBytes(StandardCharsets.UTF_8));
            this.exitCode = exitCode;
            this.hangs = hangs;
        }

        private static InputStream blockingStream(String text, FakeProcess process) {
            return new InputStream() {
                private final ByteArrayInputStream content = new ByteArrayInputStream(
                        text.getBytes(StandardCharsets.UTF_8));

                @Override
                public int read() {
                    int next = content.read();
                    if (next >= 0) {
                        return next;
                    }
                    try {
                        process.stopped.await();
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                    return -1;
                }
            };
        }

        @Override
        public OutputStream getOutputStream() {
            return OutputStream.nullOutputStream();
        }

        @Override
        public InputStream getInputStream() {
            return output;
        }

        @Override
        public InputStream getErrorStream() {
            return InputStream.nullInputStream();
        }

        @Override
        public int waitFor() throws InterruptedException {
            if (hangs) {
                stopped.await();
            }
            return exitValue();
        }

        @Override
        public boolean waitFor(long timeout, TimeUnit unit) throws InterruptedException {
            return !hangs || stopped.await(timeout, unit);
        }

        @Override
        public int exitValue() {
            if (hangs && !destroyed) {
                throw new IllegalThreadStateException("still running");
            }
            return destroyed ? 143 : exitCode;
        }

        @Override
        public void destroy() {
            destroyed = true;
            stopped.countDown();
        }

        @Override
        public Process destroyForcibly() {
            destroy();
            return this;
        }

        @Override
        public boolean isAlive() {
            return hangs && !destroyed;
        }
    }

    /** Read by a test's other thread too, while the run fills them. */
    final List<List<String>> commands = new CopyOnWriteArrayList<>();
    final List<Path> directories = new CopyOnWriteArrayList<>();
    final List<FakeProcess> processes = new CopyOnWriteArrayList<>();
    private final Work work;
    private final String output;
    private final int exitCode;
    private final boolean hangs;

    FakeYosys(Work work, String output, int exitCode, boolean hangs) {
        this.work = work;
        this.output = output;
        this.exitCode = exitCode;
        this.hangs = hangs;
    }

    /** A Yosys that runs {@code work}, prints {@code output} and ends with {@code exitCode}. */
    static FakeYosys ending(Work work, String output, int exitCode) {
        return new FakeYosys(work, output, exitCode, false);
    }

    /** A Yosys that never ends by itself. */
    static FakeYosys hanging() {
        return new FakeYosys((command, directory) -> { }, "", 0, true);
    }

    /** A Yosys that writes {@code file} in the directory with {@code content}. */
    static Work writing(String file, String content) {
        return (command, directory) -> Files.writeString(directory.resolve(file), content);
    }

    @Override
    public Process start(List<String> command, Path workingDirectory) throws IOException {
        commands.add(command);
        directories.add(workingDirectory);
        work.run(command, workingDirectory);
        FakeProcess process = new FakeProcess(output, exitCode, hangs);
        processes.add(process);
        return process;
    }
}
