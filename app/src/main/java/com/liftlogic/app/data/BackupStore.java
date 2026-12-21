package com.liftlogic.app.data;

import android.annotation.SuppressLint;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Log;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.liftlogic.app.core.export.BackupPlan;
import com.liftlogic.app.core.export.BackupRun;
import com.liftlogic.app.core.model.BackupState;

import java.time.LocalDate;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** The weekly copy of one account: its settings on this phone, and the run that writes it. */
public final class BackupStore {
    private static final String TAG = "Backup";
    private static final String KEY = "state";
    private static final int BOTH = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    /** "Save now" and the daily work must not write at the same time. */
    private static final Object ONE_AT_A_TIME = new Object();

    private final Context context;
    private final String uid;

    public BackupStore(Context context, String uid) {
        this.context = context.getApplicationContext();
        this.uid = uid;
    }

    /** The store of the person who is signed in, or null. Works without the open app too. */
    public static BackupStore ofUser(Context context) {
        String uid = Backend.auth().getCurrentUser() == null ? null : Backend.auth().getCurrentUser().getUid();
        return uid == null ? null : new BackupStore(context, uid);
    }

    static String file(String uid) {
        return "backup_" + Backend.localScope() + uid;
    }

    private SharedPreferences file() {
        return context.getSharedPreferences(file(uid), Context.MODE_PRIVATE);
    }

    public BackupState read() {
        try {
            BackupState saved = new Gson().fromJson(file().getString(KEY, null), BackupState.class);
            return saved == null ? new BackupState() : saved;
        } catch (JsonParseException damaged) {
            Log.w(TAG, "The settings of the weekly copy could not be read", damaged);
            return new BackupState();
        }
    }

    /** Waits for the disk: the address of a new file must be known even when the app is killed right after. */
    @SuppressLint("ApplySharedPref")
    public void write(BackupState state) {
        file().edit().putString(KEY, new Gson().toJson(state)).commit();
    }

    /**
     * The user chose a folder. The right to use it stays after a restart of the phone. The folder may belong to
     * an app that has to ask the internet, so nothing here waits on the main thread.
     */
    public void useFolder(Uri folder, Consumer<Boolean> done) {
        inBackground(() -> {
            context.getContentResolver().takePersistableUriPermission(folder, BOTH);
            BackupState state = read();
            String before = state.folder;
            if (!folder.toString().equals(before)) {
                release(before);
                state.moveTo(folder.toString());
            }
            state.folderName = new BackupFolder(context.getContentResolver(), state.folder).name();
            state.problem = null;
            write(state);
            return true;
        }, done);
    }

    /** Whether the chosen folder can be used now. */
    public void checkFolder(Consumer<Boolean> isThere) {
        inBackground(() -> {
            String folder = read().folder;
            return folder != null && new BackupFolder(context.getContentResolver(), folder).isThere();
        }, isThere);
    }

    private static void inBackground(Callable<Boolean> work, Consumer<Boolean> answer) {
        AccountData.run(new DataCallback<Boolean>() {
            @Override
            public void onSuccess(Boolean result) {
                answer.accept(result);
            }

            @Override
            public void onError(Exception problem) {
                Log.w(TAG, "The folder did not answer: " + problem.getClass().getSimpleName());
                answer.accept(false);
            }
        }, work);
    }

    private void release(String folder) {
        ContentResolver resolver = context.getContentResolver();
        if (folder != null && BackupFolder.isAllowed(resolver, folder)) {
            resolver.releasePersistableUriPermission(Uri.parse(folder), BOTH);
        }
    }

    /** Signed out or deleted: the folder is forgotten, the files in it stay. */
    public void forget() {
        String folder = read().folder;
        context.deleteSharedPreferences(file(uid));
        release(folder);
    }

    /**
     * Writes a copy when it is time for one. Reads the cloud, so it belongs on a background thread.
     *
     * @param now      true when the user asked for it with a button
     * @param isOnline whether there is internet
     */
    public void save(boolean now, boolean isOnline) {
        synchronized (ONE_AT_A_TIME) {
            BackupState state = read();
            long time = System.currentTimeMillis();
            if (!state.on || state.folder == null || !now && !BackupPlan.isDue(state, time)
                    || !now && !isOnline && !BackupPlan.mayUsePhoneOnly(state, time)) {
                return;
            }
            BackupFolder folder = new BackupFolder(context.getContentResolver(), state.folder);
            if (!folder.isThere()) {
                fail(state, BackupState.Problem.FOLDER_GONE);
                return;
            }
            try {
                BackupRun.Copy copy = AccountData.copy(uid, isOnline);
                // There was a network but no answer from the cloud. Tomorrow is soon enough.
                boolean later = !now && copy.onlyFromPhone && !BackupPlan.mayUsePhoneOnly(state, time);
                if (!later && isStillWanted(state)) {
                    new BackupRun(folder, state, () -> keep(state)).save(copy, LocalDate.now(), time);
                }
            } catch (Exception problem) {
                Log.w(TAG, "The weekly copy was not written: " + problem.getClass().getSimpleName());
                fail(state, folder.isThere() ? BackupState.Problem.NOT_WRITTEN : BackupState.Problem.FOLDER_GONE);
            }
        }
    }

    /** False when the user signed out, chose another folder or turned the copies off while the cloud answered. */
    private boolean isStillWanted(BackupState state) {
        BackupState saved = read();
        return saved.on && state.folder.equals(saved.folder);
    }

    /** Saves what the run found out, unless the settings are for another folder by now. */
    private void keep(BackupState state) {
        BackupState saved = read();
        if (state.folder.equals(saved.folder)) {
            state.on = saved.on;
            state.turnedOnMillis = saved.turnedOnMillis;
            write(state);
        }
    }

    private void fail(BackupState state, BackupState.Problem problem) {
        state.problem = problem.name();
        keep(state);
    }
}
