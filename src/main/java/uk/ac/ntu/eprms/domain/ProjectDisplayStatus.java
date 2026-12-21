package uk.ac.ntu.eprms.domain;

/**
 * Badge shown for a project in the UI.
 * {@link #COMPLETED} is derived when every task is done;
 * {@link #ACTIVE} and {@link #INACTIVE} come from the project's flag.
 */
public enum ProjectDisplayStatus {
    ACTIVE,
    INACTIVE,
    COMPLETED
}
