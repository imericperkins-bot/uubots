package com.uubots;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.uubots.core.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.*;
import java.util.function.BiConsumer;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public final class Commands {
    private record Good(Item item, int price) {}
    private static final Map<String, Good> GOODS = new LinkedHashMap<>();
    static {
        GOODS.put("bread", new Good(Items.BREAD, 4));
        GOODS.put("golden_apple", new Good(Items.GOLDEN_APPLE, 30));
        GOODS.put("diamond", new Good(Items.DIAMOND, 50));
        GOODS.put("ender_pearl", new Good(Items.ENDER_PEARL, 20));
    }

    static void reply(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendSuccess(() -> Component.literal(text), false);
    }

    static String word(CommandContext<CommandSourceStack> c, String name) {
        return StringArgumentType.getString(c, name);
    }

    static BotEntity bot(CommandContext<CommandSourceStack> c, String arg) {
        BotEntity b = BotManager.find(word(c, arg));
        if (b == null) reply(c, "No loaded bot named " + word(c, arg));
        return b;
    }

    interface Action { void run(CommandContext<CommandSourceStack> c) throws CommandSyntaxException; }

    /** Builds "/uubots name <args...>". op = needs permission level 2. */
    static LiteralArgumentBuilder<CommandSourceStack> cmd(String name, boolean op, Action action, String... args) {
        LiteralArgumentBuilder<CommandSourceStack> root = literal(name);
        if (op) root.requires(s -> s.hasPermission(2));
        if (args.length == 0) return root.executes(c -> { action.run(c); return 1; });
        var node = argument(args[args.length - 1], StringArgumentType.word()).executes(c -> { action.run(c); return 1; });
        for (int i = args.length - 2; i >= 0; i--) node = argument(args[i], StringArgumentType.word()).then(node);
        return root.then(node);
    }

    private static void toggle(LiteralArgumentBuilder<CommandSourceStack> root, String setting) {
        root.then(cmd(setting, true, c -> {
            String v = word(c, "value").equalsIgnoreCase("off") ? "off" : "on";
            BotManager.MEMORY.set("setting|" + setting, v);
            reply(c, setting + " is " + v);
        }, "value"));
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = literal("uubots");
        Memory m = BotManager.MEMORY;

        root.then(cmd("spawn", true, c -> {
            String name = word(c, "name");
            if (!name.matches("[A-Za-z0-9_]{1,16}")) { reply(c, "Use 1-16 letters, numbers or _"); return; }
            if (BotManager.find(name) != null) { reply(c, name + " already exists"); return; }
            var world = c.getSource().getLevel();
            BotEntity b = UUBots.BOT.create(world);
            if (b == null) return;
            var at = c.getSource().getPosition();
            b.moveTo(at.x, at.y, at.z, 0, 0);
            b.setHome(at.x, at.y, at.z);
            b.setCustomName(Component.literal(name));
            b.setCustomNameVisible(true);
            b.difficulty = Difficulty.parse(m.get("setting|difficulty", ""), Difficulty.NORMAL);
            b.equip(BotEntity.Style.SWORD);
            if (m.get("personality|" + name, null) == null) {
                Personality[] all = Personality.values();
                m.set("personality|" + name, all[BotManager.RANDOM.nextInt(all.length)].name());
            }
            world.addFreshEntity(b);
            reply(c, "Spawned " + name + " (" + b.personality() + ")");
        }, "name"));

        root.then(cmd("remove", true, c -> {
            int n = 0;
            for (BotEntity b : BotManager.bots())
                if (word(c, "name").equalsIgnoreCase("all") || b.botName().equalsIgnoreCase(word(c, "name"))) { b.discard(); n++; }
            if (word(c, "name").equalsIgnoreCase("all")) BotManager.cancelRespawns();
            reply(c, "Removed " + n);
        }, "name"));

        root.then(cmd("list", false, c -> reply(c, String.join(", ", BotManager.bots().stream()
                .map(b -> b.botName() + " [" + b.personality() + ", " + b.difficulty + "]").toList()))));

        root.then(cmd("fight", false, c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            BotEntity b = bot(c, "bot");
            if (b == null) return;
            if (p.isCreative() || p.isSpectator()) { reply(c, "Switch to survival first"); return; }
            b.setTarget(p);
            BotManager.say(b, ChatBrain.Event.CHALLENGED, p.getGameProfile().getName());
        }, "bot"));

        root.then(cmd("duel", true, c -> {
            BotEntity a = bot(c, "first"), b = bot(c, "second");
            if (a != null && b != null && a != b) BotManager.duel(a, b);
        }, "first", "second"));

        root.then(cmd("stop", true, c -> { BotManager.bots().forEach(BotEntity::calm); reply(c, "Fights stopped"); }));

        root.then(cmd("difficulty", true, c -> {
            Difficulty d = Difficulty.parse(word(c, "level"), null);
            if (d == null) { reply(c, "Levels: " + Arrays.toString(Difficulty.values())); return; }
            m.set("setting|difficulty", d.name());
            BotManager.bots().forEach(b -> b.difficulty = d);
            reply(c, "Difficulty: " + d);
        }, "level"));

        root.then(cmd("personality", true, c -> {
            BotEntity b = bot(c, "bot");
            Personality p = Personality.parse(word(c, "type"), null);
            if (p == null) reply(c, "Types: " + Arrays.toString(Personality.values()));
            else if (b != null) { m.set("personality|" + b.botName(), p.name()); reply(c, b.botName() + " is now " + p); }
        }, "bot", "type"));

        root.then(cmd("style", true, c -> {
            BotEntity b = bot(c, "bot");
            if (b == null) return;
            for (BotEntity.Style s : BotEntity.Style.values())
                if (s.name().equalsIgnoreCase(word(c, "style"))) { b.equip(s); reply(c, b.botName() + " uses " + s); return; }
            reply(c, "Styles: " + Arrays.toString(BotEntity.Style.values()));
        }, "bot", "style"));

        root.then(cmd("team", true, c -> {
            BotEntity b = bot(c, "bot");
            if (b != null) { b.team = word(c, "team"); b.calm(); reply(c, b.botName() + " joined " + b.team); }
        }, "bot", "team"));

        root.then(cmd("stats", false, c -> {
            String n = word(c, "name");
            reply(c, n + ": " + m.wins(n) + " wins, " + m.losses(n) + " losses, " + m.balance(n)
                    + " coins, last beaten by " + m.lastKiller(n));
        }, "name"));

        root.then(cmd("friends", false, c -> reply(c, "Friends: " + m.relations(word(c, "name"), true)), "name"));
        root.then(cmd("rivalries", false, c -> reply(c, "Rivalries: " + m.relations(null, false))));

        root.then(cmd("shop", false, c -> {
            String n = word(c, "bot");
            StringBuilder s = new StringBuilder(n + "'s shop:");
            GOODS.forEach((k, g) -> s.append(' ').append(k).append('=').append(g.price()));
            reply(c, s + " (bots buy at half price)");
        }, "bot"));

        root.then(cmd("buy", false, c -> trade(c, (p, b) -> {
            Good g = GOODS.get(word(c, "item"));
            String buyer = p.getGameProfile().getName();
            if (g == null) reply(c, "Items: " + GOODS.keySet());
            else if (!m.pay(buyer, b.botName(), g.price())) reply(c, "You only have " + m.balance(buyer) + " coins");
            else {
                ItemStack stack = new ItemStack(g.item());
                if (!p.getInventory().add(stack)) p.drop(stack, false);
                reply(c, "Bought " + word(c, "item") + " from " + b.botName());
            }
        }), "bot", "item"));

        root.then(cmd("sell", false, c -> trade(c, (p, b) -> {
            ItemStack held = p.getMainHandItem();
            for (Good g : GOODS.values()) {
                if (!held.is(g.item())) continue;
                if (m.pay(b.botName(), p.getGameProfile().getName(), g.price() / 2)) {
                    held.shrink(1);
                    reply(c, "Sold 1 for " + g.price() / 2 + " coins");
                } else reply(c, b.botName() + ": im broke 💀");
                return;
            }
            reply(c, "Hold one of: " + GOODS.keySet());
        }), "bot"));

        for (String s : new String[]{"chat", "memory", "economy", "autofight", "events", "ai"}) toggle(root, s);
        Extras.register(root);
        dispatcher.register(root);
    }

    private static void trade(CommandContext<CommandSourceStack> c, BiConsumer<ServerPlayer, BotEntity> deal) {
        ServerPlayer p = c.getSource().getPlayer();
        BotEntity b = bot(c, "bot");
        if (p == null || b == null) return;
        if (!BotManager.MEMORY.flag("economy")) reply(c, "Economy is off");
        else if (p.distanceTo(b) > 8) reply(c, "Get closer to " + b.botName());
        else deal.accept(p, b);
    }
}
