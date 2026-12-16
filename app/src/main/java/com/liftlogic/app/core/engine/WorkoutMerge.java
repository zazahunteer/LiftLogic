package com.liftlogic.app.core.engine;

import com.google.gson.Gson;
import com.liftlogic.app.core.model.PlannedExercise;
import com.liftlogic.app.core.model.SetEntry;
import com.liftlogic.app.core.model.SetRevision;
import com.liftlogic.app.core.model.Workout;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Set identity and ancestry, not arrival order or device clock, determine synchronization. */
public final class WorkoutMerge {
    private static final Gson JSON = new Gson();

    public static void normalize(Workout w) {
        int i = 0;
        for (SetEntry s : w.getSets()) {
            if (s.getId() == null) {
                s.setId("legacy:" + w.getId() + ":" + i + ":" + s.getTimeMillis() + ":" + s.getExerciseId());
            }
            if (s.getVersionId() == null) {
                s.setVersionId(s.getId() + ":initial");
            }
            i++;
        }
    }

    private static final String RESTORED = "-r";

    public static String key(SetEntry s) {
        return s.getVersionId() + ":" + Double.toHexString(s.getWeight()) + ":" + s.getReps() + ":" + s.getRir() + ":"
                + s.getType() + ":" + s.getEffortRecorded() + ":" + s.getNote();
    }

    private static boolean contains(SetEntry s, String key) {
        for (SetRevision r : s.getPreviousValues()) {
            if (key.equals(r.key)) {
                return true;
            }
        }
        return false;
    }

    public static void edited(SetEntry s) {
        String old = key(s);
        if (!contains(s, old)) {
            s.getPreviousValues().add(SetRevision.of(s));
        }
        s.setVersionId(UUID.randomUUID().toString());
        s.setSyncConflict(false);
    }

    public static void remove(Workout w, SetEntry s) {
        if (s.getId() != null && !w.getDeletedSetIds().contains(s.getId())) {
            w.getDeletedSetIds().add(s.getId());
        }
        w.getSets().removeIf(value -> s.getId() != null ? s.getId().equals(value.getId()) : s == value);
    }

    /**
     * Brings a removed set back in its place. It gets a new id: the old one is marked as deleted
     * and any copy of the workout that knows this mark would remove the set again.
     */
    public static void restore(Workout w, SetEntry removed) {
        SetEntry set = JSON.fromJson(JSON.toJson(removed), SetEntry.class);
        String id = set.getId();
        while (w.getDeletedSetIds().contains(id)) {
            id += RESTORED;
        }
        for (SetEntry present : w.getSets()) {
            if (Objects.equals(id, present.getId())) {
                return;
            }
        }
        set.setId(id);
        w.getSets().add(set);
        w.getSets().sort(Comparator.comparingLong(SetEntry::getTimeMillis));
    }

    private static SetEntry mergeSet(SetEntry remote, SetEntry local) {
        String a = key(remote), b = key(local);
        boolean same = a.equals(b), localAfter = contains(local, a), remoteAfter = contains(remote, b);
        SetEntry chosen = remoteAfter && !localAfter ? remote : local, other = chosen == local ? remote : local;
        Map<String, SetRevision> history = new LinkedHashMap<>();
        for (SetRevision r : other.getPreviousValues()) {
            history.put(r.key, r);
        }
        for (SetRevision r : chosen.getPreviousValues()) {
            history.put(r.key, r);
        }
        if (!same) {
            history.put(key(other), SetRevision.of(other));
        }
        history.remove(key(chosen));
        chosen.setPreviousValues(new ArrayList<>(history.values()));
        boolean equalValues =
                Double.compare(remote.getWeight(), local.getWeight()) == 0 && remote.getReps() == local.getReps()
                        && remote.getRir() == local.getRir() && Objects.equals(remote.getType(),
                        local.getType()) && Objects.equals(remote.getNote(), local.getNote())
                        && Objects.equals(remote.getEffortRecorded(), local.getEffortRecorded());
        if (!same && !localAfter && !remoteAfter && !equalValues) {
            chosen.setSyncConflict(true);
        } else if (same) {
            chosen.setSyncConflict(local.isSyncConflict() || remote.isSyncConflict());
        }
        return chosen;
    }

