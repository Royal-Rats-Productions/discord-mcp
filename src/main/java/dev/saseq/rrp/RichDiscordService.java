package dev.saseq.rrp;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Autowired;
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
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class RichDiscordService {

    private static final String DEFAULT_DISCORD_API_BASE = "https://discord.com/api/v10";
    static final int IS_COMPONENTS_V2_FLAG = 32768; // 1 << 15
    private static final String CLEAR_SENTINEL = "__CLEAR__";
    private static final Pattern SNOWFLAKE_PATTERN = Pattern.compile("^\\d{1,30}$");
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Set<String> NOISY_NESTED_FIELDS = Set.of(
            "proxy_url",
            "proxy_icon_url",
            "placeholder",
            "placeholder_version",
            "content_scan_metadata",
            "content_scan_version"
    );

    private final HttpClient httpClient;
    private final String apiBase;

    @Value("${DISCORD_TOKEN:}")
    private String botToken;

    @Value("${DISCORD_GUILD_ID:}")
    private String defaultGuildId;

    @Autowired
    public RichDiscordService() {
        this(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build(),
                DEFAULT_DISCORD_API_BASE
        );
    }

    RichDiscordService(HttpClient httpClient, String apiBase, String botToken, String defaultGuildId) {
        this(httpClient, apiBase);
        this.botToken = botToken;
        this.defaultGuildId = defaultGuildId;
    }

    private RichDiscordService(HttpClient httpClient, String apiBase) {
        this.httpClient = httpClient;
        this.apiBase = apiBase.endsWith("/") ? apiBase.substring(0, apiBase.length() - 1) : apiBase;
    }

    @Tool(
            name = "send_components_v2",
            description = "Send a Discord Components V2 message (Container type 17, Section type 9, TextDisplay type 10, Thumbnail type 11, MediaGallery type 12, Separator type 14, etc.) with optional local file attachments referenced as attachment://<filename>. Provide either componentsJson or componentsFilePath."
    )
    public String sendComponentsV2(
            @ToolParam(description = "Target Discord channel or thread ID") String channelId,
            @ToolParam(description = "JSON array of Discord Components V2 objects, e.g. [{\"type\":17,\"accent_color\":8545230,\"components\":[{\"type\":10,\"content\":\"Hello\"}]}] (omit if using componentsFilePath)", required = false) String componentsJson,
            @ToolParam(description = "Optional comma-separated local file paths to attach (reference them in components via attachment://<filename>)", required = false) String filePaths,
            @ToolParam(description = "Optional path to a local JSON file containing the Components V2 JSON array (alternative to componentsJson)", required = false) String componentsFilePath
    ) {
        String validChannelId = requireSnowflake(channelId, "channelId");
        String trimmedComponents = resolveComponentsJson(componentsJson, componentsFilePath);
        List<Path> files = parseFilePaths(filePaths);
        String url = apiBase + "/channels/" + validChannelId + "/messages";

        HttpResponse<String> response = executeComponentsV2Request("POST", url, trimmedComponents, files, "sending");
        String messageId = extractTopLevelId(response.body());
        return "Components V2 message sent successfully (HTTP " + response.statusCode()
                + "). Message ID: " + messageId + ", Channel ID: " + validChannelId;
    }

    @Tool(
            name = "edit_components_v2",
            description = "Edit an existing bot-authored Discord Components V2 message in place via PATCH /channels/{channelId}/messages/{messageId} (flags: 32768). Provide either componentsJson or componentsFilePath, plus optional filePaths to upload/replace attachments."
    )
    public String editComponentsV2(
            @ToolParam(description = "Target Discord channel or thread ID") String channelId,
            @ToolParam(description = "ID of the bot-authored message to edit") String messageId,
            @ToolParam(description = "JSON array of Discord Components V2 objects (omit if using componentsFilePath)", required = false) String componentsJson,
            @ToolParam(description = "Optional comma-separated local file paths to upload/replace as attachments (reference them via attachment://<filename>)", required = false) String filePaths,
            @ToolParam(description = "Optional path to a local JSON file containing the Components V2 JSON array (alternative to componentsJson)", required = false) String componentsFilePath
    ) {
        String validChannelId = requireSnowflake(channelId, "channelId");
        String validMessageId = requireSnowflake(messageId, "messageId");
        String trimmedComponents = resolveComponentsJson(componentsJson, componentsFilePath);
        List<Path> files = parseFilePaths(filePaths);
        String url = apiBase + "/channels/" + validChannelId + "/messages/" + validMessageId;

        HttpResponse<String> response = executeComponentsV2Request("PATCH", url, trimmedComponents, files, "editing");
        return "Components V2 message edited successfully (HTTP " + response.statusCode()
                + "). Message ID: " + validMessageId + ", Channel ID: " + validChannelId;
    }

    @Tool(
            name = "pin_message",
            description = "Pin a message in a Discord text, announcement, or thread channel via PUT /channels/{channelId}/pins/{messageId}."
    )
    public String pinMessage(
            @ToolParam(description = "Discord channel or thread ID") String channelId,
            @ToolParam(description = "Discord message ID to pin") String messageId
    ) {
        String validChannelId = requireSnowflake(channelId, "channelId");
        String validMessageId = requireSnowflake(messageId, "messageId");
        String url = apiBase + "/channels/" + validChannelId + "/pins/" + validMessageId;

        HttpResponse<String> response = executeSimpleRequest("PUT", url, "pinning message");
        return "Message pinned successfully (HTTP " + response.statusCode()
                + "). Message ID: " + validMessageId + ", Channel ID: " + validChannelId;
    }

    @Tool(
            name = "unpin_message",
            description = "Unpin a message in a Discord text, announcement, or thread channel via DELETE /channels/{channelId}/pins/{messageId}."
    )
    public String unpinMessage(
            @ToolParam(description = "Discord channel or thread ID") String channelId,
            @ToolParam(description = "Discord message ID to unpin") String messageId
    ) {
        String validChannelId = requireSnowflake(channelId, "channelId");
        String validMessageId = requireSnowflake(messageId, "messageId");
        String url = apiBase + "/channels/" + validChannelId + "/pins/" + validMessageId;

        HttpResponse<String> response = executeSimpleRequest("DELETE", url, "unpinning message");
        return "Message unpinned successfully (HTTP " + response.statusCode()
                + "). Message ID: " + validMessageId + ", Channel ID: " + validChannelId;
    }

    @Tool(
            name = "get_message_raw",
            description = "Fetch Discord API v10 JSON for a single message (including embeds, Components V2 payloads, flags, attachments, author, and webhook_id). Slim by default to save context tokens; set full=true for untouched Discord JSON."
    )
    public String getMessageRaw(
            @ToolParam(description = "Discord channel or thread ID") String channelId,
            @ToolParam(description = "Discord message ID") String messageId,
            @ToolParam(description = "When true, return untouched Discord API JSON; default false strips noisy metadata (collectibles, proxy_url, placeholders, empty arrays)", required = false) Boolean full
    ) {
        String validChannelId = requireSnowflake(channelId, "channelId");
        String validMessageId = requireSnowflake(messageId, "messageId");
        String url = apiBase + "/channels/" + validChannelId + "/messages/" + validMessageId;

        String raw = executeGetRequest(url, "fetching raw message");
        return Boolean.TRUE.equals(full) ? raw : slimRawJson(raw);
    }

    @Tool(
            name = "read_messages_raw",
            description = "Fetch Discord API v10 JSON array of messages from a channel or thread (including embeds, Components V2 payloads, flags, and attachments). Slim by default to save context tokens; set full=true for untouched JSON."
    )
    public String readMessagesRaw(
            @ToolParam(description = "Discord channel or thread ID") String channelId,
            @ToolParam(description = "Number of messages to retrieve (1-100, default 20)", required = false) String count,
            @ToolParam(description = "Message ID to fetch messages before this message", required = false) String before,
            @ToolParam(description = "Message ID to fetch messages after this message", required = false) String after,
            @ToolParam(description = "Message ID to fetch messages around this message", required = false) String around,
            @ToolParam(description = "When true, return untouched Discord API JSON; default false strips noisy metadata to save context tokens", required = false) Boolean full
    ) {
        String validChannelId = requireSnowflake(channelId, "channelId");
        int limit = parseRawLimit(count);

        int cursors = (isProvided(before) ? 1 : 0)
                + (isProvided(after) ? 1 : 0)
                + (isProvided(around) ? 1 : 0);
        if (cursors > 1) {
            throw new IllegalArgumentException("before, after, and around are mutually exclusive; provide only one.");
        }

        StringBuilder url = new StringBuilder(apiBase)
                .append("/channels/")
                .append(validChannelId)
                .append("/messages?limit=")
                .append(limit);

        if (isProvided(before)) {
            url.append("&before=").append(requireSnowflake(before, "before"));
        } else if (isProvided(after)) {
            url.append("&after=").append(requireSnowflake(after, "after"));
        } else if (isProvided(around)) {
            url.append("&around=").append(requireSnowflake(around, "around"));
        }

        String raw = executeGetRequest(url.toString(), "reading raw messages");
        return Boolean.TRUE.equals(full) ? raw : slimRawJson(raw);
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
        resolvedGuildId = requireSnowflake(resolvedGuildId, "guildId");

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
        String url = apiBase + "/guilds/" + resolvedGuildId + "/members/@me";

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

    private HttpResponse<String> executeComponentsV2Request(
            String method,
            String url,
            String trimmedComponents,
            List<Path> files,
            String actionLabel
    ) {
        try {
            HttpResponse<String> response;
            if (files.isEmpty()) {
                String payloadJson = "{\"flags\":" + IS_COMPONENTS_V2_FLAG + ",\"components\":" + trimmedComponents + "}";
                HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(30))
                        .header("Authorization", "Bot " + botToken)
                        .header("Content-Type", "application/json")
                        .method(method, HttpRequest.BodyPublishers.ofString(payloadJson, StandardCharsets.UTF_8))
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
                        .method(method, HttpRequest.BodyPublishers.ofByteArray(body))
                        .build();
                response = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            }

            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return response;
            }
            throw new IllegalStateException("Discord API returned HTTP " + response.statusCode() + ": " + response.body());
        } catch (IOException e) {
            throw new IllegalStateException("Failed while " + actionLabel + " Components V2 message: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while " + actionLabel + " Components V2 message.", e);
        }
    }

    private String executeGetRequest(String url, String actionLabel) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(30))
                    .header("Authorization", "Bot " + botToken)
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return response.body();
            }
            throw new IllegalStateException("Discord API returned HTTP " + response.statusCode() + ": " + response.body());
        } catch (IOException e) {
            throw new IllegalStateException("Failed while " + actionLabel + ": " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while " + actionLabel + ".", e);
        }
    }

    private HttpResponse<String> executeSimpleRequest(String method, String url, String actionLabel) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(30))
                    .header("Authorization", "Bot " + botToken)
                    .method(method, HttpRequest.BodyPublishers.noBody())
                    .build();
            HttpResponse<String> response = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return response;
            }
            throw new IllegalStateException("Discord API returned HTTP " + response.statusCode() + ": " + response.body());
        } catch (IOException e) {
            throw new IllegalStateException("Failed while " + actionLabel + ": " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while " + actionLabel + ".", e);
        }
    }

    static String extractTopLevelId(String jsonBody) {
        if (jsonBody == null || jsonBody.isBlank()) {
            return "unknown";
        }
        try {
            JsonNode root = MAPPER.readTree(jsonBody);
            JsonNode idNode = root.get("id");
            if (idNode != null && idNode.isString() && !idNode.asString().isBlank()) {
                return idNode.asString();
            }
            return "unknown";
        } catch (RuntimeException e) {
            return "unknown";
        }
    }

    static String slimRawJson(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return rawJson;
        }
        try {
            JsonNode root = MAPPER.readTree(rawJson);
            if (root.isArray()) {
                ArrayNode slimArr = MAPPER.createArrayNode();
                for (JsonNode item : root) {
                    slimArr.add(item.isObject() ? slimMessageObject(item) : item);
                }
                return MAPPER.writeValueAsString(slimArr);
            }
            if (root.isObject()) {
                return MAPPER.writeValueAsString(slimMessageObject(root));
            }
            return rawJson;
        } catch (RuntimeException e) {
            return rawJson;
        }
    }

    private static ObjectNode slimMessageObject(JsonNode msg) {
        ObjectNode out = MAPPER.createObjectNode();
        copyIfPresent(msg, out, "id");
        copyIfPresent(msg, out, "channel_id");
        copyIfPresent(msg, out, "timestamp");
        copyIfNonNull(msg, out, "edited_timestamp");
        if (msg.has("flags") && msg.get("flags").asInt(0) != 0) {
            out.set("flags", msg.get("flags"));
        }
        copyIfNonNull(msg, out, "webhook_id");
        if (msg.path("pinned").asBoolean(false)) {
            out.put("pinned", true);
        }
        if (msg.has("author") && msg.get("author").isObject()) {
            JsonNode a = msg.get("author");
            ObjectNode slimAuthor = MAPPER.createObjectNode();
            copyIfPresent(a, slimAuthor, "id");
            copyIfPresent(a, slimAuthor, "username");
            copyIfNonNull(a, slimAuthor, "global_name");
            if (a.path("bot").asBoolean(false)) {
                slimAuthor.put("bot", true);
            }
            out.set("author", slimAuthor);
        }
        String content = msg.path("content").asString("");
        if (!content.isEmpty()) {
            out.put("content", content);
        }
        if (msg.has("embeds") && msg.get("embeds").isArray() && !msg.get("embeds").isEmpty()) {
            out.set("embeds", stripNoisyFields(msg.get("embeds")));
        }
        if (msg.has("components") && msg.get("components").isArray() && !msg.get("components").isEmpty()) {
            out.set("components", stripNoisyFields(msg.get("components")));
        }
        if (msg.has("attachments") && msg.get("attachments").isArray() && !msg.get("attachments").isEmpty()) {
            ArrayNode slimAtt = MAPPER.createArrayNode();
            for (JsonNode att : msg.get("attachments")) {
                if (att.isObject()) {
                    ObjectNode aOut = MAPPER.createObjectNode();
                    copyIfPresent(att, aOut, "id");
                    copyIfPresent(att, aOut, "filename");
                    copyIfPresent(att, aOut, "url");
                    copyIfPresent(att, aOut, "size");
                    copyIfNonNull(att, aOut, "content_type");
                    slimAtt.add(aOut);
                }
            }
            out.set("attachments", slimAtt);
        }
        copyIfNonNull(msg, out, "message_reference");
        return out;
    }

    private static JsonNode stripNoisyFields(JsonNode node) {
        if (node.isObject()) {
            ObjectNode clean = MAPPER.createObjectNode();
            for (var entry : node.properties()) {
                String k = entry.getKey();
                JsonNode v = entry.getValue();
                if (NOISY_NESTED_FIELDS.contains(k)) {
                    continue;
                }
                if ("spoiler".equals(k) && v.isBoolean() && !v.asBoolean()) {
                    continue;
                }
                if ("description".equals(k) && v.isNull()) {
                    continue;
                }
                clean.set(k, stripNoisyFields(v));
            }
            return clean;
        }
        if (node.isArray()) {
            ArrayNode cleanArr = MAPPER.createArrayNode();
            for (JsonNode child : node) {
                cleanArr.add(stripNoisyFields(child));
            }
            return cleanArr;
        }
        return node;
    }

    private static void copyIfPresent(JsonNode src, ObjectNode dst, String field) {
        if (src.has(field)) {
            dst.set(field, src.get(field));
        }
    }

    private static void copyIfNonNull(JsonNode src, ObjectNode dst, String field) {
        if (src.has(field) && !src.get(field).isNull()) {
            dst.set(field, src.get(field));
        }
    }

    static String resolveComponentsJson(String componentsJson, String componentsFilePath) {
        boolean hasInline = isProvided(componentsJson);
        boolean hasFile = isProvided(componentsFilePath);
        if (hasInline && hasFile) {
            throw new IllegalArgumentException("Provide either componentsJson or componentsFilePath, not both.");
        }
        if (!hasInline && !hasFile) {
            throw new IllegalArgumentException("Either componentsJson or componentsFilePath is required.");
        }

        String raw;
        if (hasFile) {
            Path p = Path.of(componentsFilePath.trim());
            if (!Files.isRegularFile(p)) {
                throw new IllegalArgumentException("Components JSON file not found: " + componentsFilePath.trim());
            }
            try {
                raw = Files.readString(p, StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new IllegalStateException("Failed to read components JSON file '" + componentsFilePath.trim() + "': " + e.getMessage(), e);
            }
            if (!raw.isEmpty() && raw.charAt(0) == '\uFEFF') {
                raw = raw.substring(1);
            }
        } else {
            raw = componentsJson;
        }

        String trimmed = raw.trim();
        if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) {
            throw new IllegalArgumentException("Components JSON must be a valid JSON array starting with '[' and ending with ']'.");
        }
        return trimmed;
    }

    static String requireSnowflake(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " is required.");
        }
        String trimmed = value.trim();
        if (!SNOWFLAKE_PATTERN.matcher(trimmed).matches()) {
            throw new IllegalArgumentException(fieldName + " must be a numeric Discord snowflake ID.");
        }
        return trimmed;
    }

    static int parseRawLimit(String count) {
        if (count == null || count.isBlank()) {
            return 20;
        }
        int limit;
        try {
            limit = Integer.parseInt(count.trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("count must be an integer between 1 and 100.");
        }
        if (limit < 1 || limit > 100) {
            throw new IllegalArgumentException("count must be between 1 and 100.");
        }
        return limit;
    }

    private static boolean isProvided(String value) {
        return value != null && !value.isBlank();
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
