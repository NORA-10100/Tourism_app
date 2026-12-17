package com.example.kakeibo.spot;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 外部 API の呼び出し回数を抑えるための、有効期限付きの簡易インメモリキャッシュです。
 */
final class ExpiringCache<K, V> {

    private final long ttlNanos;
    private final int maxEntries;
    private final Map<K, Entry<V>> entries = new ConcurrentHashMap<>();

    ExpiringCache(Duration ttl, int maxEntries) {
        this.ttlNanos = Math.max(1, ttl.toNanos());
        this.maxEntries = Math.max(1, maxEntries);
    }

    V get(K key) {
        Entry<V> current = entries.get(key);
        if (current == null) {
            return null;
        }
        if (current.expiresAt() <= System.nanoTime()) {
            entries.remove(key, current);
            return null;
        }
        return current.value();
    }

    void put(K key, V value) {
        if (value == null) {
            return;
        }
        long now = System.nanoTime();
        entries.put(key, new Entry<>(value, now + ttlNanos));
        trim(now);
    }

    V getOrLoad(K key, Supplier<V> loader) {
        long now = System.nanoTime();
        Entry<V> current = entries.get(key);
        if (current != null && current.expiresAt() > now) {
            return current.value();
        }
        V value = loader.get();
        if (value == null) {
            return null;
        }
        entries.put(key, new Entry<>(value, now + ttlNanos));
        trim(now);
        return value;
    }

    private void trim(long now) {
        if (entries.size() <= maxEntries) {
            return;
        }
        entries.entrySet().removeIf(entry -> entry.getValue().expiresAt() <= now);
        if (entries.size() > maxEntries) {
            int excess = entries.size() - maxEntries;
            entries.keySet().stream().limit(excess).toList().forEach(entries::remove);
        }
    }

    private record Entry<V>(V value, long expiresAt) {
    }
}