    public static Workout merge(Workout remoteInput, Workout localInput) {
        Workout local = JSON.fromJson(JSON.toJson(localInput), Workout.class);
        normalize(local);
        if (remoteInput == null) {
            return local;
        }
        Workout remote = JSON.fromJson(JSON.toJson(remoteInput), Workout.class);
        normalize(remote);
        LinkedHashSet<String> removed = new LinkedHashSet<>(remote.getDeletedSetIds());
        removed.addAll(local.getDeletedSetIds());
        local.setDeletedSetIds(new ArrayList<>(removed));
        Map<String, SetEntry> sets = new LinkedHashMap<>();
        for (SetEntry s : remote.getSets()) {
            if (!removed.contains(s.getId())) {
                sets.put(s.getId(), s);
            }
        }
        for (SetEntry s : local.getSets()) {
            if (!removed.contains(s.getId())) {
                sets.put(s.getId(), sets.containsKey(s.getId()) ? mergeSet(sets.get(s.getId()), s) : s);
            }
        }
        List<SetEntry> ordered = new ArrayList<>(sets.values());
        ordered.sort(Comparator.comparingLong(SetEntry::getTimeMillis));
        local.setSets(ordered);
        local.setFinished(local.isFinished() || remote.isFinished());
        // The first confirmed completion time wins, so a replayed or second save never moves it.
        long localDone = local.getFinishedAtMillis(), remoteDone = remote.getFinishedAtMillis();
        local.setFinishedAtMillis(
                localDone <= 0 ? remoteDone : remoteDone <= 0 ? localDone : Math.min(localDone, remoteDone));
        // The length belongs to the completion that won. With one completion there is only one length.
        boolean remoteWins = remoteDone > 0 && (localDone <= 0 || remoteDone < localDone), bothDone =
                localDone > 0 && remoteDone > 0 && localDone != remoteDone;
        local.setDurationSeconds(bothDone ? (remoteWins ? remote : local).getDurationSeconds()
                : Math.max(local.getDurationSeconds(), remote.getDurationSeconds()));
        local.setResumedAtMillis(Math.max(local.getResumedAtMillis(), remote.getResumedAtMillis()));
        if (remote.getSessionRpeAtMillis() > local.getSessionRpeAtMillis()) {
            local.setSessionRpe(remote.getSessionRpe());
            local.setSessionRpeAtMillis(remote.getSessionRpeAtMillis());
        }
        if (remote.getGymSnapshot() != null) {
            local.setGymSnapshot(remote.getGymSnapshot());
            local.setGymId(remote.getGymId());
            local.setGymName(remote.getGymName());
        }
        mergeLines(local, remote);
        Map<String, Integer> overrides = new LinkedHashMap<>(remote.getRestOverrides());
        overrides.putAll(local.getRestOverrides());
        local.setRestOverrides(overrides);
        for (SetEntry set : ordered) {
            if (!local.getExerciseOrder().contains(set.getExerciseId())) {
                local.getExerciseOrder().add(set.getExerciseId());
            }
        }
        mergeReplacements(local, remote);
        return local;
    }

    /**
     * Replacements are a union; this device's record wins for the same new exercise. A replacement that only
     * the other copy has, and whose exercise is not in the workout, was taken back here and must not return.
     */
    private static void mergeReplacements(Workout local, Workout remote) {
        Map<String, String> substitutions = new LinkedHashMap<>(remote.getSubstitutions());
        substitutions.keySet().retainAll(local.getExerciseOrder());
        substitutions.putAll(local.getSubstitutions());
        local.setSubstitutions(substitutions);
    }

    /** The targets are written once, so the cloud copy is as good as this one. Only the supersets can be newer here. */
    private static void mergeLines(Workout local, Workout remote) {
        Map<String, PlannedExercise> prescriptions = new LinkedHashMap<>(local.getPrescriptions());
        remote.getPrescriptions().forEach((id, line) -> Supersets.keepNewer(line, local.getPrescriptions().get(id)));
        prescriptions.putAll(remote.getPrescriptions());
        local.setPrescriptions(prescriptions);
        // An older version of the app does not know this number and may have dropped it.
        local.setShortMinutes(Math.max(local.getShortMinutes(), remote.getShortMinutes()));
    }
}
