<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="./assets/img/rrp-banner-dark.svg">
    <source media="(prefers-color-scheme: light)" srcset="./assets/img/rrp-banner-light.svg">
    <img alt="Discord MCP — Royal Rats Productions Fork" src="./assets/img/rrp-banner-dark.svg" width="100%">
  </picture>
</p>

<h2 align="center">Discord MCP — Форк Royal Rats Productions</h2>

<p align="center">
  <a href="./README.md">English</a> · <strong>Русский</strong>
</p>

<p align="center">
  Расширенный форк <a href="https://github.com/SaseQ/discord-mcp"><strong>SaseQ/discord-mcp</strong></a> от <strong>Royal Rats Productions (RRP)</strong> — со слепками структуры сервера в один вызов, чтением Audit Log, отправкой Components V2, локальными профилями бота, невидимым статусом, защитой от случайной записи на уровне Java и готовым плагином для Antigravity.
</p>

<p align="center">
  <a href="https://royalratsproductions.com/">Royal Rats Productions</a> ·
  <a href="https://itscrown.app/">CROWN</a> ·
  <a href="https://royalratsproductions.com/docs/">Документация</a> ·
  <a href="https://discord.gg/TAm6NWhEka">Discord</a> ·
  <a href="https://github.com/SaseQ/discord-mcp">Оригинал (SaseQ/discord-mcp)</a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/JAVA-17%2B-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java 17+">
  <img src="https://img.shields.io/badge/SPRING_BOOT-4.0-6DB33F?style=for-the-badge&logo=springboot&logoColor=white" alt="Spring Boot 4.0">
  <img src="https://img.shields.io/badge/JDA-6.4-5865F2?style=for-the-badge&logo=discord&logoColor=white" alt="JDA 6.4">
  <img src="https://img.shields.io/badge/MCP-HTTP_%2F_STDIO-8263CE?style=for-the-badge" alt="MCP HTTP / STDIO">
  <img src="https://img.shields.io/badge/LICENSE-MIT-1F2328?style=for-the-badge" alt="MIT License">
</p>

---

## О проекте

