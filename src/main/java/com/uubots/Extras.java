package com.uubots;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.uubots.core.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

import java.util.*;

import static com.uubots.Commands.*;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** Tournaments, arenas, leaderboards, private messages, spectating and random events. */
public final class Extras {
    private static Tournament tournament;
    private static final Map<String, Long> INVITES = new HashMap<>();
    private static final Map<UUID, GameType> SPECTATORS = new HashMap<>();

    static void reset() { tournament = null; INVITES.clear(); SPECTATORS.clear(); }

    static void whisper(ServerPlayer p, String bot, String text) {
        p.sendSystemMessage(Component.literal("[" + bot + " -> you] " + text));
    }

    private static void nextMatch() {
        if (tournament == null) return;
        if (tournament.champion() != null) {
            String c = tournament.champion();
            BotManager.MEMORY.set("titles|" + c, Integer.toString(BotManager.MEMORY.number("titles|" + c) + 1));
            BotManager.broadcast("[Tournament] " + c + " is the champion!");
            tournament = null;
            return;
        }
        String[] m = tournament.match();
        BotEntity a = BotManager.find(m[0]), b = BotManager.find(m[1]);
        if (a == null || b == null) {
            tournament.lost(a == null ? m[0] : m[1]);
            BotManager.later(40, Extras::nextMatch);
            return;
        }
        BotManager.broadcast("[Tournament] " + m[0] + " vs " + m[1]);
        a.calm();
        b.calm();
        a.setHealth(a.getMaxHealth());
        b.setHealth(b.getMaxHealth());
        b.teleportTo(a.getX() + 6, a.getY(), a.getZ());
        BotManager.duel(a, b);
    }

    static void onBotDeath(String loser) {
        if (tournament == null) return;
        String[] m = tournament.match();
        if (!tournament.lost(loser)) return;
        BotEntity other = BotManager.find(m[0].equals(loser) ? m[1] : m[0]);
        if (other != null) other.calm();
        BotManager.later(160, Extras::nextMatch);
    }

    static void onChat(ServerPlayer p, String lower) {
        String who = p.getGameProfile().getName();
        if (BotManager.MEMORY.flag("memory")) BotManager.MEMORY.set("topic|" + who, lower);
        for (Map.Entry<String, Long> e : INVITES.entrySet()) {
            String[] key = e.getKey().split("\\|");
            BotEntity b = BotManager.find(key[0]);
            if (key[1].equals(who) && b != null && e.getValue() > b.level().getGameTime()
                    && lower.matches("(bet|yes|ok|sure)\\b.*") && !p.isCreative() && !p.isSpectator()) {
                b.setTarget(p);
                INVITES.remove(e.getKey());
                return;
            }
        }
    }

    /** Runs once per chat interval. */
    static void randomEvent() {
        List<BotEntity> bots = BotManager.bots();
        if (bots.isEmpty() || !BotManager.MEMORY.flag("events")) return;
        Random r = BotManager.RANDOM;
        Memory m = BotManager.MEMORY;
        BotEntity a = bots.get(r.nextInt(bots.size())), b = bots.get(r.nextInt(bots.size()));
        switch (r.nextInt(5)) {
            case 0 -> { // bot-to-bot trade
                int price = 20 + r.nextInt(20);
                int reserve = a.personality() == Personality.SWEATY ? 80 : 0; // some bots save up
                if (a != b && m.flag("economy") && m.balance(a.botName()) - price >= reserve
                        && m.pay(a.botName(), b.botName(), price)) {
                    a.addApple();
                    BotManager.chat(a, "bought a gap from " + b.botName() + " for " + price);
                }
            }
            case 1 -> {
                bots.forEach(BotEntity::addApple);
                BotManager.broadcast("[Event] Supply drop! Every bot got a golden apple.");
            }
            case 2 -> { // drama
                if (a == b) return;
                m.relate(a.botName(), b.botName(), -3);
                BotManager.chat(a, b.botName() + " you talk big for someone with " + m.wins(b.botName()) + " wins");
                BotManager.later(60, () -> BotManager.chat(b, "say that in a 1v1 " + a.botName()));
            }
            case 3 -> { // bring up an old fight
                String killer = m.lastKiller(a.botName());
                if (killer != null) BotManager.chat(a, "still thinking about when " + killer + " got me...");
            }
            default -> { // invite a player
                List<ServerPlayer> players = BotManager.players();
                if (players.isEmpty() || a.getTarget() != null) return;
                ServerPlayer p = players.get(r.nextInt(players.size()));
                INVITES.put(a.botName() + "|" + p.getGameProfile().getName(), a.level().getGameTime() + 600);
                BotManager.chat(a, p.getGameProfile().getName() + " 1v1? say bet");
            }
        }
    }

