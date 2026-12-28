package com.voidrecord;

import net.minecraft.resources.Identifier;

import java.util.*;

/** Several players often hear the same sound at the same time. This finds out who was closest to it. */
final class Contest {
    /** How many ticks to wait for others who heard it too, because their connections aren't equally fast. */
    private static final int WAIT = 10;
    /** How many ticks a sound is kept for a player: the closest one while they have something like a chest open, or the one who voices the rest of a mob. */
    private static final int KEEP = 300;

    record Listener(UUID player, float distance, boolean ready) {}

    private record Round(long end, Map<UUID, Listener> listeners) {}

    private record Kept(UUID player, long until) {}

    private final Map<Identifier, Round> rounds = new LinkedHashMap<>();
    private final Map<Identifier, Kept> kept = new HashMap<>();

    /** Who this sound is kept for, or null. */
    UUID keptFor(Identifier key, long now) {
        Kept k = kept.get(key);
        return k == null || k.until < now ? null : k.player;
    }

    void keep(Identifier key, UUID player, long now) { kept.put(key, new Kept(player, now + KEEP)); }

    void release(Identifier key) { kept.remove(key); }

    void releaseAll(UUID player) { kept.values().removeIf(k -> k.player.equals(player)); }

    /** They're still recording, so the time starts over for everything that's kept for them. */
    void renew(UUID player, long now) { kept.replaceAll((key, k) -> k.player.equals(player) && k.until >= now ? new Kept(player, now + KEEP) : k); }

    void add(Identifier key, Listener listener, long now) {
        rounds.computeIfAbsent(key, k -> new Round(now + WAIT, new HashMap<>())).listeners
                .merge(listener.player, listener, (a, b) -> new Listener(a.player, Math.min(a.distance, b.distance), b.ready));
    }

    void leave(UUID player) {
        rounds.values().forEach(r -> r.listeners.remove(player));
        releaseAll(player);
    }

    /** All rounds that are over, with the closest listeners first. */
    Map<Identifier, List<Listener>> finished(long now) {
        if (rounds.isEmpty()) return Map.of();
        Map<Identifier, List<Listener>> out = new LinkedHashMap<>();
        rounds.forEach((key, round) -> {
            if (round.end <= now) out.put(key, round.listeners.values().stream().sorted(Comparator.comparingDouble(Listener::distance)).toList());
        });
        rounds.keySet().removeAll(out.keySet());
        return out;
    }
}
