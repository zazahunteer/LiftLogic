package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Equipment;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.ExerciseInfo;
import com.liftlogic.app.core.model.ExerciseLibrary;
import com.liftlogic.app.core.model.LoadConvention;
import com.liftlogic.app.core.model.MovementPattern;
import com.liftlogic.app.core.model.MuscleRegion;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A transparent, deterministic rubric for choosing exercises. It is a relative selection
 * aid, not a physiological score: it never claims that one movement is better in general,
 * and it never converts a load from one exercise to another.
 *
 * <h3>Replacing an exercise in a program slot ({@link #rankFor})</h3>
 * Points for the candidate, compared with the exercise it replaces:
 * <ul>
 *   <li>+4 same movement pattern (program intent of the slot)</li>
 *   <li>+3 shares a primary region; +1 when it only touches a primary region secondarily</li>
 *   <li>+1 same role (both multi-joint or both single-joint)</li>
 *   <li>+1 same loading convention (loads are tracked the same way)</li>
 *   <li>+2 / +1 the catalog marks the pair as close / similar substitutes (link distance 1 / 2)</li>
 * </ul>
 * Label: same pattern and a shared primary region with 8 points or more is a Strong match;
 * same pattern otherwise, or 5 points or more, is a Close match; a different pattern is
 * always labelled Different pattern. Ties are broken by catalog link distance, then by
 * catalog order, so the same input always gives the same list.
 *
 * <h3>Fit for a goal ({@link #forRegion})</h3>
 * For "emphasis on a region": the region is a primary target and the load can progress in
 * small, recordable steps: Strong fit; a primary target with body weight or band only:
 * Good fit (progress needs reps or harder variations); a secondary target: Situational.
 */
public final class ExerciseFit {

    /** The readable rating of one candidate. */
    public enum Label { STRONG_MATCH, CLOSE_MATCH, DIFFERENT_PATTERN }

    /** The fit of an exercise for an emphasis on one region. */
    public enum GoalFit { STRONG_FIT, GOOD_FIT, SITUATIONAL }

    /** What a reason or a difference is about. The screens turn it into words. */
    public enum NoteKind {
        SAME_PATTERN, OTHER_PATTERN, SAME_TARGET, HELPER_ONLY, OTHER_TARGET, MULTI_JOINT, SINGLE_JOINT,
        OTHER_LOAD, ONE_SIDE, BOTH_SIDES, OTHER_EQUIPMENT
    }

    /** One reason or difference. Only the facts that belong to its kind are set. */
    public static final class Note {
        public final NoteKind kind;
        public MovementPattern pattern;
        public MovementPattern insteadOf;
        public MuscleRegion region;
        public LoadConvention load;
        public Equipment equipment;

        private Note(NoteKind kind) {
            this.kind = kind;
        }

        private static Note of(NoteKind kind, MovementPattern pattern, MovementPattern insteadOf) {
            Note note = new Note(kind);
            note.pattern = pattern;
            note.insteadOf = insteadOf;
            return note;
        }

        private static Note of(NoteKind kind, MuscleRegion region) {
            Note note = new Note(kind);
            note.region = region;
            return note;
        }

        private static Note of(LoadConvention load) {
            Note note = new Note(NoteKind.OTHER_LOAD);
            note.load = load;
            return note;
        }

        private static Note of(Equipment equipment) {
            Note note = new Note(NoteKind.OTHER_EQUIPMENT);
            note.equipment = equipment;
            return note;
        }
    }

    /** One ranked candidate with the reasons and the differences that matter. */
    public static final class Candidate {
        public final Exercise exercise;
        public final int points;
        public final Label label;
        /** Short reasons in display order, for example the same movement pattern. */
        public final List<Note> reasons;
        /** Differences that affect the slot, for example single-joint instead of multi-joint. */
        public final List<Note> differences;
        final int linkDistance;
        final int catalogOrder;

        Candidate(Exercise exercise, int points, Label label, List<Note> reasons, List<Note> differences,
                  int linkDistance, int catalogOrder) {
            this.exercise = exercise;
            this.points = points;
            this.label = label;
            this.reasons = Collections.unmodifiableList(reasons);
            this.differences = Collections.unmodifiableList(differences);
            this.linkDistance = linkDistance;
            this.catalogOrder = catalogOrder;
        }
    }

    private ExerciseFit() {
    }

    /**
     * Ranks every documented exercise as a replacement for the current one.
     *
     * @param current   the exercise of the slot
     * @param blocked   ids that cannot be chosen (the exercise itself, others already in the session)
     * @param equipment an optional filter chosen for this decision only, or null for all
     */
    public static List<Candidate> rankFor(Exercise current, Collection<String> blocked, Set<Equipment> equipment) {
        ExerciseInfo base = ExerciseLibrary.of(current.getId());
        Map<String, Integer> distances = new SubstitutionGraph().shortestDistances(current.getId());
        List<Exercise> all = ExerciseCatalog.all();
        List<Candidate> result = new ArrayList<>();
        for (int order = 0; order < all.size(); order++) {
            Exercise candidate = all.get(order);
            if (candidate.getId().equals(current.getId()) || blocked.contains(candidate.getId())) {
                continue;
            }
            if (equipment != null && !equipment.isEmpty() && !equipment.contains(candidate.getEquipment())) {
                continue;
            }
            ExerciseInfo info = ExerciseLibrary.of(candidate.getId());
            if (base == null || info == null) {
                continue; // no documented facts: offered only through search, never ranked
            }
            Integer distance = distances.get(candidate.getId());
            result.add(score(current, base, candidate, info, distance == null ? Integer.MAX_VALUE : distance, order));
        }
        Collections.sort(result, ORDER);
        return result;
    }

    /** Highest points first, then the closer catalog link, then catalog order. */
    static final Comparator<Candidate> ORDER = (a, b) -> {
        if (a.points != b.points) {
            return Integer.compare(b.points, a.points);
        }
        if (a.linkDistance != b.linkDistance) {
            return Integer.compare(a.linkDistance, b.linkDistance);
        }
        return Integer.compare(a.catalogOrder, b.catalogOrder);
    };

    static Candidate score(Exercise current, ExerciseInfo base, Exercise candidate, ExerciseInfo info,
                           int linkDistance, int order) {
        int points = 0;
        List<Note> reasons = new ArrayList<>();
        List<Note> differences = new ArrayList<>();

        boolean samePattern = base.pattern == info.pattern;
        if (samePattern) {
            points += 4;
            reasons.add(Note.of(NoteKind.SAME_PATTERN, info.pattern, null));
        } else {
            differences.add(Note.of(NoteKind.OTHER_PATTERN, info.pattern, base.pattern));
        }

        MuscleRegion shared = firstShared(base.getPrimary(), info.getPrimary());
        if (shared != null) {
            points += 3;
            reasons.add(Note.of(NoteKind.SAME_TARGET, shared));
        } else {
            MuscleRegion touched = firstShared(base.getPrimary(), info.getSecondary());
            if (touched != null) {
                points += 1;
                differences.add(Note.of(NoteKind.HELPER_ONLY, touched));
            } else {
                differences.add(new Note(NoteKind.OTHER_TARGET));
            }
        }

        if (current.isCompound() == candidate.isCompound()) {
            points += 1;
        } else {
            differences.add(new Note(candidate.isCompound() ? NoteKind.MULTI_JOINT
                    : NoteKind.SINGLE_JOINT));
        }

        if (base.load == info.load) {
            points += 1;
        } else {
            differences.add(Note.of(info.load));
        }
        if (base.unilateral != info.unilateral) {
            differences.add(new Note(info.unilateral ? NoteKind.ONE_SIDE : NoteKind.BOTH_SIDES));
        }
        if (current.getEquipment() != candidate.getEquipment()) {
            differences.add(Note.of(candidate.getEquipment()));
        }

        if (linkDistance == 1) {
            points += 2;
        } else if (linkDistance == 2) {
            points += 1;
        }

        Label label;
        if (!samePattern) {
            label = Label.DIFFERENT_PATTERN;
        } else if (shared != null && points >= 8) {
            label = Label.STRONG_MATCH;
        } else {
            label = Label.CLOSE_MATCH;
        }
        return new Candidate(candidate, points, label, reasons, differences, linkDistance, order);
    }

    /**
     * How well an exercise suits an emphasis on one region, or null when the region is not
     * involved at all (the exercise is then simply not relevant to that goal).
     */
    public static GoalFit forRegion(Exercise exercise, MuscleRegion region) {
        ExerciseInfo info = ExerciseLibrary.of(exercise.getId());
        if (info == null || !info.involves(region)) {
            return null;
        }
        if (info.getPrimary().contains(region)) {
            return info.load.isWeighted() && exercise.isWeighted() ? GoalFit.STRONG_FIT : GoalFit.GOOD_FIT;
        }
        return GoalFit.SITUATIONAL;
    }

    private static MuscleRegion firstShared(List<MuscleRegion> wanted, List<MuscleRegion> offered) {
        for (MuscleRegion region : wanted) {
            if (offered.contains(region)) {
                return region;
            }
        }
        return null;
    }
}
