package dev.saseq.rrp;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.audit.ActionType;
import net.dv8tion.jda.api.audit.AuditLogChange;
import net.dv8tion.jda.api.audit.AuditLogEntry;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.PermissionOverride;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.concrete.Category;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;
import net.dv8tion.jda.api.entities.channel.attribute.IPermissionContainer;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class AuditService {

    private static final EnumSet<Permission> KEY_PERMISSIONS = EnumSet.of(
            Permission.ADMINISTRATOR,
            Permission.MANAGE_SERVER,
            Permission.MANAGE_ROLES,
            Permission.MANAGE_CHANNEL,
            Permission.MANAGE_PERMISSIONS,
            Permission.MANAGE_WEBHOOKS,
            Permission.BAN_MEMBERS,
            Permission.KICK_MEMBERS,
            Permission.MODERATE_MEMBERS,
            Permission.MESSAGE_MANAGE,
            Permission.MESSAGE_MENTION_EVERYONE,
            Permission.VIEW_AUDIT_LOGS
    );

    private static final EnumSet<Permission> COMPACT_OVERWRITE_PERMISSIONS = EnumSet.of(
            Permission.VIEW_CHANNEL,
            Permission.MESSAGE_SEND,
            Permission.MESSAGE_SEND_IN_THREADS,
            Permission.MESSAGE_HISTORY,
            Permission.MESSAGE_ATTACH_FILES,
            Permission.MESSAGE_EMBED_LINKS,
            Permission.USE_APPLICATION_COMMANDS,
            Permission.VOICE_CONNECT,
            Permission.VOICE_SPEAK,
            Permission.ADMINISTRATOR,
            Permission.MANAGE_CHANNEL,
            Permission.MANAGE_PERMISSIONS,
            Permission.MANAGE_WEBHOOKS,
            Permission.MESSAGE_MANAGE,
            Permission.MESSAGE_MENTION_EVERYONE
    );

    private final JDA jda;

    @Value("${DISCORD_GUILD_ID:}")
    private String defaultGuildId;

    public AuditService(JDA jda) {
        this.jda = jda;
    }

    private Guild resolveGuild(String guildId) {
        String id = (guildId == null || guildId.isBlank()) ? defaultGuildId : guildId.trim();
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("guildId is required (DISCORD_GUILD_ID is not set).");
        }
        Guild guild = jda.getGuildById(id);
        if (guild == null) {
            throw new IllegalArgumentException("Discord server not found by guildId: " + id);
        }
        return guild;
    }

    @Tool(
            name = "list_servers",
            description = "List all Discord servers (guilds) that the bot is currently a member of"
    )
    public String listServers() {
        List<Guild> guilds = jda.getGuilds().stream()
                .sorted(Comparator.comparing(Guild::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();

        if (guilds.isEmpty()) {
            return "Bot is not a member of any Discord servers.";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("Retrieved ").append(guilds.size()).append(" server(s):\n");
        for (Guild guild : guilds) {
            boolean isDefault = defaultGuildId != null && defaultGuildId.equals(guild.getId());
            sb.append("- ")
                    .append(guild.getName())
                    .append(" (ID: ").append(guild.getId()).append(")")
                    .append(" | Members: ").append(guild.getMemberCount());
            if (isDefault) {
                sb.append(" [DEFAULT]");
            }
            sb.append("\n");
        }
        return sb.toString().trim();
    }

    @Tool(
            name = "get_server_snapshot",
            description = "Export a structural snapshot of a Discord server in one call: metadata, roles, categories, channels, and permission overwrites. detail='compact' (default) trims default flags and deduplicates category overwrites (~8-10x fewer tokens); use detail='structure' (no overwrites) or detail='full'."
    )
    public String getServerSnapshot(
            @ToolParam(description = "Discord server ID (optional if DISCORD_GUILD_ID is set)", required = false) String guildId,
            @ToolParam(description = "Output verbosity: 'compact' (default, key overwrites & deduplicated), 'structure' (channels/roles only, no overwrites), or 'full' (every raw permission)", required = false) String detail
    ) {
        Guild guild = resolveGuild(guildId);
        String mode = parseSnapshotDetail(detail);
        boolean fullMode = "full".equals(mode);
        boolean includeOverwrites = !"structure".equals(mode);

        Member owner = guild.retrieveOwner().complete();

        StringBuilder sb = new StringBuilder();
        sb.append("# Server Snapshot: ").append(guild.getName()).append(" [").append(mode).append("]\n");
        sb.append("- ID: `").append(guild.getId()).append("`\n");
        sb.append("- Owner: ").append(owner != null ? owner.getUser().getName() + " (`" + owner.getId() + "`)" : "unknown").append("\n");
        sb.append("- Members: ").append(guild.getMemberCount())
                .append(" | Boosts: ").append(guild.getBoostCount())
                .append(" (").append(guild.getBoostTier()).append(")\n\n");

        // Roles
        List<Role> roles = guild.getRoles().stream()
                .sorted(Comparator.comparingInt(Role::getPosition).reversed())
                .toList();
        sb.append("## Roles (").append(roles.size()).append(")\n");
        for (Role role : roles) {
            String colorHex = role.getColorRaw() == Role.DEFAULT_COLOR_RAW
                    ? "none"
                    : String.format("#%06X", role.getColorRaw() & 0xFFFFFF);
            String keyPerms = role.getPermissions().stream()
                    .filter(KEY_PERMISSIONS::contains)
                    .map(Permission::getName)
                    .collect(Collectors.joining(", "));
            sb.append("- [pos ").append(role.getPosition()).append("] **").append(role.getName())
                    .append("** (`").append(role.getId()).append("`)");
            if (fullMode) {
                sb.append(" | color=").append(colorHex)
                        .append(" | hoist=").append(role.isHoisted())
                        .append(" | mention=").append(role.isMentionable())
                        .append(" | rawPerms=").append(role.getPermissionsRaw());
            } else {
                if (!"none".equals(colorHex)) sb.append(" | ").append(colorHex);
                if (role.isHoisted()) sb.append(" | hoist");
                if (role.isMentionable()) sb.append(" | mention");
            }
            if (!keyPerms.isEmpty()) {
                sb.append(" | key=[").append(keyPerms).append("]");
            }
            sb.append("\n");
        }
        sb.append("\n");

        // Uncategorized channels
        List<GuildChannel> uncategorized = guild.getChannels(false).stream()
                .filter(ch -> !(ch instanceof Category))
                .filter(ch -> !(ch instanceof net.dv8tion.jda.api.entities.channel.attribute.ICategorizableChannel catCh)
                        || catCh.getParentCategory() == null)
                .toList();

        sb.append(includeOverwrites ? "## Channels & Permission Overwrites\n" : "## Channels\n");
        if (!uncategorized.isEmpty()) {
            sb.append("### (No Category)\n");
            for (GuildChannel ch : uncategorized) {
                appendChannelLine(sb, ch, null, "  ", includeOverwrites, fullMode);
            }
        }

        // Categories + child channels
        for (Category category : guild.getCategories()) {
            sb.append("### Category: ").append(category.getName())
                    .append(" (`").append(category.getId()).append("`)\n");
            if (includeOverwrites) {
                appendOverwrites(sb, category, null, "  ", fullMode);
            }
            for (GuildChannel child : category.getChannels()) {
                appendChannelLine(sb, child, category, "  ", includeOverwrites, fullMode);
            }
        }

        return sb.toString().trim();
    }

    static String parseSnapshotDetail(String detail) {
        if (detail == null || detail.isBlank()) {
            return "compact";
        }
        String normalized = detail.trim().toLowerCase();
        return switch (normalized) {
            case "compact", "structure", "full" -> normalized;
            default -> throw new IllegalArgumentException(
                    "Unknown detail mode '" + detail + "'. Supported values: compact, structure, full.");
        };
    }

    private void appendChannelLine(
            StringBuilder sb,
            GuildChannel ch,
            Category parentCategory,
            String indent,
            boolean includeOverwrites,
            boolean fullMode
    ) {
        sb.append(indent).append("- [").append(ch.getType().name()).append("] ")
                .append(ch.getName()).append(" (`").append(ch.getId()).append("`)\n");
        if (includeOverwrites && ch instanceof IPermissionContainer permContainer) {
            appendOverwrites(sb, permContainer, parentCategory, indent + "  ", fullMode);
        }
    }

    private void appendOverwrites(
            StringBuilder sb,
            IPermissionContainer container,
            Category parentCategory,
            String indent,
            boolean fullMode
    ) {
        List<PermissionOverride> overrides = container.getPermissionOverrides();
        if (overrides.isEmpty()) {
            return;
        }
        if (!fullMode && parentCategory != null && hasIdenticalOverwrites(overrides, parentCategory.getPermissionOverrides())) {
            sb.append(indent).append("• (same overwrites as category)\n");
            return;
        }
        for (PermissionOverride po : overrides) {
            String target;
            if (po.isRoleOverride()) {
                Role r = po.getRole();
                target = "Role:" + (r != null ? r.getName() : po.getId()) + " (`" + po.getId() + "`)";
            } else {
                Member m = po.getMember();
                target = "Member:" + (m != null ? m.getUser().getName() : po.getId()) + " (`" + po.getId() + "`)";
            }
            String allowed = formatPermissionSet(po.getAllowed(), fullMode);
            String denied = formatPermissionSet(po.getDenied(), fullMode);
            sb.append(indent).append("• ").append(target);
            if (!allowed.isEmpty()) {
                sb.append(" | ALLOW: [").append(allowed).append("]");
            }
            if (!denied.isEmpty()) {
                sb.append(" | DENY: [").append(denied).append("]");
            }
            sb.append("\n");
        }
    }

    private static boolean hasIdenticalOverwrites(List<PermissionOverride> a, List<PermissionOverride> b) {
        if (a.size() != b.size()) {
            return false;
        }
        Map<String, String> mapA = a.stream().collect(Collectors.toMap(
                PermissionOverride::getId,
                po -> po.getAllowedRaw() + ":" + po.getDeniedRaw(),
                (x, y) -> x
        ));
        for (PermissionOverride po : b) {
            String sig = po.getAllowedRaw() + ":" + po.getDeniedRaw();
            if (!sig.equals(mapA.get(po.getId()))) {
                return false;
            }
        }
        return true;
    }

    private static String formatPermissionSet(EnumSet<Permission> perms, boolean fullMode) {
        if (perms.isEmpty()) {
            return "";
        }
        if (fullMode) {
            return perms.stream().map(Permission::getName).collect(Collectors.joining(", "));
        }
        List<String> keyNames = perms.stream()
                .filter(COMPACT_OVERWRITE_PERMISSIONS::contains)
                .map(Permission::getName)
                .toList();
        int hidden = perms.size() - keyNames.size();
        if (keyNames.isEmpty()) {
            return "+" + hidden + " other";
        }
        String joined = String.join(", ", keyNames);
        return hidden > 0 ? joined + ", +" + hidden + " other" : joined;
    }

    @Tool(
            name = "get_audit_log",
            description = "Read recent Discord server Audit Log entries (who changed/deleted channels, roles, permissions, bans, etc.). Requires View Audit Log permission."
    )
    public String getAuditLog(
            @ToolParam(description = "Discord server ID (optional if DISCORD_GUILD_ID is set)", required = false) String guildId,
            @ToolParam(description = "Number of entries to retrieve (1-100, default 20)", required = false) Integer limit,
            @ToolParam(description = "Optional ActionType filter (e.g. CHANNEL_CREATE, CHANNEL_DELETE, ROLE_UPDATE, MEMBER_ROLE_UPDATE, BAN, KICK, MESSAGE_DELETE)", required = false) String actionType
    ) {
        Guild guild = resolveGuild(guildId);
        int effectiveLimit = (limit == null) ? 20 : Math.max(1, Math.min(100, limit));

        var action = guild.retrieveAuditLogs().limit(effectiveLimit);
        if (actionType != null && !actionType.isBlank()) {
            try {
                ActionType parsed = ActionType.valueOf(actionType.trim().toUpperCase());
                action = action.type(parsed);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Unknown actionType: '" + actionType
                        + "'. Examples: CHANNEL_CREATE, CHANNEL_UPDATE, CHANNEL_DELETE, ROLE_CREATE, ROLE_UPDATE, ROLE_DELETE, MEMBER_ROLE_UPDATE, BAN, KICK, MESSAGE_DELETE.");
            }
        }

        List<AuditLogEntry> entries = action.complete();
        if (entries.isEmpty()) {
            return "No audit log entries found.";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("Retrieved ").append(entries.size()).append(" audit log entry(ies) for ")
                .append(guild.getName()).append(":\n");
        for (AuditLogEntry entry : entries) {
            String actor = entry.getUser() != null
                    ? entry.getUser().getName() + " (`" + entry.getUser().getId() + "`)"
                    : "unknown";
            sb.append("- `").append(entry.getTimeCreated().toInstant()).append("`")
                    .append(" | **").append(entry.getType().name()).append("**")
                    .append(" | by ").append(actor)
                    .append(" | targetId=`").append(entry.getTargetId()).append("`");
            if (entry.getReason() != null && !entry.getReason().isBlank()) {
                sb.append(" | reason: ").append(entry.getReason());
            }
            Map<String, AuditLogChange> changes = entry.getChanges();
            if (!changes.isEmpty()) {
                String summary = changes.entrySet().stream()
                        .limit(5)
                        .map(e -> e.getKey() + ": " + e.getValue().getOldValue() + " -> " + e.getValue().getNewValue())
                        .collect(Collectors.joining("; "));
                sb.append(" | changes: [").append(summary).append("]");
            }
            sb.append("\n");
        }
        return sb.toString().trim();
    }
}
