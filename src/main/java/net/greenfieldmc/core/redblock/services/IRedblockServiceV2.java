package net.greenfieldmc.core.redblock.services;

import net.greenfieldmc.core.greenfieldapi.models.Result;
import net.greenfieldmc.core.greenfieldapi.models.redblocks.GfRedblock;
import net.greenfieldmc.core.greenfieldapi.models.redblocks.GfRedblockProject;
import net.greenfieldmc.core.greenfieldapi.models.redblocks.GfRedblockSearchResult;
import net.greenfieldmc.core.greenfieldapi.models.redblocks.apimodels.GfRedblockSearchRequest;
import net.greenfieldmc.core.greenfieldapi.models.users.GfUser;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import com.njdaeger.pdk.serviceprovider.Nullable;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

public interface IRedblockServiceV2 {

    /**
     * Get a redblock by its PROJ-keyId. If the redblock is in memory, the cached copy is returned and refreshed in the
     * background, otherwise it is fetched from the api.
     * @param redblockKey The PROJECT-KEY of the redblock
     * @return The redblock, if found.
     */
    CompletableFuture<Result<GfRedblock>> getRedblock(String redblockKey);

    /**
     * Get all active (incomplete or pending) redblocks that are currently in memory. Completes once the initial cache
     * load has finished.
     *
     * @param filter A filter to apply to the redblocks before returning them
     * @return A list of all active redblocks in memory.
     */
    List<GfRedblock> getRedblocks(Predicate<GfRedblock> filter);

    /**
     * Fetches several redblocks from the api in one request, bypassing the cache, then caches the active ones and evicts
     * the rest.
     * @param redblockKeys The PROJECT-KEY of each redblock, at most {@link net.greenfieldmc.core.greenfieldapi.models.redblocks.apimodels.GfBulkGetRedblocksRequest#MAX_KEYS}
     * @return The redblocks in the order requested. Fails if the request fails or any of the redblocks can't be found.
     */
    CompletableFuture<Result<List<GfRedblock>>> getRedblocksByKeys(List<String> redblockKeys);

    /**
     * Search the api for redblocks in the project mapped to the given world.
     * @param world The world whose project should be searched
     * @param searchRequest The search request containing the filters to apply
     * @return A page of redblocks that match the search request
     */
    CompletableFuture<Result<GfRedblockSearchResult>> searchRedblocks(World world, GfRedblockSearchRequest searchRequest);

    /**
     * Creates a new redblock
     * @param message The message of the redblock
     * @param createdBy The player who created the redblock
     * @param location The location of the redblock
     * @param userAssignments The users assigned to the redblock
     * @param roleAssignments The roles assigned to the redblock
     * @return The created redblock

     */
    CompletableFuture<Result<GfRedblock>> createRedblock(String message, Player createdBy, Location location, @Nullable List<GfUser> userAssignments, @Nullable List<String> roleAssignments);

    /**
     * Edits a redblock. A null or blank message leaves the message unchanged, and null or empty lists make no
     * assignment changes.
     * @param redblockKey The PROJECT-KEY of the redblock
     * @param message The new message of the redblock
     * @param userAdditions The users to assign to the redblock. No operation performed if null or empty.
     * @param userRemovals The users to unassign from the redblock. No operation performed if null. When empty, all users are unassigned.
     * @param roleAdditions The roles to assign to the redblock. No operation performed if null or empty.
     * @param roleRemovals The roles to unassign from the redblock. No operation performed if null. When empty, all roles are unassigned.
     * @param editedBy The player who edited the redblock
     * @return The edited redblock
     */
    CompletableFuture<Result<GfRedblock>> editRedblock(String redblockKey, @Nullable String message, @Nullable List<GfUser> userAdditions, @Nullable List<GfUser> userRemovals, @Nullable List<String> roleAdditions, @Nullable List<String> roleRemovals, GfUser editedBy);

    /**
     * Completes an incomplete redblock, marking it as pending approval
     * @param redblockKey The PROJECT-KEY of the redblock
     * @param completedBy The player who completed the redblock
     * @return The completed redblock
     */
    CompletableFuture<Result<GfRedblock>> completeRedblock(String redblockKey, Player completedBy);

    /**
     * Approves a pending redblock, removing it from the world
     * @param redblockKey The PROJECT-KEY of the redblock
     * @param approvedBy The player who approved the redblock
     * @return The approved redblock
     */
    CompletableFuture<Result<GfRedblock>> approveRedblock(String redblockKey, Player approvedBy);

    /**
     * Denies a pending redblock, marking it as incomplete again
     * @param redblockKey The PROJECT-KEY of the redblock
     * @param deniedBy The player who denied the redblock
     * @return The denied redblock
     */
    CompletableFuture<Result<GfRedblock>> denyRedblock(String redblockKey, Player deniedBy);

    /**
     * Deletes an incomplete or pending redblock, removing it from the world
     * @param redblockKey The PROJECT-KEY of the redblock
     * @param deletedBy The player who deleted the redblock
     * @return The redblock as it was before it was deleted
     */
    CompletableFuture<Result<GfRedblock>> deleteRedblock(String redblockKey, Player deletedBy);

    /**
     * Gets all redblock projects from the api
     * @return A list of all redblock projects
     */
    CompletableFuture<Result<List<GfRedblockProject>>> getProjects();

    /**
     * Fetches a redblock from the api and, if it is active, places its cube, sign and display entity again, the same
     * way an edit does, replacing whatever display entities the api has saved for it. Inactive redblocks are only
     * fetched, nothing is placed for them.
     * @param redblockKey The PROJECT-KEY of the redblock
     * @return The redblock
     */
    CompletableFuture<Result<GfRedblock>> refreshRedblockDisplay(String redblockKey);

    /**
     * DMs the users assigned to a redblock its info on Discord, through the api's outbox (redblock.notifysingle). Works
     * for a redblock of any status. Fails if outbox publishing is disabled or nobody is assigned.
     * @param redblockKey The PROJECT-KEY of the redblock
     * @param customMessage An optional note to show in the DM
     * @return The redblock that was notified about
     */
    CompletableFuture<Result<GfRedblock>> notifyRedblock(String redblockKey, @Nullable String customMessage);

    /**
     * DMs each user the list of their incomplete redblocks in the world's project on Discord, through the api's outbox
     * (redblock.notifyall). Fails if outbox publishing is disabled or the world is not mapped to a project.
     * @param world The world whose project's redblocks are listed
     * @param users The users to notify
     * @param customMessage An optional note to show in the DM
     * @return A successful result once the notification was published
     */
    CompletableFuture<Result<Void>> notifyUsers(World world, List<GfUser> users, @Nullable String customMessage);

}
