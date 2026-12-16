package com.liftlogic.app.core.engine;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

/**
 * Remembers how each document looked when it was last read or written, and tells which of its
 * fields are different now. Only those are sent, so a change made on another phone in another
 * field of the same document is not overwritten with the old value.
 */
public final class FieldChanges {

    private static final Gson JSON = new GsonBuilder().serializeSpecialFloatingPointValues().create();

    private final Map<String, JsonObject> known = new HashMap<>();

    private static JsonObject tree(Object document) {
        return JSON.toJsonTree(document).getAsJsonObject();
    }

    /** The document is now the same here and in the cloud. */
    public void remember(String id, Object document) {
        known.put(id, tree(document));
    }

    /** This one field is now the same here and in the cloud. Changes of other fields still wait to be saved. */
    public void remember(String id, Object document, String field) {
        JsonObject saved = known.get(id);
        if (saved != null) {
            JsonElement now = tree(document).get(field);
            if (now == null) {
                saved.remove(field);
            } else {
                saved.add(field, now);
            }
        }
    }

    /** These fields were not accepted, so the next save sends them again. */
    public void notSaved(String id, Collection<String> fields) {
        JsonObject saved = known.get(id);
        if (saved != null) {
            for (String field : fields) {
                saved.remove(field);
                // A missing field and an empty one look the same, so the mark differs from both.
                saved.addProperty(field, "\u0000not saved");
            }
        }
    }

    public void clear() {
        known.clear();
    }

    /**
     * The names of the fields that changed since {@link #remember}.
     *
     * @param empty a new document of the same kind. It is the measure when this one was never
     *              read here: the cloud may have a copy with more in it.
     */
    public List<String> since(String id, Object document, Object empty) {
        JsonObject before = known.get(id);
        return different(before != null ? before : tree(empty), tree(document));
    }

    /** The names of the fields that are different in two documents of the same kind. */
    public static List<String> between(Object before, Object after) {
        return different(tree(before), tree(after));
    }

    private static List<String> different(JsonObject before, JsonObject after) {
        TreeSet<String> names = new TreeSet<>(before.keySet());
        names.addAll(after.keySet());
        names.removeIf(name -> Objects.equals(before.get(name), after.get(name)));
        return new ArrayList<>(names);
    }

    /**
     * Takes over the fields that are different, and nothing else. The object stays the same, so
     * a screen that holds it, or a part of it that did not change, keeps working with live data.
     */
    public static <T> List<String> update(T target, T source) {
        TreeSet<String> names = new TreeSet<>();
        for (Field field : SameData.fields(target.getClass())) {
            Object fresh = SameData.read(field, source);
            if (SameData.same(SameData.read(field, target), fresh)) {
                continue;
            }
            try {
                field.set(target, fresh);
            } catch (IllegalAccessException impossible) {
                throw new IllegalStateException(field.getName(), impossible);
            }
            names.add(field.getName());
        }
        return new ArrayList<>(names);
    }
}
