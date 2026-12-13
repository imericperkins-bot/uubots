package com.uubots.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Everything that survives a restart, stored as one properties file per world. */
public class Memory {
    public static final int FRIEND = 5, RIVAL = -5;
    private final Properties data = new Properties();

    private static String key(String... parts) { return String.join("|", parts).toLowerCase(Locale.ROOT); }

    public String get(String k, String fallback) { return data.getProperty(k.toLowerCase(Locale.ROOT), fallback); }
    public void set(String k, String v) { data.setProperty(k.toLowerCase(Locale.ROOT), v); }
    public int number(String k) {
        try { return Integer.parseInt(get(k, "0")); } catch (NumberFormatException e) { return 0; }
    }
    private void add(String k, int n) { set(k, Integer.toString(number(k) + n)); }

    public boolean flag(String name) { return !get("setting|" + name, "on").equals("off"); }

    public void recordFight(String winner, String loser) {
        add(key("wins", winner), 1);
        add(key("losses", loser), 1);
        add(key("beat", winner, loser), 1);
        set(key("lastkiller", loser), winner);
        relate(winner, loser, -2);
    }

    public int wins(String n) { return number(key("wins", n)); }
    public int losses(String n) { return number(key("losses", n)); }
    public int timesBeat(String winner, String loser) { return number(key("beat", winner, loser)); }
    public String lastKiller(String n) { return get(key("lastkiller", n), null); }

    /** Relationship is symmetric: the names are sorted so both sides read the same score. */
    private String pair(String a, String b) {
        return a.compareToIgnoreCase(b) < 0 ? key("rel", a, b) : key("rel", b, a);
    }
    public int relation(String a, String b) { return number(pair(a, b)); }
    public void relate(String a, String b, int delta) {
        set(pair(a, b), Integer.toString(Math.max(-20, Math.min(20, relation(a, b) + delta))));
    }

    /** Lists friends (positive = true) or rivals of one name, or all rival pairs when name is null. */
    public List<String> relations(String name, boolean positive) {
        List<String> out = new ArrayList<>();
        for (String k : new TreeSet<>(data.stringPropertyNames())) {
            String[] p = k.split("\\|");
            if (p.length != 3 || !p[0].equals("rel")) continue;
            int v = number(k);
            if (positive ? v < FRIEND : v > RIVAL) continue;
            if (name == null) out.add(p[1] + " vs " + p[2]);
            else if (p[1].equalsIgnoreCase(name)) out.add(p[2]);
            else if (p[2].equalsIgnoreCase(name)) out.add(p[1]);
        }
        return out;
    }

    /** Returns true if this player said exactly the same thing last time. */
    public boolean heard(String player, String message) {
        boolean repeat = message.equalsIgnoreCase(get(key("said", player), ""));
        set(key("said", player), message);
        return repeat;
    }

    public int balance(String n) { return Integer.parseInt(get(key("coins", n), "100")); }
    public int stock(String bot, String item) { return number(key("stock", bot, item)); }
    public void stock(String bot, String item, int delta) { add(key("stock", bot, item), delta); }

    /** Moves coins; fails without changing anything if the payer cannot afford it. */
    public boolean pay(String from, String to, int amount) {
        if (amount <= 0 || balance(from) < amount) return false;
        set(key("coins", from), Integer.toString(balance(from) - amount));
        set(key("coins", to), Integer.toString(balance(to) + amount));
        return true;
    }

    public void load(Path file) throws IOException {
        data.clear();
        if (!Files.exists(file)) return;
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) { data.load(r); }
    }

    public void save(Path file) throws IOException {
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) { data.store(w, "UU Bots memory"); }
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
