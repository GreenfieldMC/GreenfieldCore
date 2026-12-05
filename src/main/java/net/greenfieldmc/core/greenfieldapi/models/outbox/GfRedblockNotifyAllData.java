package net.greenfieldmc.core.greenfieldapi.models.outbox;

import com.njdaeger.pdk.serviceprovider.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * The data of a redblock.notifyall outbox message: each user is DMed their incomplete redblocks in the project.
 * @param projectKey The project whose redblocks are listed
 * @param users The Minecraft UUIDs of the users to DM
 * @param customMessage An optional note shown in the DM
 */
public record GfRedblockNotifyAllData(String projectKey, List<UUID> users, @Nullable String customMessage) {
}
