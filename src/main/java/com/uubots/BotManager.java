package com.uubots;

import com.uubots.core.*;
import com.uubots.core.ChatBrain.Event;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

public final class BotManager {
    private record Task(long at, Runnable run) {}

    public static final Random RANDOM = new Random();
    public static final ChatBrain BRAIN = new ChatBrain(RANDOM);
    public static final Memory MEMORY = new Memory();
    private static final List<Task> TASKS = new ArrayList<>();
    private static final List<Runnable> RESPAWNS = new ArrayList<>();
    private static final Map<String, Long> NEXT_CHAT = new HashMap<>();
    private static MinecraftServer server;
    private static Path file;
    private static long time;

    public static void start(MinecraftServer s) {
        server = s;
        time = 0;
        Extras.reset();
        TabList.reset();
        AiChat.load(s);
        try { BRAIN.load(s.getServerDirectory().resolve("config").resolve("uubots_lines.txt")); }
        catch (IOException e) { System.err.println("[UU Bots] bad lines file: " + e); }
        file = s.getWorldPath(LevelResource.ROOT).resolve("uubots_memory.properties");
        try { MEMORY.load(file); } catch (IOException e) { throw new IllegalStateException("Cannot read " + file, e); }
    }

    public static void stop() {
        new ArrayList<>(RESPAWNS).forEach(Runnable::run);
        save();
        TASKS.clear();
        NEXT_CHAT.clear();
        server = null;
    }

    private static void save() {
        try { MEMORY.save(file); } catch (IOException e) { System.err.println("[UU Bots] save failed: " + e); }
    }