    static void register(LiteralArgumentBuilder<CommandSourceStack> root) {
        Memory m = BotManager.MEMORY;

        root.then(cmd("tournament", true, c -> {
            List<String> names = new ArrayList<>(BotManager.bots().stream().map(BotEntity::botName).toList());
            if (names.size() < 2) { reply(c, "Spawn at least 2 bots"); return; }
            Collections.shuffle(names, BotManager.RANDOM);
            tournament = new Tournament(names);
            nextMatch();
        }));

        root.then(cmd("leaderboard", false, c -> {
            List<BotEntity> list = BotManager.bots();
            list.sort(Comparator.comparingInt((BotEntity b) -> m.wins(b.botName())).reversed());
            int rank = 1;
            for (BotEntity b : list.stream().limit(10).toList()) {
                String n = b.botName();
                reply(c, rank++ + ". " + n + "  W " + m.wins(n) + " / L " + m.losses(n)
                        + "  titles " + m.number("titles|" + n));
            }
        }));

        root.then(cmd("clans", false, c -> {
            Map<String, List<String>> clans = new TreeMap<>();
            for (BotEntity b : BotManager.bots())
                if (!b.team.isEmpty()) clans.computeIfAbsent(b.team, k -> new ArrayList<>()).add(b.botName());
            reply(c, "Clans: " + clans);
        }));

        root.then(literal("arena").requires(s -> s.hasPermission(2))
                .then(cmd("set", true, c -> {
                    var at = c.getSource().getPosition();
                    m.set("arena|" + word(c, "name"), at.x + " " + at.y + " " + at.z);
                    reply(c, "Arena saved");
                }, "name"))
                .then(cmd("fight", true, c -> {
                    String[] at = m.get("arena|" + word(c, "name"), "").split(" ");
                    BotEntity a = bot(c, "first"), b = bot(c, "second");
                    if (at.length != 3 || a == null || b == null || a == b) { reply(c, "Check arena and bot names"); return; }
                    if (a.level() != c.getSource().getLevel() || b.level() != a.level()) { reply(c, "Bots must be in your dimension"); return; }
                    double x = Double.parseDouble(at[0]), y = Double.parseDouble(at[1]), z = Double.parseDouble(at[2]);
                    a.teleportTo(x - 5, y, z);
                    b.teleportTo(x + 5, y, z);
                    BotManager.duel(a, b);
                }, "name", "first", "second")));

        root.then(literal("msg").then(argument("bot", StringArgumentType.word())
                .then(argument("text", StringArgumentType.greedyString()).executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    BotEntity b = bot(c, "bot");
                    if (b == null) return 0;
                    String who = p.getGameProfile().getName();
                    String before = m.get("dm|" + b.botName() + "|" + who, null);
                    String answer = before == null ? "yo, whats up"
                            : "last time you told me \"" + before + "\". anyway, sup";
                    if (m.flag("memory")) m.set("dm|" + b.botName() + "|" + who, word(c, "text"));
                    Runnable scripted = () -> BotManager.later(40, () -> whisper(p, b.botName(), answer));
                    if (AiChat.enabled()) AiChat.reply(b, who, word(c, "text"), t -> whisper(p, b.botName(), t), scripted);
                    else scripted.run();
                    return 1;
                }))));

        root.then(cmd("spectate", true, c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            if (word(c, "bot").equalsIgnoreCase("off")) {
                p.setCamera(p);
                GameType old = SPECTATORS.remove(p.getUUID());
                if (old != null) p.setGameMode(old);
                return;
            }
            BotEntity b = bot(c, "bot");
            if (b == null) return;
            SPECTATORS.putIfAbsent(p.getUUID(), p.gameMode.getGameModeForPlayer());
            p.setGameMode(GameType.SPECTATOR);
            p.setCamera(b);
        }, "bot"));

        // /uubots set <bot> <health|armor|prefix|learn> <value>
        root.then(cmd("set", true, c -> {
            BotEntity b = bot(c, "bot");
            String key = word(c, "key").toLowerCase(Locale.ROOT), value = word(c, "value");
            if (b == null) return;
            if (!List.of("health", "armor", "prefix", "learn").contains(key)) { reply(c, "Keys: health armor prefix learn"); return; }
            if (key.equals("health") && !value.matches("[1-9][0-9]{0,2}")) { reply(c, "Health is 1-999"); return; }
            m.set(key + "|" + b.botName(), value.equals("none") && key.equals("prefix") ? "" : value);
            b.refresh();
            reply(c, b.botName() + " " + key + " = " + value);
        }, "bot", "key", "value"));

        // chatrate = seconds between bot conversations, typing = percent (200 is twice as slow)
        for (String key : new String[]{"chatrate", "typing"})
            root.then(cmd(key, true, c -> {
                String v = word(c, "value");
                if (!v.matches("[1-9][0-9]{0,3}")) { reply(c, "Use a number from 1 to 9999"); return; }
                m.set("setting|" + key, v);
                reply(c, key + " = " + v);
            }, "value"));
    }
}
