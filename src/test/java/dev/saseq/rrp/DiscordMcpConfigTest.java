package dev.saseq.rrp;

import dev.saseq.configs.DiscordMcpConfig;
import net.dv8tion.jda.api.OnlineStatus;
import org.junit.jupiter.api.Test;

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
}
