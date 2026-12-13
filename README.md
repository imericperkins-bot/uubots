# UU Bots 0.3.0 (Fabric, Minecraft 1.21.1)

## Build
Needs JDK 21 and internet. In this folder: `./gradlew build` (Windows: `gradlew.bat build`).
Put `build/libs/uubots-0.3.0.jar` (not the -sources one) and Fabric API into `mods/`.
In multiplayer, the server and every client need both.

## Try it (survival mode, cheats on)
    /uubots spawn Alex
    /uubots spawn Kai
    /uubots duel Alex Kai
Say "hi" or "Alex 1v1" in chat.

## Commands (all start with /uubots)
spawn <name>, remove <name|all>, list, fight <bot>, duel <a> <b>, stop,
difficulty <easy|normal|hard|expert|pro|godlike>, personality <bot> <type>,
style <bot> <sword|axe|shield|uhc|smp|mace|pot|crystal>, team <bot> <team>, stats <name>,
friends <name>, rivalries, shop <bot>, buy <bot> <item>, sell <bot>,
chat|memory|economy|autofight <on|off>

tournament, leaderboard, clans, arena set <name>, arena fight <name> <a> <b>,
msg <bot> <text>, spectate <bot|off>, set <bot> <health|armor|prefix|learn> <value>,
events <on|off>, chatrate <seconds>, typing <percent>

## Customising
Skins: resource pack file assets/uubots/textures/entity/<botname>.png
Chat lines: config/uubots_lines.txt, one EVENT|PERSONALITY|text per line (ANY = every personality)
Events: START WIN LOSE LOW COMBOED RUNNER JOIN HELLO CHALLENGED REMATCH CLOSE TILT REPEAT REVENGE IDLE_REPLY

## Limits
Never compiled or run against Minecraft yet. Chat is scripted unless you turn AI chat on.
Bots are mobs, not player accounts (the Tab entry is display only) and only act in loaded chunks.
Crystal PvP is simplified (no obsidian or totems); UHC has bow and apples but no lava, water or blocks.

## AI chat (optional, costs money)
Create config/uubots_ai.properties on the server:

    api_key=YOUR_KEY
    model=claude-haiku-5-5
    calls_per_minute=10

Then run /uubots ai on. You need your own API key from the Claude Platform; usage is billed to it.
Player chat that a bot answers, and its recent history with that player, is sent to the API,
so tell your players. Never share the config file.
