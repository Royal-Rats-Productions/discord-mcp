<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="./assets/img/rrp-banner-dark.svg">
    <source media="(prefers-color-scheme: light)" srcset="./assets/img/rrp-banner-light.svg">
    <img alt="Discord MCP — Royal Rats Productions Fork" src="./assets/img/rrp-banner-dark.svg" width="100%">
  </picture>
</p>

<h2 align="center">Discord MCP — RRP Fork</h2>

<p align="center">
  <strong>English</strong> · <a href="./README.ru.md">Русский</a>
</p>

<p align="center">
  An extended fork of <a href="https://github.com/SaseQ/discord-mcp"><strong>SaseQ/discord-mcp</strong></a> maintained by <strong>Royal Rats Productions (RRP)</strong> — adding one-call server snapshots, Audit Log inspection, Components V2, per-server bot profiles, stealth presence, fail-closed write guardrails, and a bundled Antigravity plugin.
</p>

<p align="center">
  <a href="https://royalratsproductions.com/">Royal Rats Productions</a> ·
  <a href="https://itscrown.app/">CROWN</a> ·
  <a href="https://royalratsproductions.com/docs/">Docs</a> ·
  <a href="https://discord.gg/TAm6NWhEka">Discord</a> ·
  <a href="https://github.com/SaseQ/discord-mcp">Upstream (SaseQ/discord-mcp)</a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/JAVA-17%2B-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java 17+">
  <img src="https://img.shields.io/badge/SPRING_BOOT-4.0-6DB33F?style=for-the-badge&logo=springboot&logoColor=white" alt="Spring Boot 4.0">
  <img src="https://img.shields.io/badge/JDA-6.4-5865F2?style=for-the-badge&logo=discord&logoColor=white" alt="JDA 6.4">
  <img src="https://img.shields.io/badge/MCP-HTTP_%2F_STDIO-8263CE?style=for-the-badge" alt="MCP HTTP / STDIO">
  <img src="https://img.shields.io/badge/LICENSE-MIT-1F2328?style=for-the-badge" alt="MIT License">
</p>

---

## Description

