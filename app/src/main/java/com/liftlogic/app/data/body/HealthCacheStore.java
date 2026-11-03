package com.liftlogic.app.data.body;

import java.util.HashMap;
import java.util.Map;

/**
 * The door from the health package to the dated read copy inside the
 * account's database. The work runs on the account's background thread and
 * the answer comes back on the main thread.
 */
public final class HealthCacheStore {

    public interface Reader {
        /** @param payloads kind to (day to (origin to JSON)); readAt is 0 when nothing is cached */
        void onRead(Map<String, Map<Long, Map<String, String>>> payloads, long readAt);
    }

    private HealthCacheStore() {
    }

    public static void replace(BodyRepository repository, String kind, long fromDay,
                               Map<Long, Map<String, String>> payload, long readAt) {
        repository.run(() -> repository.store().replaceCache(kind, fromDay, payload, readAt));
    }

    public static void read(BodyRepository repository, String[] kinds, Reader reader) {
        repository.run(() -> {
            Map<String, Map<Long, Map<String, String>>> result = new HashMap<>();
            long newest = 0;
            for (String kind : kinds) {
                long[] readAt = new long[1];
                result.put(kind, repository.store().cache(kind, readAt));
                newest = Math.max(newest, readAt[0]);
            }
            long at = newest;
            repository.post(() -> reader.onRead(result, at));
        });
    }
}
