package dev.saseq.rrp;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

import java.util.Arrays;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Wraps a {@link ToolCallbackProvider} to enforce server-level write guardrails:
 * <ul>
 *   <li>{@code DISCORD_READ_ONLY=true}: blocks every non-read-only tool across all servers.</li>
 *   <li>{@code DISCORD_WRITABLE_GUILDS=id1,id2}: allows mutating tools only when the target
 *       guild ID (explicit {@code guildId}, resolved from {@code channelId}, or fallback
 *       {@code DISCORD_GUILD_ID}) is in the allowlist.</li>
 * </ul>
 * Fail-closed: any tool not explicitly listed as read-only is treated as mutating.
 */
public class GuardedToolCallbackProvider implements ToolCallbackProvider {

    private static final Set<String> READ_ONLY_TOOLS = Set.of(
            "list_servers",
            "get_server_info",
            "get_server_snapshot",
            "get_audit_log",
            "get_user_id_by_name",
            "get_member_by_id",
            "search_members",
            "read_private_messages",
            "read_messages",
            "read_messages_raw",
            "search_messages",
            "get_message",
            "get_message_raw",
            "get_message_replies",
            "find_channel",
            "list_channels",
            "get_channel_info",
            "find_category",
            "list_channels_in_category",
            "list_webhooks",
            "list_roles",
            "get_bans",
            "list_guild_scheduled_events",
            "get_guild_scheduled_event_users",
            "list_channel_permission_overwrites",
            "list_invites",
            "get_invite_details",
            "list_active_threads",
            "list_threads",
            "get_thread_info",
            "list_forum_channels",
            "get_forum_channel_info",
            "list_forum_tags",
            "list_forum_posts",
            "list_emojis",
            "get_emoji_details"
    );

    private static final Pattern GUILD_ID_PATTERN = Pattern.compile("\"(?:guildId|serverId)\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern CHANNEL_ID_PATTERN = Pattern.compile("\"(?:channelId|forumChannelId)\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern CATEGORY_ID_PATTERN = Pattern.compile("\"categoryId\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern THREAD_ID_PATTERN = Pattern.compile("\"(?:threadId|postId)\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern ROLE_ID_PATTERN = Pattern.compile("\"roleId\"\\s*:\\s*\"([^\"]+)\"");

    private final ToolCallback[] wrappedCallbacks;

    public GuardedToolCallbackProvider(
            ToolCallbackProvider delegate,
            JDA jda,
            String defaultGuildId,
            boolean readOnly,
            String writableGuildsRaw
    ) {
        Set<String> writableGuilds = parseGuildAllowlist(writableGuildsRaw);
        ToolCallback[] original = delegate.getToolCallbacks();
        if (!readOnly && writableGuilds.isEmpty()) {
            this.wrappedCallbacks = original;
            return;
        }
        this.wrappedCallbacks = Arrays.stream(original)
                .map(cb -> (ToolCallback) new GuardedToolCallback(cb, jda, defaultGuildId, readOnly, writableGuilds))
                .toArray(ToolCallback[]::new);
    }

    @Override
    public ToolCallback[] getToolCallbacks() {
        return wrappedCallbacks;
    }

    private static Set<String> parseGuildAllowlist(String raw) {
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    private static class GuardedToolCallback implements ToolCallback {
        private final ToolCallback delegate;
        private final JDA jda;
        private final String defaultGuildId;
        private final boolean readOnly;
        private final Set<String> writableGuilds;

        GuardedToolCallback(
                ToolCallback delegate,
                JDA jda,
                String defaultGuildId,
                boolean readOnly,
                Set<String> writableGuilds
        ) {
            this.delegate = delegate;
            this.jda = jda;
            this.defaultGuildId = defaultGuildId;
            this.readOnly = readOnly;
            this.writableGuilds = writableGuilds;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return delegate.getToolDefinition();
        }

        @Override
        public ToolMetadata getToolMetadata() {
            return delegate.getToolMetadata();
        }

        @Override
        public String call(String toolInput) {
            checkWriteAllowed(toolInput);
            return delegate.call(toolInput);
        }

        @Override
        public String call(String toolInput, ToolContext toolContext) {
            checkWriteAllowed(toolInput);
            return delegate.call(toolInput, toolContext);
        }

        private void checkWriteAllowed(String toolInput) {
            String toolName = delegate.getToolDefinition().name();
            if (READ_ONLY_TOOLS.contains(toolName)) {
                return;
            }
            if (readOnly) {
                throw new IllegalStateException(
                        "Write operation '" + toolName + "' is blocked because DISCORD_READ_ONLY=true."
                );
            }
            if (writableGuilds.isEmpty()) {
                return;
            }

            String targetGuildId = resolveTargetGuildId(toolInput);
            if (targetGuildId == null || targetGuildId.isBlank()) {
                throw new IllegalStateException(
                        "Write operation '" + toolName + "' is blocked: target guild could not be resolved "
                                + "while DISCORD_WRITABLE_GUILDS is active (" + String.join(", ", writableGuilds) + ")."
                );
            }
            if (!writableGuilds.contains(targetGuildId)) {
                throw new IllegalStateException(
                        "Write operation '" + toolName + "' is blocked for guild '" + targetGuildId
                                + "'. Allowed DISCORD_WRITABLE_GUILDS: " + String.join(", ", writableGuilds)
                );
            }
        }

        private String resolveTargetGuildId(String toolInput) {
            if (toolInput != null && !toolInput.isBlank()) {
                Matcher gm = GUILD_ID_PATTERN.matcher(toolInput);
                if (gm.find()) {
                    return gm.group(1).trim();
                }
                Matcher cm = CHANNEL_ID_PATTERN.matcher(toolInput);
                if (cm.find()) {
                    String channelId = cm.group(1).trim();
                    GuildChannel gc = jda.getGuildChannelById(channelId);
                    if (gc != null) {
                        return gc.getGuild().getId();
                    }
                    var tc = jda.getThreadChannelById(channelId);
                    if (tc != null) {
                        return tc.getGuild().getId();
                    }
                    return null;
                }
                Matcher catm = CATEGORY_ID_PATTERN.matcher(toolInput);
                if (catm.find()) {
                    var cat = jda.getCategoryById(catm.group(1).trim());
                    return cat != null ? cat.getGuild().getId() : null;
                }
                Matcher tm = THREAD_ID_PATTERN.matcher(toolInput);
                if (tm.find()) {
                    var tc = jda.getThreadChannelById(tm.group(1).trim());
                    return tc != null ? tc.getGuild().getId() : null;
                }
                Matcher rm = ROLE_ID_PATTERN.matcher(toolInput);
                if (rm.find()) {
                    var role = jda.getRoleById(rm.group(1).trim());
                    return role != null ? role.getGuild().getId() : null;
                }
            }
            return (defaultGuildId != null && !defaultGuildId.isBlank()) ? defaultGuildId.trim() : null;
        }
    }
}