A [Model Context Protocol (MCP)](https://modelcontextprotocol.io/introduction) server for the Discord API built on [JDA](https://jda.wiki/) and Spring AI, originally created by [SaseQ](https://github.com/SaseQ/discord-mcp). It allows AI assistants (Antigravity, Claude, Cursor, Codex CLI, n8n, etc.) to inspect and manage Discord servers through a Discord bot.

### What this RRP fork adds

All RRP extensions live in `dev.saseq.rrp` to keep upstream merges clean:

- **One-call server auditing & multi-server visibility:**
  - `list_servers` — list all guilds the bot is a member of, with member counts and `[DEFAULT]` marker.
  - `get_server_snapshot` — export a structural snapshot (metadata, roles, categories, channels, and `permission overwrites`) in a single call. Defaults to `detail="compact"` (~8-10x fewer tokens by trimming default flags and deduplicating category overwrites); also supports `structure` and `full`.
  - `get_audit_log` — read recent Discord Audit Log entries with optional `limit` and `actionType` filter.
- **Rich Discord formatting, raw message inspection & per-server branding:**
  - `send_components_v2` — send Discord Components V2 payloads (`flags: 32768`, Containers, Sections, Thumbnails, Separators, etc.) from inline `componentsJson` or a local `componentsFilePath`, with optional local file attachments (`attachment://<filename>`).
  - `edit_components_v2` — edit existing bot-authored Components V2 messages in place (`PATCH`, `flags: 32768`) from inline JSON or a local `.json` file without deleting or breaking jump links.
  - `get_message_raw` / `read_messages_raw` — fetch Discord API v10 JSON for messages (full V1 `embeds`, Components V2 `components`, `flags`, `attachments`, and `webhook_id`). Slim by default (~50-65% smaller payloads); set `full=true` for untouched Discord JSON. Standard `read_messages` / `get_message` also summarize embeds and mark V2 payloads.
  - `pin_message` / `unpin_message` — pin or unpin messages in text, announcement, and thread channels.
  - `update_bot_guild_profile` — update the bot's per-server `nick`, `bio`, `avatar`, and `banner` via `PATCH /guilds/{guildId}/members/@me`.
- **Stealth presence, context optimization & Java-level write guardrails:**
  - `DISCORD_STATUS` — sets JDA presence on startup (`INVISIBLE` by default; supports `ONLINE`, `IDLE`, `DO_NOT_DISTURB`, `INVISIBLE`).
  - `DISCORD_READ_ONLY` (`true`/`false`) — fail-closed flag that blocks every mutating tool in Java.
  - `DISCORD_WRITABLE_GUILDS` — comma-separated allowlist of guild IDs where write tools are permitted (resolves `channelId -> guildId` automatically; all other guilds stay strictly read-only).
  - `DISCORD_TOOL_GROUPS` — optional comma-separated allowlist of tool groups (`core`, `messages`, `channels`, `roles`, `moderation`, `webhooks`, `extras`, or `all`) to cut MCP tool-schema context overhead in clients without lazy loading.
- **Antigravity plugin bundle & local build script:**
  - [`antigravity-plugin/`](./antigravity-plugin/) — ready-to-use local plugin template for Google Antigravity (STDIO over Java, custom SVG logo, and built-in confirmation safety rules).
  - [`scripts/rebuild.ps1`](./scripts/rebuild.ps1) — one-command Windows rebuild and deploy into the local Antigravity plugin folder.

### Additional Environment Variables (RRP Fork)

| Variable | Default | Description |
| :--- | :--- | :--- |
| `DISCORD_STATUS` | `INVISIBLE` | Bot Gateway status on startup: `INVISIBLE`, `ONLINE`, `IDLE`, or `DO_NOT_DISTURB`. |
| `DISCORD_READ_ONLY` | `false` | When `true`, blocks all non-read-only tools at the Java layer. |
| `DISCORD_WRITABLE_GUILDS` | *(empty)* | Comma-separated guild IDs allowed for mutating tools. When empty, all guilds are writable (unless `DISCORD_READ_ONLY=true`). |
| `DISCORD_TOOL_GROUPS` | *(empty = all)* | Optional comma-separated tool groups (`core`, `messages`, `channels`, `roles`, `moderation`, `webhooks`, `extras`) to reduce MCP schema context usage. |

### Google Antigravity Plugin (Quick Start)

See [`antigravity-plugin/README.md`](./antigravity-plugin/README.md) for the full 5-step setup. In short:

1. Copy `antigravity-plugin/` to `~/.gemini/config/plugins/discord-mcp/` (`%USERPROFILE%\.gemini\config\plugins\discord-mcp\` on Windows), or download `antigravity-plugin-discord-mcp.zip` from [GitHub Releases](https://github.com/Royal-Rats-Productions/discord-mcp/releases/latest).
2. Download the prebuilt `discord-mcp-1.0.0.jar` from [GitHub Releases](https://github.com/Royal-Rats-Productions/discord-mcp/releases/latest) (no Maven needed), or build from source:
   - **Windows (PowerShell):** `./scripts/rebuild.ps1` (downloads portable Maven if missing, runs unit tests, and deploys `bin/discord-mcp.jar`).
   - **macOS / Linux:** `mvn clean package` and copy `target/discord-mcp-1.0.0.jar` to `~/.gemini/config/plugins/discord-mcp/bin/discord-mcp.jar`.
3. Put your `DISCORD_TOKEN` (and optional `DISCORD_GUILD_ID` / guardrails) into `mcp_config.json` and enable the plugin in Antigravity.

### RRP Extensions: Usage Examples & Bot Permissions

#### Bot Intents & Permissions Checklist
- **Discord Developer Portal (`Bot -> Privileged Gateway Intents`):** enable **Server Members Intent** (for member lookup and role management) and **Message Content Intent** (for `read_messages` / `search_messages`).
- **Audit Log:** `get_audit_log` requires the **View Audit Log** permission on the target server.
- **Role Hierarchy:** the bot's highest role must sit **above** any roles it creates, edits, or assigns.
- **Safety tip for production servers:** set `DISCORD_WRITABLE_GUILDS=<dev_guild_id>` so the bot can freely audit production servers while write calls remain blocked at the Java layer outside your dev server.

#### Example: `send_components_v2` (with local attachment)
Pass a JSON array of Components V2 objects in `componentsJson` and optional comma-separated local file paths in `filePaths` (referenced inside components via `attachment://<filename>`):

```json
{
  "channelId": "123456789012345678",
  "filePaths": "/path/to/logo.png",
  "componentsJson": "[{\"type\":17,\"accent_color\":8545230,\"components\":[{\"type\":9,\"components\":[{\"type\":10,\"content\":\"### Server Rules\\nPlease read before posting.\"}],\"accessory\":{\"type\":11,\"media\":{\"url\":\"attachment://logo.png\"}}},{\"type\":14,\"divider\":true,\"spacing\":1},{\"type\":10,\"content\":\"- Be respectful\\n- Follow channel topics\"}]}]"
}
```

#### Example: `update_bot_guild_profile`
Customize the bot's per-server nickname, bio (max 190 chars), avatar, or banner without affecting other servers. Pass `"__CLEAR__"` for any field to reset it back to default:

```json
{
  "guildId": "123456789012345678",
  "nick": "Server Ops",
  "bio": "Automated server audit & setup assistant.",
  "avatarPath": "/path/to/avatar.png",
  "bannerPath": "__CLEAR__"
}
```

---


## 🔬 Installation

> [!WARNING]
> **Security & Image Notice:**
> - The HTTP `/mcp` endpoint has **no built-in authentication**. Keep it bound to `127.0.0.1:8085` (as configured in `docker-compose.yml`) or place it behind an authenticated reverse proxy if exposed remotely.
> - The prebuilt `saseq/discord-mcp:latest` Docker Hub image tracks the upstream repo and **does not include RRP fork extensions**. To run this fork in Docker, build locally with `docker compose up -d --build`.

### ► 🐳 Docker Installation (Recommended)

> [!NOTE]
> Docker installation is required. Full instructions can be found on [docker.com](https://www.docker.com/products/docker-desktop/).

#### 1) Set local env variables
```bash
export DISCORD_TOKEN="YOUR_DISCORD_BOT_TOKEN"
export DISCORD_GUILD_ID="OPTIONAL_DEFAULT_SERVER_ID"
export SPRING_PROFILES_ACTIVE=http
```

> [!IMPORTANT]
> Instructions for creating a Discord bot and retrieving its token can be found [here](https://discordjs.guide/legacy/preparations/app-setup).

> [!TIP]
> The `DISCORD_GUILD_ID` env variable is optional.
> 
> When provided, it sets a default Discord server ID so any tool that accepts a `guildId` parameter can omit it.

#### 2) Run the Docker container
```bash
docker run -d -i \
  --name discord-mcp \
  --restart unless-stopped \
  -p 8085:8085 \
  -e SPRING_PROFILES_ACTIVE \
  -e DISCORD_TOKEN \
  -e DISCORD_GUILD_ID \
  saseq/discord-mcp:latest
```

Default MCP endpoint URL (HTTP profile): `http://localhost:8085/mcp`

<details>
    <summary style="font-size: 1.35em; font-weight: bold;">
        🐋 Docker Compose Installation
    </summary>

#### 1) Clone the repository
```bash
git clone https://github.com/Royal-Rats-Productions/discord-mcp
```

#### 2) Go to the project directory
```bash
cd discord-mcp
```

#### 3) Create local runtime env
```bash
cat > .env <<EOF
SPRING_PROFILES_ACTIVE=http
DISCORD_TOKEN=<YOUR_DISCORD_BOT_TOKEN>
DISCORD_GUILD_ID=<OPTIONAL_DEFAULT_SERVER_ID>
EOF
```

#### 4) Start one shared MCP server container
```bash
docker compose up -d --build
```

#### 5) Verify
```bash
docker ps --filter name=discord-mcp
curl -fsS http://localhost:8085/actuator/health
```

> [!TIP]
> You do not need to set `LOGGING_PATTERN_CONSOLE` manually.
> Logging is configured automatically for both `http` and legacy `stdio` modes.

Default MCP endpoint URL (HTTP profile): `http://localhost:8085/mcp`

Health endpoint (Actuator): `http://localhost:8085/actuator/health`

</details>

<details>
    <summary style="font-size: 1.35em; font-weight: bold;">
        🔧 Manual Installation
    </summary>

#### 1) Clone the repository
```bash
git clone https://github.com/Royal-Rats-Productions/discord-mcp
```

#### 2) Build the project

> NOTE: Maven installation is required to use the mvn command. Full instructions can be found [here](https://www.baeldung.com/install-maven-on-windows-linux-mac).

```bash
cd discord-mcp
mvn clean package # The jar file will be available in the /target directory
```

#### 3) Configure AI client
Run the JAR as a long-running server:

```bash
DISCORD_TOKEN=<YOUR_DISCORD_BOT_TOKEN> \
DISCORD_GUILD_ID=<OPTIONAL_DEFAULT_SERVER_ID> \
SPRING_PROFILES_ACTIVE=http \
java -jar /absolute/path/to/discord-mcp-1.0.0.jar
```

> NOTE: The `DISCORD_GUILD_ID` environment variable is optional. When provided, it sets a default Discord server ID so any tool that accepts a `guildId` parameter can omit it.

Default MCP endpoint URL (HTTP profile): `http://localhost:8085/mcp`

</details>

## 🔗 Connections

### ► 🗞️ Default config.json Connection

Recommended (HTTP singleton mode):
```json
{
  "mcpServers": {
    "discord-mcp": {
      "url": "http://localhost:8085/mcp"
    }
  }
}
```

Legacy mode (stdio, starts a new process/container per client session):
```json
{
  "mcpServers": {
    "discord-mcp": {
      "command": "docker",
      "args": [
        "run",
        "--rm",
        "-i",
        "-e",
        "DISCORD_TOKEN=<YOUR_DISCORD_BOT_TOKEN>",
        "-e",
        "DISCORD_GUILD_ID=<OPTIONAL_DEFAULT_SERVER_ID>",
        "saseq/discord-mcp:latest"
      ]
    }
  }
}
```

<details>
    <summary style="font-size: 1.35em; font-weight: bold;">
        ⌨️ Claude Code Connection
    </summary>

Recommended (HTTP singleton mode):
```bash
claude mcp add discord-mcp --transport http http://localhost:8085/mcp
```

Legacy mode (stdio, starts a new process/container per client session):
```bash
claude mcp add discord-mcp -- docker run --rm -i -e DISCORD_TOKEN=<YOUR_DISCORD_BOT_TOKEN> -e DISCORD_GUILD_ID=<OPTIONAL_DEFAULT_SERVER_ID> saseq/discord-mcp:latest
```

</details>

<details>
    <summary style="font-size: 1.35em; font-weight: bold;">
        🤖 Codex CLI Connection
    </summary>

```bash
codex mcp add discord-mcp --url http://localhost:8085/mcp
codex mcp list
```

</details>

<details>
    <summary style="font-size: 1.35em; font-weight: bold;">
        🦞 OpenClaw Connection
    </summary>

Run this command:
```bash
openclaw mcp set discord-mcp '{"url":"http://localhost:8085/mcp","transport":"streamable-http"}'
openclaw mcp list
```

OR

Pasting the following configuration into your OpenClaw `~/.openclaw/config.json` file:
```json
{
  "mcp": {
    "servers": {
      "discord-mcp": {
        "url": "http://localhost:8085/mcp",
        "transport": "streamable-http"
      }
    }
  }
}
```

</details>

<details>
    <summary style="font-size: 1.35em; font-weight: bold;">
        🖲 Cursor Connection
    </summary>

Go to: `Settings` -> `Cursor Settings` -> `MCP` -> `Add new global MCP server`

Pasting the following configuration into your Cursor `~/.cursor/mcp.json` file is the recommended approach. You may also install in a specific project by creating `.cursor/mcp.json` in your project folder. See [Cursor MCP docs](https://docs.cursor.com/context/model-context-protocol) for more info.
```json
{
  "mcpServers": {
    "discord-mcp": {
      "url": "http://localhost:8085/mcp"
    }
  }
}
```

</details>

<details>
    <summary style="font-size: 1.35em; font-weight: bold;">
        🚀 n8n Connection
    </summary>

#### Connect in n8n
1. Open n8n and add an **MCP Client** node.
2. Choose **HTTP** or **Streamable HTTP** transport (depending on your n8n version/node options).
3. Set the server URL to: `http://localhost:8085/mcp`
4. Save the node and test the connection.
5. After connecting, you can use the available Discord tools exposed by `discord-mcp` inside your workflow.

#### Notes
- If n8n is running in Docker, `localhost` may point to the n8n container itself, not your host machine.
- In that case, use the Docker service name or another reachable host, for example: `http://discord-mcp:8085/mcp`

</details>

<details>
    <summary style="font-size: 1.35em; font-weight: bold;">
        🖥 Claude Desktop Connection
    </summary>



STDIO local config (Default, legacy):
> Past the following configuration into your Claude Desktop `claude_desktop_config.json` file.
```json
{
  "mcpServers": {
    "discord-mcp": {
      "command": "docker",
      "args": [
        "run",
        "--rm",
        "-i",
        "-e",
        "DISCORD_TOKEN=<YOUR_DISCORD_BOT_TOKEN>",
        "-e",
        "DISCORD_GUILD_ID=<OPTIONAL_DEFAULT_SERVER_ID>",
        "saseq/discord-mcp:latest"
      ]
    }
  }
}
```

Remote MCP Connector:
1. Open Claude Desktop and go to `Settings` -> `Connectors`.
2. Add a custom connector and set MCP URL to your server endpoint (for example `https://<PUBLIC_HOST>/mcp`).
3. Save and reconnect.

> Claude Desktop remote connectors are managed via Connectors UI (not `claude_desktop_config.json`).
> `http://localhost:8085/mcp` is reachable only from your machine. For Claude Desktop remote connectors, expose the endpoint with public HTTPS (for example tunnel/reverse proxy).

</details>


## 🛠️ Available Tools

#### Server Information
- [`get_server_info`](): Get detailed discord server information

#### User Management
- [`get_user_id_by_name`](): Get a Discord user's ID by username in a guild for ping usage `<@id>`
- [`get_member_by_id`](): Get a Discord guild member by stable user ID, including username, global name, nickname, effective name, bot flag, join time, and roles
- [`search_members`](): Search Discord guild members by ID, username, global name, nickname, or effective name and return identity candidates with stable user IDs
- [`send_private_message`](): Send a private message to a specific user
- [`edit_private_message`](): Edit a private message from a specific user
- [`delete_private_message`](): Delete a private message from a specific user
- [`read_private_messages`](): Read private message history from a specific user (includes author IDs, reply markers, attachment metadata, supports `count` 1-100 and optional cursor: `before` or `after` or `around`)

#### Message Management
- [`send_message`](): Send a message to a specific channel
- [`edit_message`](): Edit a message from a specific channel
- [`delete_message`](): Delete a message from a specific channel
- [`read_messages`](): Read message history from a specific channel (includes author IDs, reply markers, attachment metadata, supports `count` 1-100 and optional cursor: `before` or `after` or `around`)
- [`search_messages`](): Search the most recent messages of a channel or thread for text (case-insensitive scan of up to 1000 messages, newest first)
- [`add_reaction`](): Add a reaction (emoji) to a specific message
- [`remove_reaction`](): Remove a specified reaction (emoji) from a message
- [`get_message`](): Get a single message by ID in the same format as `read_messages`; replies include the message they reply to
- [`get_message_replies`](): Find replies to a message by scanning the messages posted after it (up to 1000)

#### Channel Management
- [`create_text_channel`](): Create a new text channel
- [`edit_text_channel`](): Edit settings of a text channel (name, topic, nsfw, slowmode, category, position)
- [`delete_channel`](): Delete a channel
- [`find_channel`](): Find a channel type and ID using name and server ID
- [`list_channels`](): List of all channels
- [`get_channel_info`](): Get detailed information about a channel
- [`move_channel`](): Move a channel to another category and/or change its position

#### Category Management
- [`create_category`](): Create a new category for channels
- [`edit_category`](): Edit a category (rename or move position)
- [`delete_category`](): Delete a category
- [`find_category`](): Find a category ID using name and server ID
- [`list_channels_in_category`](): List of channels in a specific category

#### Webhook Management
- [`create_webhook`](): Create a new webhook on a specific channel
- [`delete_webhook`](): Delete a webhook
- [`list_webhooks`](): List of webhooks on a specific channel
- [`send_webhook_message`](): Send a message via webhook

#### Role Management
- [`list_roles`](): Get a list of all roles on the server with their details
- [`create_role`](): Create a new role on the server
- [`edit_role`](): Modify an existing role's settings
- [`delete_role`](): Permanently delete a role from the server
- [`assign_role`](): Assign a role to a user
- [`remove_role`](): Remove a role from a user

#### Moderation and User Management
- [`kick_member`](): Kicks a member from the server
- [`ban_member`](): Bans a user from the server
- [`unban_member`](): Removes a ban from a user
- [`timeout_member`](): Disables communication for a member for a specified duration
- [`remove_timeout`](): Removes a timeout (unmute) from a member before it expires
- [`set_nickname`](): Changes a member's nickname on the server
- [`get_bans`](): Returns a list of banned users on the server with ban reasons

#### Voice & Stage Channel Management
- [`create_voice_channel`](): Create a new voice channel in a guild
- [`create_stage_channel`](): Create a new stage channel for audio events
- [`edit_voice_channel`](): Edit settings of a voice or stage channel (name, bitrate, user limit, region)
- [`move_member`](): Move a member to another voice channel
- [`disconnect_member`](): Disconnect a member from their current voice channel
- [`modify_voice_state`](): Server mute or deafen a member in voice channels

#### Scheduled Events Management
- [`create_guild_scheduled_event`](): Schedule a new event on the server (voice, stage, or external)
- [`edit_guild_scheduled_event`](): Modify event details or change its status (start, complete, cancel)
- [`delete_guild_scheduled_event`](): Permanently delete a scheduled event
- [`list_guild_scheduled_events`](): List all active and scheduled events on the server
- [`get_guild_scheduled_event_users`](): Get list of users interested in a scheduled event

#### Channel Permission Overwrites
- [`list_channel_permission_overwrites`](): List all permission overwrites for a channel with role/member breakdown
- [`upsert_role_channel_permissions`](): Create or update permission overwrite for a role on a channel
- [`upsert_member_channel_permissions`](): Create or update permission overwrite for a member on a channel
- [`delete_channel_permission_overwrite`](): Delete a permission overwrite for a role or member from a channel

#### Invite Management
- [`create_invite`](): Create a new invite link for a specific channel
- [`list_invites`](): List all active invites on the server with their statistics
- [`delete_invite`](): Delete (revoke) an invite so the link stops working
- [`get_invite_details`](): Get details about a specific invite (works for any public invite)

#### Thread Management
- [`list_active_threads`](): List all active threads in the server
- [`list_threads`](): List the threads of one channel (text, news, forum or media), including recent archived public threads; a returned thread ID works as `channelId` in the message tools (archived threads become usable there only after `list_threads` has been called on their parent channel)
- [`get_thread_info`](): Get detailed information about a thread (parent channel, owner, archived/locked state, message and member counts; archived threads need `list_threads` on the parent channel first)

#### Forum Management
- [`create_forum_channel`](): Create a new forum channel
- [`edit_forum_channel`](): Edit settings of a forum channel (name, topic, nsfw, slowmode, category, position, default sort, default layout)
- [`list_forum_channels`](): List all forum channels in the server
- [`get_forum_channel_info`](): Get detailed information about a forum channel including tags and settings
- [`list_forum_tags`](): List all available tags in a forum channel
- [`create_forum_post`](): Create a new forum post (thread) with an initial message in a forum channel
- [`list_forum_posts`](): List active posts (threads) in a forum channel
- [`modify_forum_post`](): Modify a forum post: lock/unlock, archive/unarchive, pin/unpin, or change applied tags

#### Emoji Management
- [`list_emojis`](): List all custom emojis on the server
- [`get_emoji_details`](): Get detailed information about a specific custom emoji
- [`create_emoji`](): Upload a new custom emoji to the server (base64 or image URL, max 256KB)
- [`edit_emoji`](): Edit an existing emoji's name or role restrictions
- [`delete_emoji`](): Permanently delete a custom emoji from the server

#### RRP Fork Extensions (Audit, Components V2 & Bot Profile)
- [`list_servers`](): List all Discord servers the bot is currently a member of (with `[DEFAULT]` marker)
- [`get_server_snapshot`](): Export a full structural snapshot of a server (roles, key permissions, categories, channels, and permission overwrites) in one call
- [`get_audit_log`](): Read recent Discord server Audit Log entries with optional limit and `actionType` filter
- [`send_components_v2`](): Send a Discord Components V2 message (`flags: 32768`) from inline `componentsJson` or `componentsFilePath` with optional local file attachments
- [`edit_components_v2`](): Edit an existing bot-authored Discord Components V2 message in place (`PATCH`, `flags: 32768`) from inline `componentsJson` or `componentsFilePath`
- [`get_message_raw`](): Fetch Discord API v10 JSON for a single message (slim by default; set `full=true` for untouched JSON)
- [`read_messages_raw`](): Fetch Discord API v10 JSON array of channel messages (slim by default; supports `count` 1-100, `before`/`after`/`around`, and `full=true`)
- [`pin_message`](): Pin a message in a text, announcement, or thread channel
- [`unpin_message`](): Unpin a message in a text, announcement, or thread channel
- [`update_bot_guild_profile`](): Update the bot's per-server `nick`, `bio`, `avatar`, and `banner`

> If `DISCORD_GUILD_ID` is set, the `guildId` parameter becomes optional for all tools above.

---

## Upstream & License

- **Upstream project:** [SaseQ/discord-mcp](https://github.com/SaseQ/discord-mcp) (original Wiki and examples: [SaseQ/discord-mcp Wiki](https://github.com/SaseQ/discord-mcp/wiki)).
- **License:** [MIT License](./LICENSE) — original copyright and license notices are preserved in full.
- **Maintained fork:** [Royal Rats Productions (RRP)](https://github.com/Royal-Rats-Productions).
