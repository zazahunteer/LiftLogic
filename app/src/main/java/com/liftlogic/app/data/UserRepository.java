package com.liftlogic.app.data;

import android.util.Log;

import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.Source;
import com.liftlogic.app.core.engine.FieldChanges;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.UserProfile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Reads and writes the user profile and the gyms in Cloud Firestore.
 * Paths: users/{uid} and users/{uid}/gyms/{gymId}.
 *
 * Writes do not wait for the server. Firestore saves them on the phone first
 * and sends them when there is a connection, so the app also works offline.
 * Reads can ask for the copy on the phone (Source.CACHE), which answers at once.
 */
public class UserRepository {

    private static final String TAG = "UserRepository";

    private static final String PROFILE = "profile";
    private static final String NOTES = "exerciseNotes";
    /** The plan and everything that says which plan it is. Half of one plan with half of another is no plan. */
    private static final List<String> PLAN_FIELDS = Arrays.asList(
            "plan", "planRevision", "planSource", "planStartEpochDay", "planMode");

    private final DocumentReference userDocument;
    private final FieldChanges changes = new FieldChanges();

    public UserRepository(String uid) {
        this(Backend.db(), uid);
    }

    UserRepository(FirebaseFirestore db, String uid) {
        userDocument = db.collection("users").document(uid);
    }

    private CollectionReference gyms() {
        return userDocument.collection("gyms");
    }

    /** Gives the profile, or null when the user has no profile yet. */
    public void loadProfile(Source source, DataCallback<UserProfile> callback) {
        userDocument.get(source)
                .addOnSuccessListener(document ->
                        callback.onSuccess(document.exists() ? document.toObject(UserProfile.class) : null))
                .addOnFailureListener(callback::onError);
    }

    /** Sends the fields that changed since the profile was read or saved. The others may be newer in the cloud. */
    public void saveProfile(UserProfile profile) {
        List<String> fields = changes.since(PROFILE, profile, new UserProfile());
        if (fields.contains("plan") || fields.contains("planRevision")) {
            for (String field : PLAN_FIELDS) {
                if (!fields.contains(field)) {
                    fields.add(field);
                }
            }
        }
        if (fields.contains("planRevision") && !fields.contains("nextPlanIndex")) {
            fields.add("nextPlanIndex");
        }
        if (fields.isEmpty()) {
            return;
        }
        changes.remember(PROFILE, profile);
        userDocument.set(profile, SetOptions.mergeFields(fields))
                .addOnFailureListener(error -> {
                    Log.w(TAG, "Profile was not saved", error);
                    changes.notSaved(PROFILE, fields);
                });
    }

    /** The first profile of an account. Every field is written, so a later default can not change it. */
    void createProfile(UserProfile profile) {
        changes.remember(PROFILE, profile);
        userDocument.set(profile)
                .addOnFailureListener(error -> {
                    Log.w(TAG, "Profile was not created", error);
                    changes.clear();
                });
    }

    /**
     * This gym came from the cloud and is the one the app uses now. Not called for an answer that was
     * dropped: the older copy on the screen would then look like an edit and overwrite the newer one.
     */
    void rememberGym(Gym gym) {
        changes.remember(gym.getId(), gym);
    }

    /** This profile came from the cloud, so only later changes are new. */
    void rememberProfile(UserProfile profile) {
        changes.remember(PROFILE, profile);
    }

    /** Write just the selected preference. Firestore queues it locally when offline. */
    void saveProgramChoice(UserProfile profile, String field, String value, Runnable rejected) {
        if (changes.since(PROFILE, profile, new UserProfile()).equals(Collections.singletonList(field))) {
            changes.remember(PROFILE, profile);
        }
        userDocument.update(field, value).addOnFailureListener(error -> rejected.run());
    }

    /**
     * Writes one note alone, so the notes that another phone wrote stay. The id of an own exercise may hold
     * any sign, a dot too, so it is a step of a path and not a part of a name.
     *
     * @param note null takes it away
     */
    void saveNote(UserProfile profile, String exerciseId, String note, Runnable rejected) {
        changes.remember(PROFILE, profile, NOTES);
        userDocument.update(FieldPath.of(NOTES, exerciseId), note == null ? FieldValue.delete() : note)
                .addOnFailureListener(error -> {
                    Log.w(TAG, "Note was not saved", error);
                    rejected.run();
                    changes.remember(PROFILE, profile, NOTES);
                });
    }

    public void loadGyms(Source source, DataCallback<List<Gym>> callback) {
        gyms().get(source)
                .addOnSuccessListener(snapshot -> {
                    List<Gym> result = new ArrayList<>();
                    for (DocumentSnapshot document : snapshot.getDocuments()) {
                        Gym gym = document.toObject(Gym.class);
                        if (gym != null) {
                            gym.setId(document.getId());
                            result.add(gym);
                        }
                    }
                    callback.onSuccess(result);
                })
                .addOnFailureListener(callback::onError);
    }

    /** Saves the gym. A new gym gets its id here. */
    public void saveGym(Gym gym) {
        boolean created = gym.getId() == null;
        if (created) {
            gym.setId(gyms().document().getId());
        }
        String key = gym.getId();
        List<String> fields = changes.since(key, gym, new Gym());
        if (fields.isEmpty()) {
            return;
        }
        changes.remember(key, gym);
        // A new gym is written whole, so a later change of the default bar can not change this one.
        (created ? gyms().document(key).set(gym) : gyms().document(key).set(gym, SetOptions.mergeFields(fields)))
                .addOnFailureListener(error -> {
                    Log.w(TAG, "Gym was not saved", error);
                    changes.notSaved(key, fields);
                });
    }

    /** Keeps a copy of a plan that is being replaced. The id is the revision, so a repeat changes nothing. */
    public void savePlanRevision(PlanRevision revision) {
        userDocument.collection("plans").document(String.valueOf(revision.getRevision())).set(revision)
                .addOnFailureListener(error -> Log.w(TAG, "Plan revision was not saved", error));
    }

    /** The older plans, newest first. */
    public void loadPlanRevisions(DataCallback<List<PlanRevision>> callback) {
        userDocument.collection("plans").get()
                .addOnSuccessListener(snapshot -> {
                    if (snapshot.isEmpty() && snapshot.getMetadata().isFromCache()) {
                        // Without internet an empty copy does not mean that there are no older plans.
                        callback.onError(new IllegalStateException("Plan history is not on this phone"));
                        return;
                    }
                    List<PlanRevision> result = snapshot.toObjects(PlanRevision.class);
                    Collections.sort(result, (first, second) ->
                            Integer.compare(second.getRevision(), first.getRevision()));
                    callback.onSuccess(result);
                })
                .addOnFailureListener(callback::onError);
    }

    public void deleteGym(String gymId) {
        gyms().document(gymId).delete()
                .addOnFailureListener(error -> Log.w(TAG, "Gym was not deleted", error));
    }
}
