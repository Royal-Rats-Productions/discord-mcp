package dev.saseq.rrp;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RichDiscordServiceTest {

    private HttpServer server;
    private RichDiscordService service;
    private final AtomicReference<String> lastMethod = new AtomicReference<>();
    private final AtomicReference<String> lastUri = new AtomicReference<>();
    private final AtomicReference<String> lastContentType = new AtomicReference<>();
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private final AtomicReference<String> nextResponseBody = new AtomicReference<>("{\"id\":\"999\"}");
    private int nextStatus = 200;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            lastMethod.set(exchange.getRequestMethod());
            lastUri.set(exchange.getRequestURI().toString());
            lastContentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));

            byte[] resp = nextResponseBody.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(nextStatus, resp.length);
            exchange.getResponseBody().write(resp);
            exchange.close();
        });
        server.start();

        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        service = new RichDiscordService(HttpClient.newHttpClient(), baseUrl, "test-token", "111");
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void sendComponentsV2LoadsFromFileWithBom(@TempDir Path tempDir) throws IOException {
        Path jsonFile = tempDir.resolve("container.json");
        Files.writeString(jsonFile, "\uFEFF[{\"type\":17,\"components\":[{\"type\":10,\"content\":\"Hi\"}]}]", StandardCharsets.UTF_8);

        String result = service.sendComponentsV2("123456", null, null, jsonFile.toString());

        assertTrue(result.contains("Message ID: 999"));
        assertEquals("POST", lastMethod.get());
        assertEquals("/channels/123456/messages", lastUri.get());
        assertTrue(lastBody.get().contains("\"flags\":32768"));
        assertTrue(lastBody.get().contains("\"type\":17"));
    }

    @Test
    void editComponentsV2SendsPatchWithFlagsAndComponents(@TempDir Path tempDir) throws IOException {
        Path jsonFile = tempDir.resolve("edited.json");
        Files.writeString(jsonFile, "[{\"type\":17,\"components\":[{\"type\":10,\"content\":\"Updated\"}]}]", StandardCharsets.UTF_8);

        String result = service.editComponentsV2("123456", "789012", null, null, jsonFile.toString());

        assertTrue(result.contains("edited successfully"));
        assertTrue(result.contains("Message ID: 789012"));
        assertEquals("PATCH", lastMethod.get());
        assertEquals("/channels/123456/messages/789012", lastUri.get());
        assertTrue(lastBody.get().contains("\"flags\":32768"));
        assertTrue(lastBody.get().contains("Updated"));
    }

    @Test
    void editComponentsV2SupportsMultipartAttachments(@TempDir Path tempDir) throws IOException {
        Path img = tempDir.resolve("banner.png");
        Files.write(img, new byte[]{1, 2, 3, 4});

        String result = service.editComponentsV2(
                "123456",
                "789012",
                "[{\"type\":17,\"components\":[{\"type\":12,\"items\":[{\"media\":{\"url\":\"attachment://banner.png\"}}]}]}]",
                img.toString(),
                null
        );

        assertTrue(result.contains("edited successfully"));
        assertEquals("PATCH", lastMethod.get());
        assertTrue(lastContentType.get().startsWith("multipart/form-data; boundary="));
        assertTrue(lastBody.get().contains("name=\"payload_json\""));
        assertTrue(lastBody.get().contains("\"filename\":\"banner.png\""));
    }

    @Test
    void getMessageRawReturnsRawDiscordJson() {
        nextResponseBody.set("{\"id\":\"789012\",\"flags\":32768,\"embeds\":[{\"title\":\"Old\"}],\"components\":[{\"type\":17}]}");

        String raw = service.getMessageRaw("123456", "789012");

        assertEquals("GET", lastMethod.get());
        assertEquals("/channels/123456/messages/789012", lastUri.get());
        assertTrue(raw.contains("\"flags\":32768"));
        assertTrue(raw.contains("\"title\":\"Old\""));
    }

    @Test
    void readMessagesRawSupportsLimitAndCursor() {
        nextResponseBody.set("[{\"id\":\"1\"},{\"id\":\"2\"}]");

        String raw = service.readMessagesRaw("123456", "10", "555555", null, null);

        assertEquals("GET", lastMethod.get());
        assertEquals("/channels/123456/messages?limit=10&before=555555", lastUri.get());
        assertEquals("[{\"id\":\"1\"},{\"id\":\"2\"}]", raw);
    }

    @Test
    void validationRejectsInvalidInputs() {
        assertThrows(IllegalArgumentException.class, () ->
                service.sendComponentsV2("123456", "[]", null, "file.json"));
        assertThrows(IllegalArgumentException.class, () ->
                service.sendComponentsV2("123456", null, null, null));
        assertThrows(IllegalArgumentException.class, () ->
                service.editComponentsV2("bad-id", "789", "[]", null, null));
        assertThrows(IllegalArgumentException.class, () ->
                service.readMessagesRaw("123456", "101", null, null, null));
        assertThrows(IllegalArgumentException.class, () ->
                service.readMessagesRaw("123456", "10", "111", "222", null));
    }
}
