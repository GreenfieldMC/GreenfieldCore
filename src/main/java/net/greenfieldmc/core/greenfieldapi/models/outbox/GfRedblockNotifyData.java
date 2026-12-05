package net.greenfieldmc.core.greenfieldapi.models.outbox;

import com.njdaeger.pdk.serviceprovider.Nullable;

import java.util.List;

/**
 * The data of a single-redblock outbox message, e.g. redblock.notifysingle.
 * @param redblockKey The PROJECT-KEY of the redblock
 * @param recipients The Greenfield user ids to DM
 * @param customMessage An optional note shown in the DM
 */
public record GfRedblockNotifyData(String redblockKey, List<Long> recipients, @Nullable String customMessage) {
}