    public static List<BotEntity> bots() {
        List<BotEntity> out = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) out.addAll(level.getEntities(UUBots.BOT, LivingEntity::isAlive));
        return out;
    }

    public static BotEntity find(String name) {
        for (BotEntity b : bots()) if (b.botName().equalsIgnoreCase(name)) return b;
        return null;
    }

    public static void later(int ticks, Runnable run) { TASKS.add(new Task(time + ticks, run)); }

    public static void respawnLater(Runnable spawn) {
        RESPAWNS.add(spawn);
        later(100, () -> { if (RESPAWNS.remove(spawn)) spawn.run(); });
    }

    public static void cancelRespawns() { RESPAWNS.clear(); }

    static void broadcast(String text) {
        server.getPlayerList().broadcastSystemMessage(Component.literal(text), false);
    }

    /** Sends a chat line after a human-like typing delay. */
    private static void type(String bot, Personality p, String text, int extraDelay) {
        int delay = extraDelay + 10 + (int) (text.length() * p.ticksPerChar * number("typing", 100) / 100);
        later(delay, () -> { if (MEMORY.flag("chat")) broadcast("<" + MEMORY.get("prefix|" + bot, "") + bot + "> " + text); });
    }

    private static int number(String key, int fallback) {
        int v = MEMORY.number("setting|" + key);
        return v > 0 ? v : fallback;
    }

    static void chat(BotEntity bot, String text) {
        if (MEMORY.flag("chat")) type(bot.botName(), bot.personality(), text, 0);
    }

    static List<ServerPlayer> players() { return server.getPlayerList().getPlayers(); }

    /** Reaction to an event. Each bot waits at least 4 seconds between lines. */
    public static void say(BotEntity bot, Event event, String other) {
        String name = bot.botName();
        Personality p = bot.personality();
        if (!MEMORY.flag("chat") || time < NEXT_CHAT.getOrDefault(name, 0L) || RANDOM.nextDouble() > p.talk) return;
        NEXT_CHAT.put(name, time + 80);
        type(name, p, BRAIN.line(name, p, event, other), 0);
    }

    public static void tick() {
        if (server == null) return;
        time++;
        List<Task> due = new ArrayList<>();
        TASKS.removeIf(t -> t.at() <= time && due.add(t));
        due.forEach(t -> t.run().run());
        if (time % (number("chatrate", 30) * 20L) == 0) randomChat();
        if (time % 1800 == 0) Extras.randomEvent();
        if (time % 40 == 0) TabList.sync(server);
        if (time % 200 == 0) autoFight();
        if (time % 1200 == 0 && MEMORY.flag("memory")) save();
    }

    private static void randomChat() {
        List<BotEntity> bots = bots();
        if (!MEMORY.flag("chat") || bots.size() < 2 || RANDOM.nextBoolean()) return;
        Collections.shuffle(bots, RANDOM);
        BotEntity a = bots.get(0), b = bots.get(1);
        if (MEMORY.flag("memory")) MEMORY.relate(a.botName(), b.botName(), 1);
        if (!AiChat.enabled()) { scripted(a, b); return; }
        AiChat.ask("You write banter between two Minecraft players.", "Write 4 short chat lines alternating between "
                + AiChat.describe(a) + " and " + AiChat.describe(b) + ", starting with the first. "
                + "One line each, no names or numbering.", text -> {
            int delay = 0, i = 0;
            for (String line : text.split("\n")) {
                if (line.isBlank() || i == 4) continue;
                BotEntity who = i++ % 2 == 0 ? a : b;
                type(who.botName(), who.personality(), AiChat.clip(line), delay);
                delay += 60;
            }
        }, () -> scripted(a, b));
    }

    private static void scripted(BotEntity a, BotEntity b) {
        String[] lines = BRAIN.conversation();
        int delay = 0;
        for (int i = 0; i < lines.length; i++) {
            BotEntity who = i % 2 == 0 ? a : b;
            type(who.botName(), who.personality(), BRAIN.typo(lines[i], who.personality().typo), delay);
            delay += 60;
        }
    }

    private static void autoFight() {
        if (!MEMORY.flag("autofight")) return;
        List<BotEntity> idle = bots();
        idle.removeIf(b -> b.getTarget() != null || b.getHealth() < b.getMaxHealth());
        Collections.shuffle(idle, RANDOM);
        if (RANDOM.nextInt(4) == 0) { // challenge the strongest
            BotEntity best = idle.stream().max(Comparator.comparingInt(b -> MEMORY.wins(b.botName()))).orElse(null);
            if (best != null) { idle.remove(best); idle.add(best); Collections.reverse(idle); }
        }
        for (BotEntity a : idle) for (BotEntity b : idle) {
            if (a != b && a.level() == b.level() && a.distanceTo(b) < 24 && !a.allied(b)) {
                duel(a, b);
                return;
            }
        }
    }

    public static void duel(BotEntity a, BotEntity b) {
        a.setTarget(b);
        b.setTarget(a);
        say(a, Event.START, b.botName());
    }

    public static void onChat(ServerPlayer player, String message) {
        String who = player.getGameProfile().getName();
        String lower = message.toLowerCase(Locale.ROOT);
        Extras.onChat(player, lower);
        List<BotEntity> bots = bots();
        if (bots.isEmpty()) return;
        BotEntity named = bots.stream()
                .filter(b -> lower.matches(".*(?<![a-z0-9_])" + b.botName().toLowerCase(Locale.ROOT) + "(?![a-z0-9_]).*"))
                .findFirst().orElse(null);
        BotEntity bot = named != null ? named : bots.get(RANDOM.nextInt(bots.size()));
        boolean repeat = MEMORY.flag("memory") && MEMORY.heard(who, message);
        if (lower.contains("1v1")) {
            say(bot, Event.CHALLENGED, who);
            later(60, () -> { if (bot.isAlive() && !player.isCreative() && !player.isSpectator()) bot.setTarget(player); });
        } else if (AiChat.enabled() && (named != null || lower.matches(".*\\b(hi|hello|yo|hey|sup)\\b.*")
                || RANDOM.nextInt(4) == 0)) {
            AiChat.reply(bot, who, message, text -> chat(bot, text), () -> say(bot, Event.IDLE_REPLY, who));
        } else if (repeat) {
            say(bot, Event.REPEAT, who);
        } else if (lower.matches(".*\\b(hi|hello|yo|hey|sup)\\b.*")) {
            say(bot, Event.HELLO, who);
        } else if (named != null || RANDOM.nextInt(4) == 0) {
            say(bot, Event.IDLE_REPLY, who);
        }
    }

    public static void onJoin(ServerPlayer player) {
        String who = player.getGameProfile().getName();
        later(60, () -> {
            List<BotEntity> bots = bots();
            if (bots.isEmpty()) return;
            BotEntity b = bots.get(RANDOM.nextInt(bots.size()));
            say(b, MEMORY.timesBeat(who, b.botName()) > 0 ? Event.REVENGE : Event.JOIN, who);
        });
    }
}
