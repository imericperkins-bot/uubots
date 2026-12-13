package com.uubots.core;

import java.util.*;

/** Single-elimination queue: the first two fight, the winner goes to the back. */
public class Tournament {
    private final Deque<String> queue = new ArrayDeque<>();

    public Tournament(List<String> names) { queue.addAll(names); }

    public String[] match() {
        if (queue.size() < 2) return null;
        Iterator<String> i = queue.iterator();
        return new String[]{i.next(), i.next()};
    }

    /** Returns false if the loser is not in the current match. */
    public boolean lost(String loser) {
        String[] m = match();
        if (m == null || !(m[0].equals(loser) || m[1].equals(loser))) return false;
        queue.poll();
        queue.poll();
        queue.add(m[0].equals(loser) ? m[1] : m[0]);
        return true;
    }

    public String champion() { return queue.size() == 1 ? queue.peek() : null; }
}
