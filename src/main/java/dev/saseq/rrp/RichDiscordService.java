package dev.saseq.rrp;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class RichDiscordService {

    private static final String DISCORD_API_BASE = "https://discord.com/api/v10";
    private static final int IS_COMPONENTS_V2_FLAG = 32768; // 1 << 15
    private static final String CLEAR_SENTINEL = "__CLEAR__";
    private static final Pattern ID_FIELD_PATTERN = Pattern.compile("\"id\"\\s*:\\s*\"(\\d+)\"");

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    @Value("${DISCORD_TOKEN:}")
    private String botToken;

    @Value("${DISCORD_GUILD_ID:}")
    private String defaultGuildId;

    @Tool(
            name = "send_components_v2",
            description = "Send a Discord Components V2 message (Container type 17, Section type 9, TextDisplay type 10, Thumbnail type 11, MediaGallery type 12, Separator type 14, etc.) with optional local file attachments referenced as attachment://<filename>"
    )
    public String sendComponentsV2(
            @ToolParam(description = "Target Discord channel or thread ID") String channelId,
            @ToolParam(description = "JSON array of Discord Components V2 objects, e.g. [{\"type\":17,\"accent_color\":8545230,\"components\":[{\"type\":10,\"content\":\"Hello\"}]}]") String componentsJson,
            @ToolParam(description = "Optional comma-separated local file paths to attach (reference them in components via attachment://<filename>)", required = false) String filePaths
    ) {
        if (channelId == null || channelId.isBlank()) {
            throw new IllegalArgumentException("channelId is required.");
        }
        if (componentsJson == null || componentsJson.isBlank()) {
            throw new IllegalArgumentException("componentsJson is required.");
        }
        String trimmedComponents = componentsJson.trim();
        if (!trimmedComponents.startsWith("[") || !trimmedComponents.endsWith("]")) {
            throw new IllegalArgumentException("componentsJson must be a valid JSON array starting with '[' and ending with ']'.");
        }

        List<Path> files = parseFilePaths(filePaths);
        String url = DISCORD_API_BASE + "/channels/" + channelId.trim() + "/messages";

        try {
            HttpResponse<String> response;
            if (files.isEmpty()) {
                String payloadJson = "{\"flags\":" + IS_COMPONENTS_V2_FLAG + ",\"components\":" + trimmedComponents + "}";
                HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(30))
                        .header("Authorization", "Bot " + botToken)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(payloadJson, StandardCharsets.UTF_8))
                        .build();
                response = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            } else {
                StringBuilder attachmentsJson = new StringBuilder("[");
                for (int i = 0; i < files.size(); i++) {
                    if (i > 0) attachmentsJson.append(",");
                    String name = sanitizeFilename(files.get(i).getFileName().toString());
                    attachmentsJson.append("{\"id\":").append(i)
                            .append(",\"filename\":").append(jsonString(name)).append("}");
                }
                attachmentsJson.append("]");

                String payloadJson = "{\"flags\":" + IS_COMPONENTS_V2_FLAG
                        + ",\"attachments\":" + attachmentsJson
                        + ",\"components\":" + trimmedComponents + "}";

                String boundary = "----DiscordMcpBoundary" + UUID.randomUUID().toString().replace("-", "");
                byte[] body = buildMultipartBody(boundary, payloadJson, files);

                HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(60))
                        .header("Authorization", "Bot " + botToken)
                        .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                        .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                        .build();
                response = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            }

            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                Matcher m = ID_FIELD_PATTERN.matcher(response.body());
                String messageId = m.find() ? m.group(1) : "unknown";
                return "Components V2 message sent successfully (HTTP " + response.statusCode()
                        + "). Message ID: " + messageId + ", Channel ID: " + channelId.trim();
            }
            throw new IllegalStateException("Discord API returned HTTP " + response.statusCode() + ": " + response.body());
        } catch (IOException e) {
            throw new IllegalStateException("Failed to send Components V2 message: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while sending Components V2 message.", e);
        }
    }

    @Tool(
            name = "update_bot_guild_profile",
            description = "Update the bot's per-server profile (nick, bio, avatar, banner) on a specific guild via PATCH /guilds/{guildId}/members/@me. Pass '__CLEAR__' for any field to reset it."
    )
    public String updateBotGuildProfile(
            @ToolParam(description = "Discord server ID (optional if DISCORD_GUILD_ID is set)", required = false) String guildId,
            @ToolParam(description = "Per-server bot nickname (optional; pass '__CLEAR__' to reset)", required = false) String nick,
            @ToolParam(description = "Per-server bot bio / About Me, max 190 chars (optional; pass '__CLEAR__' to reset)", required = false) String bio,
            @ToolParam(description = "Local path to avatar image (.png/.jpg/.webp/.gif) (optional; pass '__CLEAR__' to reset)", required = false) String avatarPath,
            @ToolParam(description = "Local path to banner image (.png/.jpg/.webp/.gif) (optional; pass '__CLEAR__' to reset)", required = false) String bannerPath
    ) {
        String resolvedGuildId = (guildId == null || guildId.isBlank()) ? defaultGuildId : guildId.trim();
        if (resolvedGuildId == null || resolvedGuildId.isBlank()) {
            throw new IllegalArgumentException("guildId is required (DISCORD_GUILD_ID is not set).");
        }

        List<String> fields = new ArrayList<>();
        if (nick != null) {
            fields.add("\"nick\":" + (CLEAR_SENTINEL.equals(nick) ? "null" : jsonString(nick)));
        }
        if (bio != null) {
            if (!CLEAR_SENTINEL.equals(bio) && bio.length() > 190) {
                throw new IllegalArgumentException("bio exceeds Discord's 190-character limit (" + bio.length() + " chars).");
            }
            fields.add("\"bio\":" + (CLEAR_SENTINEL.equals(bio) ? "null" : jsonString(bio)));
        }
        if (avatarPath != null) {
            fields.add("\"avatar\":" + (CLEAR_SENTINEL.equals(avatarPath) ? "null" : jsonString(encodeImageDataUri(avatarPath))));
        }
        if (bannerPath != null) {
            fields.add("\"banner\":" + (CLEAR_SENTINEL.equals(bannerPath) ? "null" : jsonString(encodeImageDataUri(bannerPath))));
        }

        if (fields.isEmpty()) {
            throw new IllegalArgumentException("At least one field (nick, bio, avatarPath, or bannerPath) must be provided.");
        }

        String payload = "{" + String.join(",", fields) + "}";
        String url = DISCORD_API_BASE + "/guilds/" + resolvedGuildId + "/members/@me";

        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(30))
                    .header("Authorization", "Bot " + botToken)
                    .header("Content-Type", "application/json")
                    .method("PATCH", HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return "Bot per-server profile updated successfully on guild " + resolvedGuildId
                        + " (HTTP " + response.statusCode() + ").";
            }
            throw new IllegalStateException("Discord API returned HTTP " + response.statusCode() + ": " + response.body());
        } catch (IOException e) {
            throw new IllegalStateException("Failed to update bot guild profile: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while updating bot guild profile.", e);
        }
    }

    private static List<Path> parseFilePaths(String filePaths) {
        if (filePaths == null || filePaths.isBlank()) {
            return List.of();
        }
        List<Path> paths = new ArrayList<>();
        for (String raw : filePaths.split(",")) {
            String trimmed = raw.trim();
            if (trimmed.isEmpty()) continue;
            Path p = Path.of(trimmed);
            if (!Files.isRegularFile(p)) {
                throw new IllegalArgumentException("Attachment file not found: " + trimmed);
            }
            paths.add(p);
        }
        return paths;
    }

    private static byte[] buildMultipartBody(String boundary, String payloadJson, List<Path> files) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        String crlf = "\r\n";

        out.write(("--" + boundary + crlf).getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Disposition: form-data; name=\"payload_json\"" + crlf).getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Type: application/json; charset=UTF-8" + crlf + crlf).getBytes(StandardCharsets.UTF_8));
        out.write(payloadJson.getBytes(StandardCharsets.UTF_8));
        out.write(crlf.getBytes(StandardCharsets.UTF_8));

        for (int i = 0; i < files.size(); i++) {
            Path file = files.get(i);
            String filename = sanitizeFilename(file.getFileName().toString());
            String mime = detectMimeType(filename);
            out.write(("--" + boundary + crlf).getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Disposition: form-data; name=\"files[" + i + "]\"; filename=\""
                    + filename + "\"" + crlf).getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Type: " + mime + crlf + crlf).getBytes(StandardCharsets.UTF_8));
            out.write(Files.readAllBytes(file));
            out.write(crlf.getBytes(StandardCharsets.UTF_8));
        }

        out.write(("--" + boundary + "--" + crlf).getBytes(StandardCharsets.UTF_8));
        return out.toByteArray();
    }

    private static String encodeImageDataUri(String pathStr) {
        Path p = Path.of(pathStr.trim());
        if (!Files.isRegularFile(p)) {
            throw new IllegalArgumentException("Image file not found: " + pathStr);
        }
        try {
            String mime = detectMimeType(p.getFileName().toString());
            String b64 = Base64.getEncoder().encodeToString(Files.readAllBytes(p));
            return "data:" + mime + ";base64," + b64;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read image file '" + pathStr + "': " + e.getMessage(), e);
        }
    }

    private static String sanitizeFilename(String filename) {
        return filename.replace("\"", "_").replace("\r", "_").replace("\n", "_");
    }

    private static String detectMimeType(String filename) {
        String lower = filename.toLowerCase();
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".txt") || lower.endsWith(".log")) return "text/plain";
        if (lower.endsWith(".json")) return "application/json";
        return "application/octet-stream";
    }

    private static String jsonString(String value) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append("\"");
        return sb.toString();
    }
}
