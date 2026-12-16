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
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    void sendComponentsV2ExtractsTopLevelMessageIdEvenWhenMediaIdAppearsFirst(@TempDir Path tempDir) throws IOException {
        nextResponseBody.set("{\"type\":0,\"flags\":32768,\"components\":[{\"type\":17,\"id\":1,\"components\":[{\"type\":12,\"id\":2,\"items\":[{\"media\":{\"id\":\"1582694301597565042\"}}]}]}],\"id\":\"1582694301597565040\",\"channel_id\":\"123456\"}");
        Path jsonFile = tempDir.resolve("container.json");
        Files.writeString(jsonFile, "\uFEFF[{\"type\":17,\"components\":[{\"type\":10,\"content\":\"Hi\"}]}]", StandardCharsets.UTF_8);

        String result = service.sendComponentsV2("123456", null, null, jsonFile.toString());

        assertTrue(result.contains("Message ID: 1582694301597565040"));
        assertFalse(result.contains("1582694301597565042"));
        assertEquals("POST", lastMethod.get());
        assertEquals("/channels/123456/messages", lastUri.get());
        assertTrue(lastBody.get().contains("\"flags\":32768"));
        assertTrue(lastBody.get().contains("\"type\":17"));
    }

    @Test
    void pinAndUnpinMessageSendPutAndDelete() {
        nextStatus = 204;
        nextResponseBody.set("");

        String pinResult = service.pinMessage("123456", "789012");
        assertEquals("PUT", lastMethod.get());
        assertEquals("/channels/123456/pins/789012", lastUri.get());
        assertTrue(pinResult.contains("pinned successfully"));

        String unpinResult = service.unpinMessage("123456", "789012");
        assertEquals("DELETE", lastMethod.get());
        assertEquals("/channels/123456/pins/789012", lastUri.get());
        assertTrue(unpinResult.contains("unpinned successfully"));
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
    void getMessageRawSlimsNoisyFieldsByDefaultAndPreservesFullWhenRequested() {
        String noisy = "{\"id\":\"789012\",\"channel_id\":\"123456\",\"content\":\"\",\"mentions\":[],\"tts\":false,\"pinned\":false,\"flags\":32768,\"author\":{\"id\":\"1\",\"username\":\"Bot\",\"bot\":true,\"collectibles\":{\"nameplate\":\"x\"},\"avatar_decoration_data\":null},\"embeds\":[{\"title\":\"Old\",\"image\":{\"url\":\"https://x/a.png\",\"proxy_url\":\"https://proxy/a.png\",\"placeholder\":\"abc\"}}],\"components\":[{\"type\":17,\"spoiler\":false,\"components\":[{\"type\":12,\"items\":[{\"media\":{\"url\":\"https://x/b.png\",\"proxy_url\":\"https://proxy/b.png\",\"content_scan_metadata\":{\"version\":4}},\"description\":null,\"spoiler\":false}]}]}]}";
        nextResponseBody.set(noisy);

        String slim = service.getMessageRaw("123456", "789012", false);
        assertEquals("GET", lastMethod.get());
        assertEquals("/channels/123456/messages/789012", lastUri.get());
        assertTrue(slim.contains("\"flags\":32768"));
        assertTrue(slim.contains("\"title\":\"Old\""));
        assertFalse(slim.contains("collectibles"));
        assertFalse(slim.contains("proxy_url"));
        assertFalse(slim.contains("content_scan_metadata"));
        assertFalse(slim.contains("placeholder"));
        assertFalse(slim.contains("\"mentions\""));

        String full = service.getMessageRaw("123456", "789012", true);
        assertEquals(noisy, full);
    }

    @Test
    void readMessagesRawSupportsLimitAndCursor() {
        nextResponseBody.set("[{\"id\":\"1\",\"content\":\"hello\",\"mentions\":[]},{\"id\":\"2\",\"content\":\"world\",\"mentions\":[]}]");

        String raw = service.readMessagesRaw("123456", "10", "555555", null, null, false);

        assertEquals("GET", lastMethod.get());
        assertEquals("/channels/123456/messages?limit=10&before=555555", lastUri.get());
        assertTrue(raw.contains("\"id\":\"1\""));
        assertFalse(raw.contains("\"mentions\""));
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
                service.readMessagesRaw("123456", "101", null, null, null, false));
        assertThrows(IllegalArgumentException.class, () ->
                service.readMessagesRaw("123456", "10", "111", "222", null, false));
        assertThrows(IllegalArgumentException.class, () ->
                AuditService.parseSnapshotDetail("invalid"));
    }
}
