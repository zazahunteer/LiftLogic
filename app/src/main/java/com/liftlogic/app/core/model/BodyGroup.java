package com.liftlogic.app.core.model;

/**
 * The browse sections of the exercise library: Chest, Back, Shoulders, Legs, Arms, Core.
 * Every exercise belongs to exactly one, chosen from its primary muscle group, so the
 * section counts always add up to the catalog size and nothing is listed twice.
 *
 * This is a display grouping only: it is saved nowhere and never changes a plan or a log.
 */
public enum BodyGroup {
CORE;
}
