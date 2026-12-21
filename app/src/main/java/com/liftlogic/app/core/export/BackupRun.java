package com.liftlogic.app.core.export;

import com.liftlogic.app.core.model.BackupState;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;

/**
 * Writes one weekly copy so that it can not do harm: new files first, then they are read back, and only then old
 * ones go. Whatever fails, the last good copy and its date stay.
 */
public final class BackupRun {
    private static final String JSON = "application/json";
    private static final String CSV = "text/csv";

    /** The folder of the user. A file is known by its address: a name alone could be a file of someone else. */
    public interface Folder {
        /** Makes an empty new file. The folder may change the name when it is taken. */
        String create(String name, String type) throws IOException;

        void write(String file, byte[] content) throws IOException;

        byte[] read(String file) throws IOException;

        boolean exists(String file);

        /** @return false when the file is still there */
        boolean delete(String file);
    }

    /** Both files of one moment. */
    public static final class Copy {
        public final String json;
        public final String table;
        public final DataReport report;
        public final boolean onlyFromPhone;

        public Copy(String json, String table, DataReport report, boolean onlyFromPhone) {
            this.json = json;
            this.table = table;
            this.report = report;
            this.onlyFromPhone = onlyFromPhone;
        }
    }

    private final Folder folder;
    private final BackupState state;
    /** Saves the state on the phone. It runs before a step that must not be forgotten. */
    private final Runnable remember;

    public BackupRun(Folder folder, BackupState state, Runnable remember) {
        this.folder = folder;
        this.state = state;
        this.remember = remember;
    }

    /** @throws IOException when the copy is not there. The state still describes the last good one. */
    public void save(Copy copy, LocalDate today, long now) throws IOException {
        clean();
        String content = AccountFile.fingerprint(copy.json);
        if (content.equals(state.content) && lastIsThere() && !(state.onlyFromPhone && !copy.onlyFromPhone)) {
            state.checkedMillis = now;
            state.checkedOnPhone = copy.onlyFromPhone;
            done();
            return;
        }
        BackupState.Pair pair = new BackupState.Pair();
        try {
            pair.json = write("liftlogic-" + today + ".json", JSON, copy.json);
            String saved = new String(folder.read(pair.json), StandardCharsets.UTF_8);
            if (!AccountFile.reportOf(saved).toString().equals(copy.report.toString())) {
                throw new IOException("The copy has other workouts than the account");
            }
            pair.table = write("liftlogic-workouts-" + today + ".csv", CSV, copy.table);
        } catch (IOException | RuntimeException failed) {
            clean();
            throw failed instanceof IOException ? (IOException) failed : new IOException(failed);
        }
        pair.workouts = copy.report.workouts;
        state.fewer = !state.pairs.isEmpty() && pair.workouts < state.pairs.get(state.pairs.size() - 1).workouts;
        state.pairs.add(pair);
        state.unfinished.clear();
        state.copiedMillis = now;
        state.checkedMillis = now;
        state.workouts = copy.report.workouts;
        state.sets = copy.report.sets;
        state.onlyFromPhone = copy.onlyFromPhone;
        state.checkedOnPhone = copy.onlyFromPhone;
        state.content = content;
        done();
        rotate();
    }

    private void done() {
        state.problem = null;
        state.warned = false;
        remember.run();
    }

    private String write(String name, String type, String text) throws IOException {
        byte[] content = text.getBytes(StandardCharsets.UTF_8);
        String file = folder.create(name, type);
        state.unfinished.add(file);
        remember.run();
        folder.write(file, content);
        if (!Arrays.equals(content, folder.read(file))) {
            throw new IOException("The file is not the same after writing");
        }
        return file;
    }

    /** Files of a run that did not reach its end. */
    private void clean() {
        if (!state.unfinished.isEmpty()) {
            state.unfinished.removeIf(file -> folder.delete(file) || !folder.exists(file));
            remember.run();
        }
    }

    private boolean lastIsThere() {
        if (state.pairs.isEmpty()) {
            return false;
        }
        BackupState.Pair last = state.pairs.get(state.pairs.size() - 1);
        return folder.exists(last.json) && folder.exists(last.table);
    }

    private void rotate() {
        for (BackupState.Pair pair : BackupPlan.tooMany(state.pairs)) {
            // Both are tried, also when the first one stays.
            if (isGone(pair.json) & isGone(pair.table)) {
                state.pairs.remove(pair);
            }
        }
        remember.run();
    }

    private boolean isGone(String file) {
        return folder.delete(file) || !folder.exists(file);
    }
}
