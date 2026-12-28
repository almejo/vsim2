package cl.almejo.vsim.mcp;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.locks.LockSupport;

import static org.assertj.core.api.Assertions.assertThat;

/** Telling another VSim from any other program that holds the port. */
class VsimProbeTest {

    private static final long LATE_NANOS = 1_200_000_000L;

    @Test
    void aBusyVsimThatTakesOverASecondToAnswerIsStillAVsim() throws IOException {
        HttpServer busy = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        busy.createContext(VsimProbe.PATH, exchange -> {
            long answerAt = System.nanoTime() + LATE_NANOS;
            while (System.nanoTime() < answerAt) {
                LockSupport.parkNanos(answerAt - System.nanoTime());
            }
            byte[] answer = VsimProbe.ANSWER.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, answer.length);
            exchange.getResponseBody().write(answer);
            exchange.close();
        });
        busy.start();
        try {
            assertThat(VsimProbe.isVsimServer(busy.getAddress().getPort())).isTrue();
        } finally {
            busy.stop(0);
        }
    }
}
