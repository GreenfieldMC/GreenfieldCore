package net.greenfieldmc.core.redblock;

import java.util.List;

/**
 * Constant values shared across the redblock module.
 */
public final class RedblockConstants {

    private RedblockConstants() {}

    /**
     * A redblock that still needs to be worked on.
     */
    public static final String STATUS_INCOMPLETE = "incomplete";

    /**
     * A redblock that was completed and is waiting for approval.
     */
    public static final String STATUS_PENDING = "pending";

    /**
     * A redblock whose completion was approved.
     */
    public static final String STATUS_APPROVED = "approved";

    /**
     * Every redblock status, in workflow order.
     */
    public static final List<String> STATUSES = List.of(STATUS_INCOMPLETE, STATUS_PENDING, STATUS_APPROVED);

    // Outbox messages sent after redblock actions; each DMs the given users the redblock's info
    public static final String OUTBOX_ASSIGNED = "redblock.assigned";
    public static final String OUTBOX_UNASSIGNED = "redblock.unassigned";
    public static final String OUTBOX_DELETED = "redblock.deleted";
    public static final String OUTBOX_COMPLETED = "redblock.completed";
    public static final String OUTBOX_APPROVED = "redblock.approved";
    public static final String OUTBOX_DENIED = "redblock.denied";

    /**
     * Outbox message that DMs a redblock's assignees its info.
     */
    public static final String OUTBOX_NOTIFY_SINGLE = "redblock.notifysingle";

    /**
     * Outbox message that DMs each user their incomplete redblocks in a project.
     */
    public static final String OUTBOX_NOTIFY_ALL = "redblock.notifyall";

}
