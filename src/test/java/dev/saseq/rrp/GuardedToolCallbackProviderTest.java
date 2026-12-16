package dev.saseq.rrp;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.concrete.Category;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GuardedToolCallbackProviderTest {

    private static ToolCallback fakeCallback(String name) {
        ToolDefinition def = DefaultToolDefinition.builder()
                .name(name)
                .description("test tool " + name)
                .inputSchema("{}")
                .build();
        return new ToolCallback() {
            @Override
            public ToolDefinition getToolDefinition() {
                return def;
            }

            @Override
            public String call(String toolInput) {
                return "ok:" + name;
            }
        };
    }

    @Test
    void readOnlyModeAllowsReadToolsAndBlocksMutatingTools() {
        JDA jda = mock(JDA.class);
        ToolCallbackProvider delegate = ToolCallbackProvider.from(
                fakeCallback("get_server_snapshot"),
                fakeCallback("get_message_raw"),
                fakeCallback("read_messages_raw"),
                fakeCallback("edit_components_v2"),
                fakeCallback("pin_message"),
                fakeCallback("unpin_message"),
                fakeCallback("delete_channel"),
                fakeCallback("unknown_future_tool")
        );

        GuardedToolCallbackProvider guarded = new GuardedToolCallbackProvider(delegate, jda, "100", true, "");
        ToolCallback[] cbs = guarded.getToolCallbacks();

        assertEquals("ok:get_server_snapshot", cbs[0].call("{}"));
        assertEquals("ok:get_message_raw", cbs[1].call("{\"channelId\":\"ch-100\",\"messageId\":\"1\"}"));
        assertEquals("ok:read_messages_raw", cbs[2].call("{\"channelId\":\"ch-100\"}"));
        assertThrows(IllegalStateException.class, () -> cbs[3].call("{\"channelId\":\"ch-100\",\"messageId\":\"1\"}"));
        assertThrows(IllegalStateException.class, () -> cbs[4].call("{\"channelId\":\"ch-100\",\"messageId\":\"1\"}"));
        assertThrows(IllegalStateException.class, () -> cbs[5].call("{\"channelId\":\"ch-100\",\"messageId\":\"1\"}"));
        assertThrows(IllegalStateException.class, () -> cbs[6].call("{\"guildId\":\"100\"}"));
        // Fail-closed for unknown tools
        assertThrows(IllegalStateException.class, () -> cbs[7].call("{\"guildId\":\"100\"}"));
    }

    @Test
    void writableGuildsResolvesGuildChannelCategoryAndRoleIds() {
        JDA jda = mock(JDA.class);
        Guild allowedGuild = mock(Guild.class);
        when(allowedGuild.getId()).thenReturn("100");
        Guild blockedGuild = mock(Guild.class);
        when(blockedGuild.getId()).thenReturn("200");

        GuildChannel allowedChannel = mock(GuildChannel.class);
        when(allowedChannel.getGuild()).thenReturn(allowedGuild);
        when(jda.getGuildChannelById("ch-100")).thenReturn(allowedChannel);

        Category blockedCategory = mock(Category.class);
        when(blockedCategory.getGuild()).thenReturn(blockedGuild);
        when(jda.getCategoryById("cat-200")).thenReturn(blockedCategory);

        Role allowedRole = mock(Role.class);
        when(allowedRole.getGuild()).thenReturn(allowedGuild);
        when(jda.getRoleById("role-100")).thenReturn(allowedRole);

        ToolCallbackProvider delegate = ToolCallbackProvider.from(
                fakeCallback("send_message"),
                fakeCallback("delete_category"),
                fakeCallback("edit_role")
        );

        GuardedToolCallbackProvider guarded = new GuardedToolCallbackProvider(delegate, jda, "100", false, "100");
        ToolCallback[] cbs = guarded.getToolCallbacks();

        assertEquals("ok:send_message", cbs[0].call("{\"channelId\":\"ch-100\"}"));
        assertThrows(IllegalStateException.class, () -> cbs[0].call("{\"channelId\":\"unknown-ch\"}"));
        assertThrows(IllegalStateException.class, () -> cbs[1].call("{\"categoryId\":\"cat-200\"}"));
        assertEquals("ok:edit_role", cbs[2].call("{\"roleId\":\"role-100\"}"));
        assertThrows(IllegalStateException.class, () -> cbs[2].call("{\"guildId\":\"200\"}"));
    }

    @Test
    void noGuardrailsPassesThroughUnchanged() {
        JDA jda = mock(JDA.class);
        ToolCallbackProvider delegate = ToolCallbackProvider.from(fakeCallback("delete_channel"));

        GuardedToolCallbackProvider guarded = new GuardedToolCallbackProvider(delegate, jda, "100", false, "");
        assertEquals("ok:delete_channel", guarded.getToolCallbacks()[0].call("{\"guildId\":\"999\"}"));
    }
}
