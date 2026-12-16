# Discord MCP Safety Rules

- **Read-only operations without friction:** inspecting server info, snapshots, audit logs, channels, categories, roles, members, threads, forums, webhooks, invites, and reading/searching messages (including `get_message_raw` / `read_messages_raw`) may run freely on user request.
- **Explicit confirmation before mutations (Discord has no rollback):** before any mutating or destructive call via `discord-mcp` (creating/editing/deleting categories, channels, forums, roles, `permission overwrites`, assigning/removing roles, moderation actions, updating bot profile, or sending/editing/pinning/deleting messages including `send_components_v2` / `edit_components_v2` / `pin_message` / `unpin_message`), the agent MUST:
  1. Present the exact list of planned changes (names, IDs, permissions, affected roles/users).
  2. Explicitly highlight irreversible actions (deleting channels/roles/messages, overwriting permissions).
  3. Wait for explicit user confirmation before executing mutating tools.
- **Role hierarchy:** before assigning or editing roles, verify that the bot's highest role sits above the target roles.
- **Token hygiene:** never print `DISCORD_TOKEN` in messages, logs, or files outside `mcp_config.json`.
