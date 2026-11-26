package uk.ac.ntu.eprms.ui;

import uk.ac.ntu.eprms.domain.Severity;
import uk.ac.ntu.eprms.domain.TaskStatus;

/**
 * Short display text for enums so screens do not show raw names like {@code TO_DO}.
 */
final class Labels {

    private Labels() {
    }

    static String status(TaskStatus status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case TO_DO -> "To do";
            case IN_PROGRESS -> "In progress";
            case DONE -> "Done";
        };
    }

    static String severity(Severity severity) {
        if (severity == null) {
            return "";
        }
        return switch (severity) {
            case LOW -> "Low";
            case MEDIUM -> "Medium";
            case HIGH -> "High";
            case CRITICAL -> "Critical";
        };
    }
}
