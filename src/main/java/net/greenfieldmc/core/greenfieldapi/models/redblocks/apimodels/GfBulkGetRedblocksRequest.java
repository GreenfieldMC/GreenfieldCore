package net.greenfieldmc.core.greenfieldapi.models.redblocks.apimodels;

import java.util.List;

/**
 * Request body for POST /redblocks/bulk.
 * @param keys The PROJECT-KEY of each redblock to get, at most {@link #MAX_KEYS}. The keys can be from different projects.
 */
public record GfBulkGetRedblocksRequest(List<String> keys) {

    /**
     * The most keys the api accepts in one request.
     */
    public static final int MAX_KEYS = 100;

}
