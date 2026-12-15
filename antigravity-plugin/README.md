# Antigravity Plugin Bundle (`discord-mcp`)

Ready-to-use local plugin template for [Google Antigravity](https://antigravity.google/) running `discord-mcp` over **STDIO** with Java 17+ (no Docker required).

## Install

1. Copy this `antigravity-plugin/` directory to `~/.gemini/config/plugins/discord-mcp/` (`%USERPROFILE%\.gemini\config\plugins\discord-mcp\` on Windows).
2. Build and deploy the JAR from the repository root:
   - **Windows (PowerShell):** `./scripts/rebuild.ps1`
   - **macOS / Linux:** `mvn clean package -DskipTests` and copy `target/discord-mcp-1.0.0.jar` to `~/.gemini/config/plugins/discord-mcp/bin/discord-mcp.jar`.
3. Edit `~/.gemini/config/plugins/discord-mcp/mcp_config.json`:
   - Replace `/ABSOLUTE/PATH/TO/discord-mcp/...` with your actual plugin directory path.
   - Set `DISCORD_TOKEN` (and optional `DISCORD_GUILD_ID`, `DISCORD_STATUS`, `DISCORD_READ_ONLY`, `DISCORD_WRITABLE_GUILDS`).
4. In the Discord Developer Portal (**Bot -> Privileged Gateway Intents**), enable **Server Members Intent** and **Message Content Intent**.
5. Enable **Discord MCP (RRP)** in Antigravity's Plugins UI.
