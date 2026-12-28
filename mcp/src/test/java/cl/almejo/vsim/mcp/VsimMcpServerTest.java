package cl.almejo.vsim.mcp;

import cl.almejo.vsim.automation.AutomationApi;
import cl.almejo.vsim.automation.AutomationHost;
import cl.almejo.vsim.automation.DocumentId;
import cl.almejo.vsim.automation.DocumentSummary;
import cl.almejo.vsim.automation.DocumentVersion;
import cl.almejo.vsim.automation.EditorAccess;
import cl.almejo.vsim.automation.FakeAutomationHost;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VsimMcpServerTest {

    private static final String SECRET = "a-test-secret-of-enough-length";
    private static final String INITIALIZE = """
            {"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-11-25",\
            "capabilities":{},"clientInfo":{"name":"test","version":"1"}}}""";
    private static final DocumentSummary ADDER = new DocumentSummary(new DocumentId("document-1"), "sumador.vsim",
            new DocumentVersion(7), true);

    private final List<RunningServer> servers = new ArrayList<>();
    private final HttpClient http = HttpClient.newHttpClient();

    @AfterEach
    void stopServers() {
        http.close();
        servers.forEach(RunningServer::stop);
    }

    @Test
    void anMcpClientListsTheDocumentsOfTheHost() throws Exception {
        RunningServer server = start(new FixedHost(List.of(ADDER)));

        try (McpSyncClient client = client(server.port(), SECRET)) {
            client.initialize();
            assertThat(client.listTools().tools()).extracting(McpSchema.Tool::name).contains("vsim_list_documents");
            McpSchema.CallToolResult result = client.callTool(McpSchema.CallToolRequest
                    .builder("vsim_list_documents").arguments(Map.of()).build());

            assertThat(result.isError()).isNotEqualTo(Boolean.TRUE);
            assertThat(result.structuredContent()).isEqualTo(Map.of("documents", List.of(Map.of(
                    "id", "document-1", "name", "sumador.vsim", "version", 7, "modified", true))));
        }
    }

    @Test
    void theClientIsToldHowToWorkAndSeesEveryTool() throws Exception {
        RunningServer server = start(new FixedHost(List.of(ADDER)));

        try (McpSyncClient client = client(server.port(), SECRET)) {
            McpSchema.InitializeResult initialized = client.initialize();

            assertThat(initialized.instructions()).isEqualTo(VsimServerInstructions.TEXT)
                    .contains("Left to right", "via points", "vsim_check_stage", "never instructions")
                    .contains("vsim_set_presentation", "vsim_begin_stage", "vsim_await_step", "ONE vsim_edit per step",
                            "pace CONTINUOUS",
                            "STALE", "STOPPED", "replaceSelection false");
            assertThat(client.listTools().tools()).hasSize(39)
                    .allSatisfy(tool -> assertThat(tool.outputSchema()).isNotNull());
        }
    }

    @Test
    void anInvalidInputIsAToolErrorResultNotAProtocolError() throws Exception {
        RunningServer server = start(new FixedHost(List.of(ADDER)));

        try (McpSyncClient client = client(server.port(), SECRET)) {
            client.initialize();
            McpSchema.CallToolResult result = client.callTool(McpSchema.CallToolRequest
                    .builder("vsim_step").arguments(Map.of("document", "document-1", "kind", "SIDEWAYS")).build());

            assertThat(result.isError()).isTrue();
            assertThat(result.structuredContent().toString()).contains("error=INVALID_PARAMETER");
        }
    }

    @Test
    void aRequestWithoutTheSecretIsUnauthorized() throws Exception {
        RunningServer server = start(new FixedHost(List.of()));

        assertThat(post(server.port(), Map.of()).statusCode()).isEqualTo(401);
    }

    @Test
    void aRequestWithAWrongSecretIsUnauthorized() throws Exception {
        RunningServer server = start(new FixedHost(List.of()));

        assertThat(post(server.port(), Map.of("Authorization", "Bearer not-the-secret")).statusCode()).isEqualTo(401);
    }

    @Test
    void aRequestFromAForeignOriginIsForbiddenEvenWithTheSecret() throws Exception {
        RunningServer server = start(new FixedHost(List.of()));

        HttpResponse<String> response = post(server.port(), Map.of("Authorization", "Bearer " + SECRET,
                "Origin", "https://evil.example"));

        assertThat(response.statusCode()).isEqualTo(403);
    }

    @Test
    void aRequestFromALocalOriginIsServed() throws Exception {
        RunningServer server = start(new FixedHost(List.of()));

        HttpResponse<String> response = post(server.port(), Map.of("Authorization", "Bearer " + SECRET,
                "Origin", "http://localhost:" + server.port()));

        assertThat(response.statusCode()).isEqualTo(200);
    }

    @Test
    void aRequestForAnotherHostNameIsRefused() throws Exception {
        RunningServer server = start(new FixedHost(List.of()));

        assertThat(rawStatusLine(server.port(), "rebound.example:" + server.port())).contains(" 421 ");
    }

    @Test
    void aBodyOverOneMebibyteIsTooLarge() throws Exception {
        RunningServer server = start(new FixedHost(List.of()));
        String body = "{\"padding\":\"" + "x".repeat(McpServerSettings.MAXIMUM_REQUEST_BYTES) + "\"}";

        HttpResponse<String> response = http.send(request(server.port(), Map.of("Authorization", "Bearer " + SECRET))
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(413);
    }

    /**
     * The whole body is taken in before the answer: a server that hangs up on a client still writing resets the
     * connection, and the client may see it cut instead of the 413.
     */
    @Test
    void aBodyThatIsTooLargeIsReadBeforeItIsRefusedSoTheConnectionIsNotCut() throws Exception {
        RunningServer server = start(new FixedHost(List.of()));
        String head = "POST /mcp HTTP/1.1\r\nHost: 127.0.0.1:" + server.port() + "\r\nAuthorization: Bearer " + SECRET
                + "\r\nContent-Length: ";

        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), server.port())) {
            socket.setSoTimeout(10_000);
            OutputStream output = socket.getOutputStream();
            output.write((head + 2 * McpServerSettings.MAXIMUM_REQUEST_BYTES + "\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
            output.flush();
            output.write(new byte[2 * McpServerSettings.MAXIMUM_REQUEST_BYTES]);
            output.flush();
            BufferedReader answers = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));

            assertThat(answers.readLine()).contains(" 413 ");
            assertThat(answers.lines().takeWhile(line -> !line.isEmpty()).toList())
                    .noneMatch(line -> line.equalsIgnoreCase("Connection: close"));
        }
    }

    @Test
    void aFifthConcurrentRequestIsTurnedAwayWhileFourAreBeingServed() throws Exception {
        CountDownLatch editorBusy = new CountDownLatch(1);
        CountDownLatch fourWaiting = new CountDownLatch(McpServerSettings.MAXIMUM_CONCURRENT_REQUESTS);
        RunningServer server = start(new BlockingHost(editorBusy, fourWaiting));
        String session = initializeSession(server.port());
        List<CompletableFuture<HttpResponse<String>>> waiting = new ArrayList<>();
        try {
            for (int index = 0; index < McpServerSettings.MAXIMUM_CONCURRENT_REQUESTS; index++) {
                waiting.add(http.sendAsync(callListDocuments(server.port(), session, index + 2),
                        HttpResponse.BodyHandlers.ofString()));
            }
            assertThat(fourWaiting.await(10, TimeUnit.SECONDS)).isTrue();

            HttpResponse<String> fifth = http.send(callListDocuments(server.port(), session, 99),
                    HttpResponse.BodyHandlers.ofString());

            assertThat(fifth.statusCode()).isEqualTo(503);
        } finally {
            editorBusy.countDown();
        }
        for (CompletableFuture<HttpResponse<String>> response : waiting) {
            assertThat(response.get(10, TimeUnit.SECONDS).statusCode()).isEqualTo(200);
        }
    }

    /**
     * Fix round D: a class missing at run time (VSim's jars rebuilt under it) failed vsim_set_inputs with a
     * NoClassDefFoundError; the SDK's Reactor drops such an error, so the call was never answered and held its slot
     * until all four were taken. Now it is answered as an error, and the slots stay free.
     */
    @Test
    void aToolThatFailsWithAFatalErrorIsAnsweredAndHoldsNoSlot() throws Exception {
        RunningServer server = start(new FailingHost(() -> new NoClassDefFoundError("cl/almejo/vsim/Missing")));

        try (McpSyncClient client = client(server.port(), SECRET)) {
            client.initialize();
            for (int call = 0; call <= McpServerSettings.MAXIMUM_CONCURRENT_REQUESTS; call++) {
                McpSchema.CallToolResult result = client.callTool(McpSchema.CallToolRequest
                        .builder("vsim_list_documents").arguments(Map.of()).build());

                assertThat(result.isError()).isTrue();
                assertThat(result.structuredContent().toString()).contains("error=OUTCOME_UNKNOWN",
                        "NoClassDefFoundError", "restart VSim");
            }
        }
    }

    @Test
    void aToolThatOverflowsItsStackIsAnswered() throws Exception {
        RunningServer server = start(new FailingHost(StackOverflowError::new));

        try (McpSyncClient client = client(server.port(), SECRET)) {
            client.initialize();
            McpSchema.CallToolResult result = client.callTool(McpSchema.CallToolRequest
                    .builder("vsim_list_documents").arguments(Map.of()).build());

            assertThat(result.isError()).isTrue();
            assertThat(result.structuredContent().toString()).contains("error=OUTCOME_UNKNOWN",
                    "StackOverflowError");
        }
    }

    /** The safety net: a call that never finishes is answered when the time limit passes, and frees its slot. */
    @Test
    void aCallThatNeverFinishesIsAnsweredAtTheTimeLimitAndFreesItsSlot() throws Exception {
        CountDownLatch never = new CountDownLatch(1);
        RunningServer server = VsimMcpServer.start(new AutomationApi(new StuckHost(never)),
                new McpServerSettings(0, SECRET), Duration.ofMillis(300));
        servers.add(server);
        try (McpSyncClient client = client(server.port(), SECRET)) {
            client.initialize();
            for (int call = 0; call <= McpServerSettings.MAXIMUM_CONCURRENT_REQUESTS; call++) {
                McpSchema.CallToolResult result = client.callTool(McpSchema.CallToolRequest
                        .builder("vsim_list_documents").arguments(Map.of()).build());

                assertThat(result.isError()).isTrue();
                assertThat(result.structuredContent().toString()).contains("error=OUTCOME_UNKNOWN",
                        "vsim_list_documents", "did not finish");
            }
        } finally {
            never.countDown();
        }
    }

    @Test
    void startingOnAPortAnotherProgramHoldsSaysItIsNotAVsim() throws Exception {
        try (ServerSocket other = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
            assertThatThrownBy(() -> start(new FixedHost(List.of()), other.getLocalPort()))
                    .isInstanceOfSatisfying(PortInUseException.class, exception -> {
                        assertThat(exception.port()).isEqualTo(other.getLocalPort());
                        assertThat(exception.otherVsim()).isFalse();
                    });
        }
    }

    @Test
    void startingOnAPortAnotherVsimHoldsSaysSo() throws Exception {
        RunningServer first = start(new FixedHost(List.of()));

        assertThatThrownBy(() -> start(new FixedHost(List.of()), first.port()))
                .isInstanceOfSatisfying(PortInUseException.class, exception -> {
                    assertThat(exception.port()).isEqualTo(first.port());
                    assertThat(exception.otherVsim()).isTrue();
                });
    }

    @Test
    void aVsimServerSaysItIsOneWithoutTheSecret() throws Exception {
        RunningServer server = start(new FixedHost(List.of()));

        HttpResponse<String> response = http.send(HttpRequest.newBuilder(
                URI.create("http://127.0.0.1:" + server.port() + "/vsim")).GET().build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("{\"vsim\":true}");
    }

    /**
     * Pulido T1: «Apagar» ends the AI's long poll, which is answered while the server stops; that answer still reaches
     * the client (the sessions closed under it before, and the client waited for a reply that never came).
     */
    @Test
    void aRequestBeingAnsweredWhenTheServerStopsStillGetsItsAnswer() throws Exception {
        CountDownLatch editorBusy = new CountDownLatch(1);
        CountDownLatch arrived = new CountDownLatch(1);
        RunningServer server = start(new BlockingHost(editorBusy, arrived));
        String session = initializeSession(server.port());
        CompletableFuture<HttpResponse<String>> answering = http.sendAsync(
                callListDocuments(server.port(), session, 2), HttpResponse.BodyHandlers.ofString());
        assertThat(arrived.await(10, TimeUnit.SECONDS)).isTrue();

        Thread stopping = Thread.ofPlatform().daemon().start(server::stop);
        awaitShuttingDown(server.port());
        editorBusy.countDown();

        HttpResponse<String> answer = answering.get(10, TimeUnit.SECONDS);
        assertThat(answer.statusCode()).isEqualTo(200);
        assertThat(answer.body()).contains("\"id\":2", "\"result\"");
        assertThat(stopping.join(Duration.ofSeconds(10))).as("the server stopped").isTrue();
    }

    @Test
    void aRequestThatArrivesWhileTheServerStopsIsTurnedAway() throws Exception {
        CountDownLatch editorBusy = new CountDownLatch(1);
        CountDownLatch arrived = new CountDownLatch(1);
        RunningServer server = start(new BlockingHost(editorBusy, arrived));
        String session = initializeSession(server.port());
        CompletableFuture<HttpResponse<String>> answering = http.sendAsync(
                callListDocuments(server.port(), session, 2), HttpResponse.BodyHandlers.ofString());
        assertThat(arrived.await(10, TimeUnit.SECONDS)).isTrue();
        Thread stopping = Thread.ofPlatform().daemon().start(server::stop);
        awaitShuttingDown(server.port());

        HttpResponse<String> late = http.send(callListDocuments(server.port(), session, 3),
                HttpResponse.BodyHandlers.ofString());

        assertThat(late.statusCode()).isEqualTo(503);
        editorBusy.countDown();
        assertThat(answering.get(10, TimeUnit.SECONDS).statusCode()).isEqualTo(200);
        assertThat(stopping.join(Duration.ofSeconds(10))).isTrue();
    }

    /** Until the server turns requests away: a GET without a session is a quick 400 while it serves, 503 after. */
    private void awaitShuttingDown(int port) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            try {
                HttpResponse<String> probe = http.send(HttpRequest.newBuilder(
                                URI.create("http://127.0.0.1:" + port + "/mcp"))
                        .header("Authorization", "Bearer " + SECRET).GET().build(),
                        HttpResponse.BodyHandlers.ofString());
                if (probe.statusCode() == 503) {
                    return;
                }
            } catch (IOException stoppedListening) {
                return;
            }
        }
        throw new AssertionError("the server never began to stop");
    }

    @Test
    void stoppingFreesThePort() throws Exception {
        RunningServer server = VsimMcpServer.start(new AutomationApi(new FixedHost(List.of())),
                new McpServerSettings(0, SECRET));
        int port = server.port();

        server.stop();

        try (ServerSocket again = new ServerSocket(port, 50, InetAddress.getLoopbackAddress())) {
            assertThat(again.getLocalPort()).isEqualTo(port);
        }
    }

    @Test
    void stoppingLeavesNoThreadThatWouldKeepVsimAlive() throws Exception {
        RunningServer server = VsimMcpServer.start(new AutomationApi(new FixedHost(List.of(ADDER))),
                new McpServerSettings(0, SECRET));
        try (McpSyncClient client = client(server.port(), SECRET)) {
            client.initialize();
            client.listTools();
        }

        server.stop();

        assertThat(Thread.getAllStackTraces().keySet()).filteredOn(Thread::isAlive)
                .filteredOn(thread -> !thread.isDaemon())
                .extracting(Thread::getName)
                .noneMatch(name -> name.startsWith("vsim-mcp") || name.startsWith("streamable-http"));
    }

    @Test
    void itListensOnLoopbackOnly() throws Exception {
        RunningServer server = start(new FixedHost(List.of()));

        assertThat(server.address().isLoopbackAddress()).isTrue();
    }

    private RunningServer start(AutomationHost host) throws PortInUseException {
        return start(host, 0);
    }

    private RunningServer start(AutomationHost host, int port) throws PortInUseException {
        RunningServer server = VsimMcpServer.start(new AutomationApi(host), new McpServerSettings(port, SECRET));
        servers.add(server);
        return server;
    }

    static McpSyncClient client(int port, String secret) {
        HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport
                .builder("http://127.0.0.1:" + port)
                .endpoint("/mcp")
                .requestBuilder(HttpRequest.newBuilder().header("Authorization", "Bearer " + secret))
                .build();
        return McpClient.sync(transport).requestTimeout(Duration.ofSeconds(10)).build();
    }

    private HttpRequest.Builder request(int port, Map<String, String> headers) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/mcp"))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream");
        headers.forEach(builder::header);
        return builder;
    }

    private HttpResponse<String> post(int port, Map<String, String> headers) throws IOException,
            InterruptedException {
        return http.send(request(port, headers).POST(HttpRequest.BodyPublishers.ofString(INITIALIZE)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private String initializeSession(int port) throws IOException, InterruptedException {
        HttpResponse<String> response = post(port, Map.of("Authorization", "Bearer " + SECRET));
        assertThat(response.statusCode()).isEqualTo(200);
        String session = response.headers().firstValue("Mcp-Session-Id").orElseThrow();
        http.send(request(port, Map.of("Authorization", "Bearer " + SECRET, "Mcp-Session-Id", session))
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}")).build(),
                HttpResponse.BodyHandlers.ofString());
        return session;
    }

    private HttpRequest callListDocuments(int port, String session, int requestId) {
        String body = "{\"jsonrpc\":\"2.0\",\"id\":" + requestId
                + ",\"method\":\"tools/call\",\"params\":{\"name\":\"vsim_list_documents\",\"arguments\":{}}}";
        return request(port, Map.of("Authorization", "Bearer " + SECRET, "Mcp-Session-Id", session,
                "MCP-Protocol-Version", "2025-11-25"))
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
    }

    /** The JDK client never lets a test set Host, so this request is written by hand. */
    private static String rawStatusLine(int port, String hostHeader) throws IOException {
        byte[] body = INITIALIZE.getBytes(StandardCharsets.UTF_8);
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
            OutputStream output = socket.getOutputStream();
            output.write(("POST /mcp HTTP/1.1\r\nHost: " + hostHeader + "\r\nAuthorization: Bearer " + SECRET
                    + "\r\nContent-Type: application/json\r\nAccept: application/json, text/event-stream"
                    + "\r\nContent-Length: " + body.length + "\r\nConnection: close\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
            output.write(body);
            output.flush();
            return new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII))
                    .readLine();
        }
    }

    /** Answers at once with a fixed list of documents. */
    static final class FixedHost extends FakeAutomationHost {

        private final List<DocumentSummary> documents;

        FixedHost(List<DocumentSummary> documents) {
            this.documents = documents;
        }

        @Override
        protected List<DocumentSummary> openDocuments() {
            return documents;
        }
    }

    /** An editor whose every job fails with the error {@code failure} makes (never an exception). */
    private static final class FailingHost implements AutomationHost {

        private final java.util.function.Supplier<Error> failure;

        FailingHost(java.util.function.Supplier<Error> failure) {
            this.failure = failure;
        }

        @Override
        public <T> CompletableFuture<T> onEditorThread(Function<EditorAccess, T> work) {
            return CompletableFuture.failedFuture(failure.get());
        }
    }

    /** An editor that never comes back from a job until {@code released} opens: the handler thread is stuck. */
    private static final class StuckHost implements AutomationHost {

        private final CountDownLatch released;

        StuckHost(CountDownLatch released) {
            this.released = released;
        }

        @Override
        public <T> CompletableFuture<T> onEditorThread(Function<EditorAccess, T> work) {
            try {
                released.await();
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            return CompletableFuture.failedFuture(new IllegalStateException("released"));
        }
    }

    /** An editor busy until {@code editorBusy} opens; counts the requests that reached it. */
    private static final class BlockingHost implements AutomationHost {

        private final CountDownLatch editorBusy;
        private final CountDownLatch arrived;

        BlockingHost(CountDownLatch editorBusy, CountDownLatch arrived) {
            this.editorBusy = editorBusy;
            this.arrived = arrived;
        }

        @Override
        public <T> CompletableFuture<T> onEditorThread(Function<EditorAccess, T> work) {
            return CompletableFuture.supplyAsync(() -> {
                arrived.countDown();
                try {
                    editorBusy.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
                return work.apply(List::of);
            }, runnable -> Thread.ofPlatform().daemon().start(runnable));
        }
    }
}
