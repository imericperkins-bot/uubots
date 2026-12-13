package com.uubots.core;

import java.util.*;

/** Picks what a bot says. Add your own lines here. {o} is replaced by the other player's name. */
public class ChatBrain {
    public enum Event { START, WIN, LOSE, LOW, COMBOED, RUNNER, JOIN, HELLO, CHALLENGED, REMATCH, CLOSE, TILT, REPEAT, REVENGE, IDLE_REPLY }

    private final Random random;
    private final Map<String, Deque<String>> recent = new HashMap<>();

    public ChatBrain(Random random) { this.random = random; }

    private final Map<String, List<String>> custom = new HashMap<>();

    /** Optional file with lines like WIN|TOXIC|too easy {o}  or  HELLO|ANY|howdy */
    public void load(java.nio.file.Path file) throws java.io.IOException {
        custom.clear();
        if (!java.nio.file.Files.exists(file)) return;
        for (String raw : java.nio.file.Files.readAllLines(file)) {
            String[] p = raw.split("\\|", 3);
            if (p.length == 3 && !p[2].isBlank())
                custom.computeIfAbsent((p[0] + "|" + p[1]).toUpperCase(Locale.ROOT), k -> new ArrayList<>()).add(p[2]);
        }
    }

    private static String[] general(Event e) {
        return switch (e) {
            case START -> new String[]{"gl hf", "gl {o}", "ready?"};
            case WIN -> new String[]{"gg", "GG {o}", "gg wp"};
            case LOSE -> new String[]{"gg", "REMATCH?", "1 more?", "BRO WHAT 😭"};
            case LOW -> new String[]{"IM LOW!", "half a heart bruh"};
            case COMBOED -> new String[]{"STOP COMBOING ME", "bro the combo WTF"};
            case RUNNER -> new String[]{"WHY YOU RUNNING 💀", "{o} come back lol"};
            case JOIN -> new String[]{"Welcome {o}!", "yo {o}"};
            case HELLO -> new String[]{"yo", "yo {o}", "sup"};
            case CHALLENGED -> new String[]{"BET", "ok 1v1, dont cry after"};
            case REMATCH -> new String[]{"1 more?", "run it back"};
            case CLOSE -> new String[]{"THAT WAS CLOSE", "ngl {o} almost had me"};
            case TILT -> new String[]{"NAH IM DONE 💀", "{o} again?? bruh"};
            case REPEAT -> new String[]{"you already said that lol", "bro is on repeat"};
            case REVENGE -> new String[]{"i remember you {o}. last time was luck", "{o}! you owe me a rematch"};
            case IDLE_REPLY -> new String[]{"real", "LOL", "nah", "maybe", "bruh"};
        };
    }

    private static String[] flavour(Personality p, Event e) {
        if (e == Event.WIN) return switch (p) {
            case TOXIC -> new String[]{"GG EZ", "EZ", "{o} uninstall LMAO"};
            case FRIENDLY -> new String[]{"gg {o}, you did great!"};
            case SWEATY -> new String[]{"gg, your strafing needs work"};
            case FUNNY -> new String[]{"gg, my sword did all the work"};
            case PRO -> new String[]{"expected.", "gg. as usual"};
            case NOOB -> new String[]{"WAIT I WON??", "how did i do that"};
            default -> null;
        };
        if (e == Event.LOSE) return switch (p) {
            case TOXIC -> new String[]{"hacks. 100%", "lag, doesnt count"};
            case FRIENDLY -> new String[]{"gg {o}, nice one!"};
            case RAGE -> new String[]{"WTF", "NO WAY. REMATCH NOW", "{o} is CHEATING"};
            case FUNNY -> new String[]{"i let you win (i did not)", "my keyboard was eating a sandwich"};
            case NOOB -> new String[]{"i pressed the wrong button", "which key is block again"};
            default -> null;
        };
        return null;
    }

    public String line(String bot, Personality p, Event e, String other) {
        String[] special = flavour(p, e);
        String[] pool = special != null ? special : general(e);
        List<String> own = custom.getOrDefault(e + "|" + p, custom.get(e + "|ANY"));
        if (own != null) pool = own.toArray(new String[0]);
        Deque<String> seen = recent.computeIfAbsent(bot, k -> new ArrayDeque<>());
        String pick = pool[random.nextInt(pool.length)];
        for (int i = 0; i < 6 && seen.contains(pick); i++) pick = pool[random.nextInt(pool.length)];
        seen.add(pick);
        if (seen.size() > 4) seen.remove();
        return typo(pick.replace("{o}", other == null ? "" : other).trim(), p.typo);
    }

    /** Swaps two neighbouring letters now and then. */
    public String typo(String s, double chance) {
        if (s.length() < 4 || random.nextDouble() >= chance) return s;
        int i = 1 + random.nextInt(s.length() - 2);
        if (!Character.isLetter(s.charAt(i)) || !Character.isLetter(s.charAt(i + 1))) return s;
        return s.substring(0, i) + s.charAt(i + 1) + s.charAt(i) + s.substring(i + 2);
    }

    /** Short scripted exchanges; lines alternate between two bots. */
    public String[] conversation() {
        String[][] talks = {
            {"who is the best here", "me obviously", "you lost to a zombie yesterday", "that zombie was HACKING"},
            {"anyone selling golden apples?", "for you? 500 coins", "BRO", "take it or leave it"},
            {"story time: i hit a 10 combo once", "on what", "...an armor stand", "LMAO"},
            {"sword or axe", "axe. shields hate it", "skill issue weapon", "say that in a 1v1"},
            {"why did the creeper cross the road", "why", "to blow up your house", "that wasnt even a joke 💀"},
        };
        return talks[random.nextInt(talks.length)];
    }
}
