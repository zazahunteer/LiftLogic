package com.liftlogic.app.core.engine;

/**
 * A custom event: called when the user beats the best result in an exercise.
 * The workout screen listens to it and shows a message.
 */
public interface PersonalRecordListener {

    /**
     * @param exerciseId the exercise with the new record
     * @param oldBest    the best score before this set
     * @param newBest    the score of the new set
     */
    void onPersonalRecord(String exerciseId, double oldBest, double newBest);
}
