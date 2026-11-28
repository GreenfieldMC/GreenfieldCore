package net.greenfieldmc.core.greenfieldapi.models.redblocks.apimodels;

import net.greenfieldmc.core.greenfieldapi.models.redblocks.GfRedblock;

import java.util.List;

/**
 * Response body for POST /redblocks/bulk.
 * @param redblocks The redblocks that were found, in the order their keys were requested
 * @param notFound The requested keys with no redblock
 */
public record GfBulkGetRedblocksResult(List<GfRedblock> redblocks, List<String> notFound) {}
