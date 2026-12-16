package dev.saseq.rrp;

import dev.saseq.configs.DiscordMcpConfig;
import net.dv8tion.jda.api.OnlineStatus;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DiscordMcpConfigTest {

    @Test
    void parseOnlineStatusDefaultsToInvisible() {
        assertEquals(OnlineStatus.INVISIBLE, DiscordMcpConfig.parseOnlineStatus(null));
        assertEquals(OnlineStatus.INVISIBLE, DiscordMcpConfig.parseOnlineStatus(""));
        assertEquals(OnlineStatus.INVISIBLE, DiscordMcpConfig.parseOnlineStatus("   "));
        assertEquals(OnlineStatus.INVISIBLE, DiscordMcpConfig.parseOnlineStatus("unknown"));
    }

    @Test
    void parseOnlineStatusRecognizesAllValidValues() {
        assertEquals(OnlineStatus.ONLINE, DiscordMcpConfig.parseOnlineStatus("online"));
        assertEquals(OnlineStatus.IDLE, DiscordMcpConfig.parseOnlineStatus(" IDLE "));
        assertEquals(OnlineStatus.DO_NOT_DISTURB, DiscordMcpConfig.parseOnlineStatus("dnd"));
        assertEquals(OnlineStatus.DO_NOT_DISTURB, DiscordMcpConfig.parseOnlineStatus("DO_NOT_DISTURB"));
        assertEquals(OnlineStatus.INVISIBLE, DiscordMcpConfig.parseOnlineStatus("OFFLINE"));
        assertEquals(OnlineStatus.INVISIBLE, DiscordMcpConfig.parseOnlineStatus("invisible"));
    }

    @Test
    void selectToolObjectsFiltersGroupsAndFallsBackSafely() {
        Map<String, List<Object>> groups = new LinkedHashMap<>();
        groups.put("core", List.of("a", "b"));
        groups.put("messages", List.of("c"));
        groups.put("extras", List.of("d", "e"));

        assertEquals(5, DiscordMcpConfig.selectToolObjects("", groups).length);
        assertEquals(5, DiscordMcpConfig.selectToolObjects("all", groups).length);
        assertEquals(3, DiscordMcpConfig.selectToolObjects("core, messages", groups).length);
        assertEquals(2, DiscordMcpConfig.selectToolObjects("core, unknown_group", groups).length);
        assertEquals(5, DiscordMcpConfig.selectToolObjects("only_unknown", groups).length);
    }
}
