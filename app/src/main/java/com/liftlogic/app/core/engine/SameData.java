package com.liftlogic.app.core.engine;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Compares two documents field by field, down to the last set. It gives the answer that comparing their
 * JSON gives, without writing the JSON: a year of workouts is compared right after every start.
 */
final class SameData {
    private static final Map<Class<?>, List<Field>> FIELDS = new ConcurrentHashMap<>();

    private SameData() {
    }

    /** The saved fields of a class and of the classes above it. */
    static List<Field> fields(Class<?> type) {
        List<Field> known = FIELDS.get(type);
        if (known != null) {
            return known;
        }
        List<Field> found = new ArrayList<>();
        for (Class<?> one = type; one != null && one != Object.class; one = one.getSuperclass()) {
            for (Field field : one.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers()) && !Modifier.isTransient(field.getModifiers())
                        && !field.isSynthetic()) {
                    field.setAccessible(true);
                    found.add(field);
                }
            }
        }
        FIELDS.put(type, found);
        return found;
    }

    static Object read(Field field, Object owner) {
        try {
            return field.get(owner);
        } catch (IllegalAccessException impossible) {
            throw new IllegalStateException(field.getName(), impossible);
        }
    }

    static boolean same(Object a, Object b) {
        if (a == b) {
            return true;
        }
        if (a == null || b == null) {
            return false;
        }
        if (a instanceof Number && b instanceof Number) {
            return sameNumber((Number) a, (Number) b);
        }
        if (a instanceof Collection && b instanceof Collection) {
            return sameItems((Collection<?>) a, (Collection<?>) b);
        }
        if (a instanceof Map && b instanceof Map) {
            return sameEntries((Map<?, ?>) a, (Map<?, ?>) b);
        }
        if (a.getClass() != b.getClass()) {
            return false;
        }
        if (a instanceof Enum || a.getClass().getName().startsWith("java.")) {
            return a.equals(b);
        }
        for (Field field : fields(a.getClass())) {
            if (!same(read(field, a), read(field, b))) {
                return false;
            }
        }
        return true;
    }

    /** 5 is the same as 5L and as 5.0: the cloud and the phone keep numbers in different types. */
    private static boolean sameNumber(Number a, Number b) {
        if (whole(a) && whole(b)) {
            return a.longValue() == b.longValue();
        }
        double first = a.doubleValue();
        double second = b.doubleValue();
        return first == second || Double.isNaN(first) && Double.isNaN(second);
    }

    private static boolean whole(Number number) {
        return number instanceof Integer || number instanceof Long || number instanceof Short
                || number instanceof Byte;
    }

    private static boolean sameItems(Collection<?> a, Collection<?> b) {
        if (a.size() != b.size()) {
            return false;
        }
        Iterator<?> other = b.iterator();
        for (Object item : a) {
            if (!same(item, other.next())) {
                return false;
            }
        }
        return true;
    }

    /** An entry without a value is the same as no entry: neither is written. */
    private static boolean sameEntries(Map<?, ?> a, Map<?, ?> b) {
        for (Map.Entry<?, ?> entry : a.entrySet()) {
            if (!same(entry.getValue(), b.get(entry.getKey()))) {
                return false;
            }
        }
        for (Map.Entry<?, ?> entry : b.entrySet()) {
            if (!a.containsKey(entry.getKey()) && Objects.nonNull(entry.getValue())) {
                return false;
            }
        }
        return true;
    }
}