[Model Context Protocol (MCP)](https://modelcontextprotocol.io/introduction) сервер для Discord API на базе [JDA](https://jda.wiki/) и Spring AI, изначально созданный [SaseQ](https://github.com/SaseQ/discord-mcp). Позволяет ИИ-ассистентам и агентам (Google Antigravity, Claude, Cursor, Codex CLI, n8n и др.) проводить аудит и управлять Discord-серверами через обычного Discord-бота.

### Что добавлено в форке RRP

Все расширения RRP изолированы в пакете `dev.saseq.rrp`, чтобы обновления из оригинального `SaseQ/discord-mcp` мерджились без конфликтов:

- **Аудит и работа с несколькими серверами:**
  - `list_servers` — список всех серверов, на которых находится бот (с числом участников и меткой `[DEFAULT]`).
  - `get_server_snapshot` — структурный слепок сервера за один вызов. По умолчанию `detail="compact"` (экономит ~8–10× токенов за счёт сжатия дефолтов и схлопывания прав категорий); также доступны `structure` и `full`.
  - `get_audit_log` — чтение журнала аудита сервера с опциональным лимитом (`1–100`) и фильтром по `actionType`.
- **Оформление, чтение сырого JSON и локальный профиль бота:**
  - `send_components_v2` — отправка сообщений в формате **Discord Components V2** (`flags: 32768`, `Container`, `Section`, `Thumbnail`, `Separator` и т.д.) из строки `componentsJson` или локального файла `componentsFilePath` с опциональными вложениями (`attachment://<имя_файла>`).
  - `edit_components_v2` — редактирование уже отправленных ботом сообщений Components V2 на месте (`PATCH`, `flags: 32768`) из JSON-строки или локального `.json` файла без переотправки и поломки ссылок.
  - `get_message_raw` / `read_messages_raw` — выгрузка Discord API v10 JSON сообщений (V1 `embeds`, V2 `components`, `flags`, `attachments`, `webhook_id`). По умолчанию включён `slim`-режим (минус ~50–65% мусорных метаданных); `full=true` вернёт нетронутый ответ Discord.
  - `pin_message` / `unpin_message` — закрепление и открепление сообщений в текстовых, новостных каналах и ветках.
  - `update_bot_guild_profile` — смена локального профиля бота на конкретном сервере (`nick`, `bio`, `avatar`, `banner` через `PATCH /guilds/{guildId}/members/@me`).
- **Невидимый статус, экономия контекста и защита от записи на уровне Java:**
  - `DISCORD_STATUS` — статус бота при подключении к Gateway (`INVISIBLE` по умолчанию; поддерживаются `ONLINE`, `IDLE`, `DO_NOT_DISTURB`, `INVISIBLE`).
  - `DISCORD_READ_ONLY` (`true`/`false`) — жёсткий режим «только чтение» (fail-closed: блокирует все мутирующие инструменты в Java).
  - `DISCORD_WRITABLE_GUILDS` — белый список ID серверов через запятую, куда разрешена запись (автоматически резолвит `guildId`, `serverId`, `channelId`, `forumChannelId`, `categoryId`, `threadId`, `postId` и `roleId`; все остальные серверы остаются строго read-only).
  - `DISCORD_TOOL_GROUPS` — опциональный список групп инструментов через запятую (`core`, `messages`, `channels`, `roles`, `moderation`, `webhooks`, `extras`, `all`), чтобы не загружать лишние схемы в контекст клиента.
- **Готовый плагин для Antigravity и скрипт сборки:**
  - [`antigravity-plugin/`](./antigravity-plugin/) — готовый шаблон локального плагина для Google Antigravity (STDIO на локальной Java, векторная иконка и встроенные правила подтверждения перед изменениями).
  - [`scripts/rebuild.ps1`](./scripts/rebuild.ps1) — пересборка JAR с прогоном юнит-тестов и деплоем в папку плагина одной командой.

---

## Переменные окружения

| Переменная | По умолчанию | Описание |
| :--- | :--- | :--- |
| `DISCORD_TOKEN` | *(обязательно)* | Токен бота из Discord Developer Portal. |
| `DISCORD_GUILD_ID` | *(пусто)* | ID сервера по умолчанию (делает `guildId` необязательным во всех инструментах). |
| `DISCORD_STATUS` | `INVISIBLE` | Статус бота в Discord: `INVISIBLE`, `ONLINE`, `IDLE`, `DO_NOT_DISTURB`. |
| `DISCORD_READ_ONLY` | `false` | При `true` блокирует любые мутирующие инструменты на уровне Java. |
| `DISCORD_WRITABLE_GUILDS` | *(пусто)* | ID серверов через запятую, где разрешена запись. Если пусто — запись разрешена везде (если не включён `DISCORD_READ_ONLY=true`). |
| `DISCORD_TOOL_GROUPS` | *(пусто = все)* | Список групп инструментов через запятую (`core`, `messages`, `channels`, `roles`, `moderation`, `webhooks`, `extras`) для экономии контекста. |

---

## Быстрый старт

### Вариант 1: Локальный плагин Google Antigravity (без Docker)

Полная инструкция лежит в [`antigravity-plugin/README.md`](./antigravity-plugin/README.md). Кратко:

1. Скопируйте папку `antigravity-plugin/` в `~/.gemini/config/plugins/discord-mcp/` (`%USERPROFILE%\.gemini\config\plugins\discord-mcp\` на Windows) или скачайте `antigravity-plugin-discord-mcp.zip` из [GitHub Releases](https://github.com/Royal-Rats-Productions/discord-mcp/releases/latest).
2. Скачайте готовый `discord-mcp-1.0.0.jar` из [GitHub Releases](https://github.com/Royal-Rats-Productions/discord-mcp/releases/latest) (Maven не нужен) или соберите самостоятельно:
   - **Windows (PowerShell):** `./scripts/rebuild.ps1` *(сам скачает portable Maven при необходимости, прогонит тесты и положит `bin/discord-mcp.jar`)*.
   - **macOS / Linux:** `mvn clean package` и скопируйте `target/discord-mcp-1.0.0.jar` в `~/.gemini/config/plugins/discord-mcp/bin/discord-mcp.jar`.
3. Укажите ваш `DISCORD_TOKEN` (и при желании `DISCORD_GUILD_ID` / `DISCORD_WRITABLE_GUILDS`) в `mcp_config.json`.
4. Включите плагин **Discord MCP (RRP)** в настройках плагинов Antigravity.

### Вариант 2: Docker Compose (HTTP-режим)

> [!WARNING]
> **Безопасность и образ:**
> - HTTP-эндпоинт `/mcp` **не имеет встроенной авторизации**. Держите его привязанным к `127.0.0.1:8085` (как уже настроено в `docker-compose.yml`) или закрывайте reverse proxy с аутентификацией.
> - Готовый образ `saseq/discord-mcp:latest` в Docker Hub собран из оригинала и **не содержит расширений форка RRP**. Для запуска форка собирайте образ локально через `--build`.

```bash
git clone https://github.com/Royal-Rats-Productions/discord-mcp
cd discord-mcp
cp .env.example .env
# Впишите DISCORD_TOKEN и нужные переменные в .env
docker compose up -d --build
curl -fsS http://127.0.0.1:8085/actuator/health
```

Эндпоинт Streamable HTTP: `http://127.0.0.1:8085/mcp`.

---

## Права бота и примеры новых инструментов

### Чеклист прав и интентов
- **Discord Developer Portal (`Bot -> Privileged Gateway Intents`):** включите **Server Members Intent** (для поиска участников и ролей) и **Message Content Intent** (для `read_messages` и `search_messages`).
- **Журнал аудита:** для `get_audit_log` у бота должно быть право **View Audit Log**.
- **Иерархия ролей:** роль бота должна находиться **выше** тех ролей, которыми он управляет.
- **Защита продакшн-серверов:** укажите `DISCORD_WRITABLE_GUILDS=<ID_тестового_сервера>`, чтобы свободно читать и аудировать живые серверы без риска что-то на них изменить.

### Пример: `send_components_v2` (с локальной картинкой)

```json
{
  "channelId": "123456789012345678",
  "filePaths": "/path/to/logo.png",
  "componentsJson": "[{\"type\":17,\"accent_color\":8545230,\"components\":[{\"type\":9,\"components\":[{\"type\":10,\"content\":\"### Правила сервера\\nОзнакомьтесь перед общением.\"}],\"accessory\":{\"type\":11,\"media\":{\"url\":\"attachment://logo.png\"}}},{\"type\":14,\"divider\":true,\"spacing\":1},{\"type\":10,\"content\":\"- Уважайте участников\\n- Соблюдайте тематику каналов\"}]}]"
}
```

### Пример: `update_bot_guild_profile`

Обновляет локальный профиль бота на конкретном сервере (не затрагивая остальные). Чтобы сбросить поле к значению по умолчанию, передайте `"__CLEAR__"`:

```json
{
  "guildId": "123456789012345678",
  "nick": "Server Ops",
  "bio": "Аудит и настройка структуры сервера.",
  "avatarPath": "/path/to/avatar.png",
  "bannerPath": "__CLEAR__"
}
```

---

## Полный список инструментов

Все 80+ базовых инструментов (сообщения, ЛС, каналы, категории, форумы, ветки, роли, права доступа, модерация, войс/Stage, вебхуки, инвайты, события, эмодзи) и инструкции подключения для Claude Code, Cursor, Codex CLI, OpenClaw, n8n и Claude Desktop подробно описаны в [английской версии README](./README.md#-connections).

---

## Оригинал и лицензия

- **Оригинальный проект:** [SaseQ/discord-mcp](https://github.com/SaseQ/discord-mcp) (документация и примеры: [Wiki](https://github.com/SaseQ/discord-mcp/wiki)).
- **Лицензия:** [MIT License](./LICENSE) — оригинальные копирайты и условия лицензии полностью сохранены.
- **Поддержка форка:** [Royal Rats Productions (RRP)](https://github.com/Royal-Rats-Productions).
