package com.liftlogic.app.data;

/**
 * A training group. Friends join it with a short code and compare their week.
 * Saved in Firestore at groups/{id}.
 */
public class Group {

    private String id;
    private String name;
    private String code;
    private String ownerId;
    private long createdAt;

    /** Empty constructor, Firestore needs it to build the object. */
    public Group() {
    }

    public Group(String id, String name, String code, String ownerId, long createdAt) {
        this.id = id;
        this.name = name;
        this.code = code;
        this.ownerId = ownerId;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(String ownerId) {
        this.ownerId = ownerId;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }
}
