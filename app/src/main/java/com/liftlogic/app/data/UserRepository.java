package com.liftlogic.app.data;

import android.util.Log;

import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import com.liftlogic.app.core.model.Gym;
import com.liftlogic.app.core.model.UserProfile;

import java.util.ArrayList;
import java.util.Arrays;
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
    /** The plan and everything that says which plan it is. Half of one plan with half of another is no plan. */
    private static final List<String> PLAN_FIELDS = Arrays.asList(
            "plan", "planRevision", "planSource", "planStartEpochDay", "planMode");

    private final DocumentReference userDocument;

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

    /** The first profile of an account. Every field is written, so a later default can not change it. */
    void createProfile(UserProfile profile) {
        userDocument.set(profile)
                .addOnFailureListener(error -> {
                    Log.w(TAG, "Profile was not created", error);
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

    public void deleteGym(String gymId) {
        gyms().document(gymId).delete()
                .addOnFailureListener(error -> Log.w(TAG, "Gym was not deleted", error));
    }
}
