package com.liftlogic.app.data;

import android.util.Log;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.WriteBatch;

import java.security.SecureRandom;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Groups in Cloud Firestore. This is the multi-user part of the app:
 * when one member logs a set, the table of every other member changes at once,
 * because all phones listen to the same documents.
 */
public class GroupRepository {

    private static final String TAG = "GroupRepository";
    private static final String CODE_LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 6;

    /** A random code is almost never taken; after so many tries the problem is another one. */
    private static final int CODE_TRIES = 3;

    private final FirebaseFirestore db = Backend.db();
    private final CollectionReference groups = db.collection("groups");
    /** groupCodes/{code} leads to the group. A code can be looked up there, but nobody can list the codes. */
    private final CollectionReference codes = db.collection("groupCodes");
    private final Set<String> codesChecked = new HashSet<>();

    private CollectionReference members(String groupId) {
        return groups.document(groupId).collection("members");
    }

    /** Creates a group with a random join code, with the owner as its first member. Needs a connection. */
    public void create(String name, GroupMember owner, DataCallback<Group> callback) {
        create(name, owner, 1, callback);
    }

    private void create(String name, GroupMember owner, int attempt, DataCallback<Group> callback) {
        DocumentReference document = groups.document();
        Group group = new Group(document.getId(), name, randomCode(), owner.getUid(), System.currentTimeMillis());
        db.batch().set(document, group)
                .set(codes.document(group.getCode()), Collections.singletonMap("groupId", group.getId()))
                .set(members(group.getId()).document(owner.getUid()), firstRow(owner, group.getCode()))
                .commit()
                .addOnSuccessListener(result -> callback.onSuccess(group))
                .addOnFailureListener(error -> {
                    if (denied(error) && attempt < CODE_TRIES) {
                        // The rules refuse a code that another group has.
                        create(name, owner, attempt + 1, callback);
                    } else {
                        callback.onError(error);
                    }
                });
    }

    /**
     * Enters the group with this code, or gives null when no group has it. Only members can read a
     * group, so the own row is written first. The code in it is the proof for the security rules.
     */
    public void join(String code, GroupMember member, DataCallback<Group> callback) {
        codes.document(code).get(Source.SERVER)
                .addOnSuccessListener(document -> {
                    String groupId = document.getString("groupId");
                    if (groupId == null) {
                        callback.onSuccess(null);
                        return;
                    }
                    members(groupId).document(member.getUid()).set(firstRow(member, code))
                            .addOnSuccessListener(joined -> load(groupId, callback))
                            .addOnFailureListener(callback::onError);
                })
                .addOnFailureListener(callback::onError);
    }

    private static Map<String, Object> firstRow(GroupMember member, String code) {
        Map<String, Object> row = plainRow(member);
        row.put("joinCode", code);
        return row;
    }

    /** The row without the numbers of the plan. The rules that were published before them accept only this one. */
    private static Map<String, Object> plainRow(GroupMember member) {
        Map<String, Object> row = new HashMap<>();
        row.put("uid", member.getUid());
        row.put("name", member.getName());
        row.put("weekStart", member.getWeekStart());
        row.put("weeklySets", member.getWeeklySets());
        row.put("weeklyVolume", member.getWeeklyVolume());
        row.put("updatedAt", member.getUpdatedAt());
        return row;
    }

    /** True when the rules refused a request, for example after the group was deleted. */
    public static boolean denied(Exception error) {
        return error instanceof FirebaseFirestoreException
                && ((FirebaseFirestoreException) error).getCode() == FirebaseFirestoreException.Code.PERMISSION_DENIED;
    }

    /** Groups of older versions have no code document. The first member who opens the group adds it. */
    private void addMissingCode(Group group) {
        if (group.getCode() == null || !codesChecked.add(group.getId())) {
            return;
        }
        DocumentReference document = codes.document(group.getCode());
        document.get(Source.SERVER).addOnSuccessListener(found -> {
            if (!found.exists()) {
                document.set(Collections.singletonMap("groupId", group.getId()))
                        .addOnFailureListener(error -> Log.w(TAG, "The code was not added", error));
            }
        });
    }

    /** Deletes the group for all its members. Only its owner may do this. */
    public Task<Void> deleteGroup(Group group) {
        return members(group.getId()).get(Source.SERVER).onSuccessTask(rows -> {
            WriteBatch batch = db.batch();
            for (DocumentSnapshot row : rows.getDocuments()) {
                batch.delete(row.getReference());
            }
            batch.delete(codes.document(group.getCode()));
            batch.delete(groups.document(group.getId()));
            return batch.commit();
        });
    }

    /** The groups this user has created. */
    Task<List<Group>> ownedBy(String uid) {
        return groups.whereEqualTo("ownerId", uid).get(Source.SERVER)
                .onSuccessTask(found -> Tasks.forResult(found.toObjects(Group.class)));
    }

    /** Gives the group, or null when it does not exist any more. */
    public void load(String groupId, DataCallback<Group> callback) {
        groups.document(groupId).get()
                .addOnSuccessListener(document -> {
                    Group group = document.toObject(Group.class);
                    if (group != null) {
                        group.setId(document.getId());
                        addMissingCode(group);
                    }
                    callback.onSuccess(group);
                })
                .addOnFailureListener(callback::onError);
    }

    /** Writes the weekly numbers of one member. The other phones see it right away. */
    public void publish(String groupId, GroupMember member) {
        DocumentReference row = members(groupId).document(member.getUid());
        row.set(member).addOnFailureListener(error -> {
            Log.w(TAG, "Group numbers were not saved", error);
            if (denied(error)) {
                row.set(plainRow(member))
                        .addOnFailureListener(again -> Log.w(TAG, "The plain row was not saved either", again));
            }
        });
    }

    /**
     * Sends the own row again when the table shows something else, for example after the plan changed.
     *
     * @return true when it was sent
     */
    public boolean refresh(String groupId, GroupMember mine, List<GroupMember> table) {
        for (GroupMember row : table) {
            if (mine.getUid().equals(row.getUid()) && !mine.sameResult(row)) {
                publish(groupId, mine);
                return true;
            }
        }
        return false;
    }

    public Task<Void> leave(String groupId, String uid) {
        return members(groupId).document(uid).delete()
                .addOnFailureListener(error -> Log.w(TAG, "Could not leave the group", error));
    }

    /**
     * Starts listening to the members of a group. The callback runs now and
     * again after every change. Run the result to stop listening.
     */
    public Runnable listenMembers(String groupId, DataCallback<List<GroupMember>> callback) {
        ListenerRegistration registration = members(groupId).addSnapshotListener((snapshot, error) -> {
            if (error != null) {
                callback.onError(error);
            } else if (snapshot != null) {
                callback.onSuccess(snapshot.toObjects(GroupMember.class));
            }
        });
        return registration::remove;
    }

    private String randomCode() {
        Random random = new SecureRandom();
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < CODE_LENGTH; i++) {
            code.append(CODE_LETTERS.charAt(random.nextInt(CODE_LETTERS.length())));
        }
        return code.toString();
    }
}
