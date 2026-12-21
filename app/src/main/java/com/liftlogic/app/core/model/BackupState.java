package com.liftlogic.app.core.model;

import java.util.ArrayList;
import java.util.List;

/**
 * What the phone remembers about the weekly copy of one account. Saved on the phone only. The names of the fields
 * are saved and must not change.
 */
public class BackupState {

    /** Why there is no newer copy. */
    public enum Problem { FOLDER_GONE, NOT_WRITTEN }

    /** Two files that were written together, by their addresses in the folder. */
    public static class Pair {
        public String json;
        public String table;
        public int workouts;
    }

    public boolean on;
    /** The address of the folder the user chose, or null. */
    public String folder;
    /** Its name for the user, "Documents / LiftLogic". */
    public String folderName;
    public long turnedOnMillis;
    /** The time of the last copy that was written, read back and found right. 0 without one. */
    public long copiedMillis;
    /** The last time the account was compared with that copy. */
    public long checkedMillis;
    /** That was without internet, so another phone may have more. */
    public boolean checkedOnPhone;
    public int workouts;
    public int sets;
    /** The last copy was made without internet, from what is on this phone. */
    public boolean onlyFromPhone;
    /** The last copy has fewer workouts than the one before it. */
    public boolean fewer;
    /** What was inside, as a short number. The same number means that nothing changed. */
    public String content;
    /** Oldest first. The app deletes only files that are in this list. */
    public List<Pair> pairs = new ArrayList<>();
    /** Files that are being written. After a sudden end they are deleted, they may be cut off. */
    public List<String> unfinished = new ArrayList<>();
    /** The name of a {@link Problem}, or null. */
    public String problem;
    /** The user was told once that there is no copy for a long time. */
    public boolean warned;

    public boolean has(Problem wanted) {
        return wanted.name().equals(problem);
    }

    /** Another folder: the copies in the old one stay there and are not ours to delete any more. */
    public void moveTo(String newFolder) {
        folder = newFolder;
        pairs.clear();
        unfinished.clear();
        content = null;
        problem = null;
    }
}
