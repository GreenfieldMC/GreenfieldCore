package net.greenfieldmc.core.redblock.services;

import com.njdaeger.pdk.serviceprovider.Nullable;
import net.greenfieldmc.core.IGreenfieldCorePlugin;
import net.greenfieldmc.core.greenfieldapi.models.Result;
import net.greenfieldmc.core.greenfieldapi.models.redblocks.GfRedblock;
import net.greenfieldmc.core.greenfieldapi.models.redblocks.GfRedblockProject;
import net.greenfieldmc.core.greenfieldapi.models.redblocks.GfRedblockRoleAssignment;
import net.greenfieldmc.core.greenfieldapi.models.redblocks.GfRedblockSearchResult;
import net.greenfieldmc.core.greenfieldapi.models.redblocks.GfRedblockUserAssignment;
import net.greenfieldmc.core.greenfieldapi.models.redblocks.apimodels.GfRedblockSearchRequest;
import net.greenfieldmc.core.greenfieldapi.models.users.GfUser;
import net.greenfieldmc.core.greenfieldapi.models.outbox.GfRedblockNotifyAllData;
import net.greenfieldmc.core.greenfieldapi.models.outbox.GfRedblockNotifyData;
import net.greenfieldmc.core.greenfieldapi.services.IGreenfieldOutboxApiService;
import net.greenfieldmc.core.greenfieldapi.services.IGreenfieldRedblockApiService;
import net.greenfieldmc.core.greenfieldapi.services.IGreenfieldUserApiService;
import net.greenfieldmc.core.redblock.RedblockMessages;
import net.greenfieldmc.core.shared.services.IDynmapService;
import net.greenfieldmc.core.shared.services.IUserService;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;

import static net.greenfieldmc.core.Util.*;
import static net.greenfieldmc.core.redblock.RedblockConstants.*;
import static net.greenfieldmc.core.redblock.services.RedblockDynmapLoader.*;
import static net.greenfieldmc.core.redblock.services.RedblockServiceHelpers.*;

/**
 * Api backed redblock service. The api is the source of truth; this service keeps an in-memory cache of the active
 * (incomplete or pending) redblocks and keeps the world (cube, sign, display entity) and Dynmap in sync with the api.
 * <p>
 * All returned futures complete off the main thread. World changes are hopped onto the main thread, so never join
 * these futures from the main thread.
 */
public class RedblockServiceV2Impl implements IRedblockServiceV2 {

    private static final int CACHE_LOAD_PAGE_SIZE = 50;

    private final IGreenfieldCorePlugin plugin;
    private final Logger logger;
    private final @Nullable IDynmapService dynmapService;
    private final IGreenfieldRedblockApiService redblockApiService;
    private final IGreenfieldUserApiService userApiService;
    private final IUserService userService;
    private final IRedblockConfigService configService;
    private final IGreenfieldOutboxApiService outboxApiService;

    // only active (incomplete or pending, not deleted) redblocks are kept in here
    private final Map<String, GfRedblock> activeRedblocks = new ConcurrentHashMap<>();

    private final Map<String, GfRedblockProject> projects = new ConcurrentHashMap<>();

    // dynmapLoader is only taken so the marker sets are created before this service adds markers
    public RedblockServiceV2Impl(IGreenfieldCorePlugin plugin, Logger logger, @Nullable IDynmapService dynmapService, RedblockDynmapLoader dynmapLoader, IGreenfieldRedblockApiService redblockApiService, IGreenfieldUserApiService userApiService, IUserService userService, IRedblockConfigService configService, IGreenfieldOutboxApiService outboxApiService) {
        this.outboxApiService = outboxApiService;
        this.plugin = plugin;
        this.logger = logger;
        this.dynmapService = dynmapService;
        this.redblockApiService = redblockApiService;
        this.userApiService = userApiService;
        this.userService = userService;
        this.configService = configService;

        // the module cannot work with a missing or partial cache, so fail to enable instead. Nothing in the load hops
        // onto the main thread, so blocking here is safe
        try {
            loadCache().join();
        } catch (CompletionException e) {
            var cause = e.getCause() == null ? e : e.getCause();
            throw new RuntimeException("Failed to load RedBlocks from the api: " + cause.getMessage(), cause);
        }
    }

    @Override
    public CompletableFuture<Result<GfRedblock>> getRedblock(String redblockKey) {
        var cached = activeRedblocks.get(redblockKey);
        if (cached != null) {
            refreshRedblock(redblockKey).thenAccept(result -> {
                if (result.isFailure()) logger.warning("Failed to refresh redblock cache for key " + redblockKey + ": " + result.getErrorMessage());
            });
            return CompletableFuture.completedFuture(Result.success(cached));
        }
        return fetchRedblock(redblockKey);
    }

    @Override
    public List<GfRedblock> getRedblocks(Predicate<GfRedblock> filter) {
        if (filter == null) return List.copyOf(activeRedblocks.values());
        return activeRedblocks.values().stream().filter(filter).toList();
    }

    @Override
    public CompletableFuture<Result<GfRedblockSearchResult>> searchRedblocks(World world, GfRedblockSearchRequest searchRequest) {
        var projectKey = configService.getProjectKey(world);
        if (projectKey == null) return failed(RedblockMessages.ERROR_WORLD_NOT_MAPPED.apply(world.getName()));
        return redblockApiService.searchRedblocks(projectKey, searchRequest);
    }

    @Override
    public CompletableFuture<Result<GfRedblock>> createRedblock(String message, Player createdBy, Location location, @Nullable List<GfUser> userAssignments, @Nullable List<String> roleAssignments) {
        var projectKey = configService.getProjectKey(location.getWorld());
        if (projectKey == null) return failed(RedblockMessages.ERROR_WORLD_NOT_MAPPED.apply(location.getWorld().getName()));

        var userIds = userAssignments == null ? List.<Long>of() : userAssignments.stream().map(GfUser::getUserId).toList();
        var roles = roleAssignments == null ? List.<String>of() : roleAssignments;

        return resolveUserId(createdBy)
                .thenCompose(ifSuccess(userId -> redblockApiService.createRedblock(projectKey, location, message, STATUS_INCOMPLETE, userId, userIds, roles)))
                .thenCompose(ifSuccess((rb) -> createRedblockDisplay(rb, userAssignments, roleAssignments)))
                .thenApply(result -> result.ifSuccess(rb -> publishRedblockEvent(OUTBOX_ASSIGNED, rb.getKey(), assigneeIds(rb))));
    }

    @Override
    public CompletableFuture<Result<GfRedblock>> editRedblock(String redblockKey, @Nullable String message, @Nullable List<GfUser> userAdditions, @Nullable List<GfUser> userRemovals, @Nullable List<String> roleAdditions, @Nullable List<String> roleRemovals, GfUser editedBy) {
        return fetchRedblock(redblockKey).thenCompose(ifSuccess(redblock -> {
            var changes = new ArrayList<CompletableFuture<? extends Result<?>>>();

            if (message != null && !message.isBlank() && !message.equals(redblock.getMessage()))
                changes.add(redblockApiService.updateRedblock(redblockKey, message, editedBy.getUserId()));

            var userIdsToRemove = userRemovals != null
                    ? userRemovals.isEmpty()
                      ? redblock.getUserAssignments().stream().map(GfRedblockUserAssignment::getAssignedTo).toList()
                      : userRemovals.stream().map(GfUser::getUserId).toList()
                    : List.<Long>of();

            userIdsToRemove.stream()
                    .filter(redblock::isUserAssigned)
                    .forEach(userIdToRemove -> changes.add(redblockApiService.removeRedblockUserAssignment(redblockKey, userIdToRemove)));

            if (userAdditions != null) userAdditions.stream()
                    .filter(user -> !redblock.isUserAssigned(user))
                    .forEach(user -> changes.add(redblockApiService.addRedblockUserAssignment(redblockKey, user.getUserId(), editedBy.getUserId())));

            var rolesToRemove = roleRemovals != null
                    ? roleRemovals.isEmpty()
                      ? redblock.getRoleAssignments().stream().map(GfRedblockRoleAssignment::getRoleName).toList()
                      : roleRemovals
                    : List.<String>of();

            rolesToRemove.stream()
                    .filter(redblock::isRoleAssigned)
                    .forEach(role -> changes.add(redblockApiService.removeRedblockRoleAssignment(redblockKey, role)));

            if (roleAdditions != null) roleAdditions.stream()
                    .filter(role -> !redblock.isRoleAssigned(role))
                    .forEach(role -> changes.add(redblockApiService.addRedblockRoleAssignment(redblockKey, role, editedBy.getUserId())));

            return CompletableFuture.allOf(changes.toArray(CompletableFuture[]::new)).thenCompose(v -> {
                var errors = changes.stream().map(CompletableFuture::join).filter(Result::isFailure).map(Result::getErrorMessage).toList();
                // re-render with the assignments the api now has, so the world matches whatever did get saved
                return refreshRedblock(redblockKey)
                        // diffing before and after only notifies about changes that were actually saved
                        .thenApply(result -> result.ifSuccess(rb -> {
                            var before = assigneeIds(redblock);
                            var after = assigneeIds(rb);
                            publishRedblockEvent(OUTBOX_ASSIGNED, redblockKey, after.stream().filter(id -> !before.contains(id)).toList());
                            publishRedblockEvent(OUTBOX_UNASSIGNED, redblockKey, before.stream().filter(id -> !after.contains(id)).toList());
                        }))
                        .thenCompose(ifSuccess(rb -> resolveAssignedUsers(rb).thenCompose(users -> createRedblockDisplay(rb, users, rb.getRoleAssignments().stream().map(GfRedblockRoleAssignment::getRoleName).toList()))))
                        .thenApply(rendered -> errors.isEmpty() || rendered.isFailure()
                                ? rendered
                                : Result.failure(RedblockMessages.ERROR_EDIT_PARTIALLY_SAVED.apply(redblockKey, errors)));
            });
        }));
    }

    @Override
    public CompletableFuture<Result<GfRedblock>> completeRedblock(String redblockKey, Player completedBy) {
        return changeStatus(redblockKey, completedBy, STATUS_PENDING)
                .thenApply(result -> result.ifSuccess(rb -> publishRedblockEvent(OUTBOX_COMPLETED, redblockKey, assigneeIds(rb))));
    }

    @Override
    public CompletableFuture<Result<GfRedblock>> approveRedblock(String redblockKey, Player approvedBy) {
        return changeStatus(redblockKey, approvedBy, STATUS_APPROVED)
                .thenApply(result -> result.ifSuccess(rb -> publishRedblockEvent(OUTBOX_APPROVED, redblockKey, assigneeIds(rb))));
    }

    @Override
    public CompletableFuture<Result<GfRedblock>> denyRedblock(String redblockKey, Player deniedBy) {
        return changeStatus(redblockKey, deniedBy, STATUS_INCOMPLETE)
                .thenApply(result -> result.ifSuccess(rb -> publishRedblockEvent(OUTBOX_DENIED, redblockKey, assigneeIds(rb))));
    }

    @Override
    public CompletableFuture<Result<GfRedblock>> deleteRedblock(String redblockKey, Player deletedBy) {
        return fetchRedblock(redblockKey).thenCompose(ifSuccess(redblock -> resolveUserId(deletedBy)
                .thenCompose(ifSuccess(userId -> redblockApiService.deleteRedblock(redblockKey, userId)))
                .thenCompose(ifSuccess(v -> removeRedblockDisplay(redblock)))
                .thenApply(result -> result.ifSuccess(rb -> publishRedblockEvent(OUTBOX_DELETED, redblockKey, assigneeIds(redblock))))));
    }

    @Override
    public CompletableFuture<Result<List<GfRedblockProject>>> getProjects() {
        if (!projects.isEmpty()) return CompletableFuture.completedFuture(Result.success(List.copyOf(projects.values())));
        return redblockApiService.getProjects().thenApply(result -> result.ifSuccess(projectList -> projectList.forEach(project -> projects.put(project.getProjectKey(), project))));
    }

    @Override
    public CompletableFuture<Result<GfRedblock>> refreshRedblockDisplay(String redblockKey) {
        return refreshRedblock(redblockKey).thenCompose(ifSuccess(redblock -> {
            if (!redblock.isActive()) return CompletableFuture.completedFuture(Result.success(redblock));
            var roles = redblock.getRoleAssignments().stream().map(GfRedblockRoleAssignment::getRoleName).toList();
            return resolveAssignedUsers(redblock).thenCompose(users -> createRedblockDisplay(redblock, users, roles));
        }));
    }

    @Override
    public CompletableFuture<Result<GfRedblock>> notifyRedblock(String redblockKey, @Nullable String customMessage) {
        if (!configService.isOutboxEnabled()) return failed(RedblockMessages.ERROR_OUTBOX_DISABLED);

        return getRedblock(redblockKey).thenCompose(ifSuccess(redblock -> {
            var recipients = redblock.getUserAssignments().stream().map(GfRedblockUserAssignment::getAssignedTo).distinct().toList();
            if (recipients.isEmpty()) return failed(RedblockMessages.ERROR_REDBLOCK_NO_ASSIGNEES.apply(redblockKey));

            return outboxApiService.publish(OUTBOX_NOTIFY_SINGLE, new GfRedblockNotifyData(redblock.getKey(), recipients, customMessage))
                    .thenApply(result -> result.isSuccess() ? Result.success(redblock) : Result.failure(result.getErrorMessage()));
        }));
    }

    @Override
    public CompletableFuture<Result<Void>> notifyUsers(World world, List<GfUser> users, @Nullable String customMessage) {
        if (!configService.isOutboxEnabled()) return failed(RedblockMessages.ERROR_OUTBOX_DISABLED);

        var projectKey = configService.getProjectKey(world);
        if (projectKey == null) return failed(RedblockMessages.ERROR_WORLD_NOT_MAPPED.apply(world.getName()));

        var uuids = users.stream().map(GfUser::getMinecraftUuid).distinct().toList();
        return outboxApiService.publish(OUTBOX_NOTIFY_ALL, new GfRedblockNotifyAllData(projectKey, uuids, customMessage));
    }

    // region Helper Methods

    /**
     * Publishes a single-redblock outbox message (e.g. redblock.assigned) to the given users. Does nothing when outbox
     * publishing is disabled or there is nobody to notify. Never fails the action that triggered it: the action has
     * already been saved, so a failed publish is only logged.
     */
    private void publishRedblockEvent(String type, String redblockKey, List<Long> recipients) {
        if (!configService.isOutboxEnabled() || recipients.isEmpty()) return;
        outboxApiService.publish(type, new GfRedblockNotifyData(redblockKey, recipients.stream().distinct().toList(), null))
                .thenAccept(result -> {
                    if (result.isFailure()) logger.warning("Failed to publish " + type + " for RedBlock " + redblockKey + ": " + result.getErrorMessage());
                });
    }

    private static List<Long> assigneeIds(GfRedblock redblock) {
        return redblock.getUserAssignments().stream().map(GfRedblockUserAssignment::getAssignedTo).distinct().toList();
    }

    // region Display methods

    /**
     * Places the cube, sign and display entity of an active redblock, saves the display entity to the api, and updates
     * its Dynmap marker. Any display entities previously saved for the redblock are removed first.
     */
    private CompletableFuture<Result<GfRedblock>> createRedblockDisplay(GfRedblock redblock, List<GfUser> assignedUsers, List<String> assignedRoles) {
        logger.info("Creating display for RedBlock " + redblock.getKey() + " in the world.");
        var location = getLocation(redblock);
        if (location == null) return failed(RedblockMessages.ERROR_PROJECT_WORLD_NOT_LOADED.apply(redblock.getKey()));

        var woolMaterial = STATUS_PENDING.equalsIgnoreCase(redblock.getLatestStatus())
                ? Material.LIME_WOOL
                : (assignedUsers == null || assignedUsers.isEmpty()) && (assignedRoles == null || assignedRoles.isEmpty())
                        ? Material.ORANGE_WOOL
                        : Material.RED_WOOL;
        var signText = STATUS_PENDING.equalsIgnoreCase(redblock.getLatestStatus())
                ? RedblockMessages.SIGN_CLICK_TO_APPROVE_OR_DENY
                : RedblockMessages.SIGN_CLICK_THIS_IF_COMPLETED;

        return runSync(plugin, () -> {
            // entities are only found once their chunk's entities are loaded, which getEntities waits for. Without this,
            // the old display entities of a redblock in an unloaded chunk would be left behind
            location.getChunk().getEntities();
            removeEntities(redblock.getEntities());
            createCube(woolMaterial, location, signText);
            return createDisplay(redblock.getKey(), assignedUsers, assignedRoles, location, redblock.getMessage());
        }).thenCompose(displayUuid -> redblockApiService.replaceRedblockEntities(redblock.getKey(), List.of(displayUuid)))
          .thenCompose(entitiesResult -> {
              if (entitiesResult.isFailure()) logger.warning("Failed to save the display entity of RedBlock " + redblock.getKey() + ": " + entitiesResult.getErrorMessage());
              // bypass the cache, which still holds the display entity ids from before this one was spawned
              return refreshRedblock(redblock.getKey());
          })
          .thenApply(result -> result.ifSuccess(rb -> updateDynmapMarker(rb, assignedUsers, assignedRoles)))
          .exceptionally(ex -> {
              logger.log(Level.SEVERE, "Failed to place RedBlock " + redblock.getKey() + " in the world.", ex);
              return Result.failure(RedblockMessages.ERROR_REDBLOCK_NOT_PLACED.apply(redblock.getKey()));
          });
    }

    /**
     * Removes the cube, sign, display entities and Dynmap marker of a redblock that is no longer active.
     */
    private CompletableFuture<Result<GfRedblock>> removeRedblockDisplay(GfRedblock redblock) {
        activeRedblocks.remove(redblock.getKey());
        deleteDynmapMarker(redblock.getKey());

        var location = getLocation(redblock);
        if (location == null) return failed(RedblockMessages.ERROR_PROJECT_WORLD_NOT_LOADED.apply(redblock.getKey()));

        return runSync(plugin, () -> {
            removeEntities(redblock.getEntities());
            createCube(Material.AIR, location);
            return null;
        }).thenCompose(v -> redblockApiService.clearRedblockEntities(redblock.getKey()))
          .thenApply(cleared -> {
              if (cleared.isFailure()) logger.warning("Failed to clear the display entities of RedBlock " + redblock.getKey() + ": " + cleared.getErrorMessage());
              return Result.success(redblock);
          })
          .exceptionally(ex -> {
              logger.log(Level.SEVERE, "Failed to remove RedBlock " + redblock.getKey() + " from the world.", ex);
              return Result.failure(RedblockMessages.ERROR_REDBLOCK_NOT_REMOVED.apply(redblock.getKey()));
          });
    }

    // endregion

    // region Dynmap methods

    private void updateDynmapMarker(GfRedblock redblock, List<GfUser> assignedUsers, List<String> assignedRoles) {
        if (dynmapService == null) return;
        deleteDynmapMarker(redblock.getKey());

        var location = getLocation(redblock);
        if (!redblock.isActive() || location == null) return;

        var pending = STATUS_PENDING.equalsIgnoreCase(redblock.getLatestStatus());
        var markerHtml = createMarkerHtml(redblock, pending ? STATUS_PENDING : STATUS_INCOMPLETE, assignedUsers, assignedRoles);
        if (!dynmapService.tryCreateMarker(pending ? PENDING_MARKER_SET : INCOMPLETE_MARKER_SET, redblock.getKey() + "_redblock", markerHtml, location, pending ? PENDING_MARKER_ICON : INCOMPLETE_MARKER_ICON, true))
            logger.warning("Failed to create RedBlock marker for " + redblock.getKey());
    }

    private void deleteDynmapMarker(String redblockKey) {
        if (dynmapService == null) return;
        dynmapService.tryDeleteMarker(INCOMPLETE_MARKER_SET, redblockKey + "_redblock");
        dynmapService.tryDeleteMarker(PENDING_MARKER_SET, redblockKey + "_redblock");
    }

    // endregion

    // region Cache warming methods

    /**
     * Loads every active redblock of every mapped project into the cache, and adds their Dynmap markers. Completes
     * exceptionally if any project or redblock fails to load.
     */
    private CompletableFuture<Void> loadCache() {
        logger.info("Loading RedBlocks from the api...");

        var projectLoad = getProjects().thenAccept(result -> {
            if (result.isFailure()) throw new IllegalStateException("Could not load RedBlock projects: " + result.getErrorMessage());
        });
        // projects are loaded one after another so only one page is in flight at a time
        var redblockLoad = CompletableFuture.<Void>completedFuture(null);
        for (var projectKey : configService.getMappedProjectKeys()) {
            redblockLoad = redblockLoad.thenCompose(v -> forEachActiveRedblock(projectKey, 1, redblock -> {
                var roles = redblock.getRoleAssignments().stream().map(GfRedblockRoleAssignment::getRoleName).toList();
                return resolveAssignedUsers(redblock).thenAccept(users -> updateDynmapMarker(redblock, users, roles));
            }));
        }

        return CompletableFuture.allOf(projectLoad, redblockLoad)
                .thenRun(() -> logger.info("Loaded " + activeRedblocks.size() + " active RedBlocks."));
    }

    // endregion

    /**
     * Fetches every active redblock of a project from the api, one page at a time, which also puts it in the cache, and
     * runs the action on each one. Completes exceptionally if a search or fetch fails, a searched redblock can't be
     * found, or an action completes exceptionally.
     */
    private CompletableFuture<Void> forEachActiveRedblock(String projectKey, long page, Function<GfRedblock, CompletableFuture<Void>> action) {
        var search = new GfRedblockSearchRequest();
        search.addFilterGroup(new GfRedblockSearchRequest.FilterGroup()
                .status(GfRedblockSearchRequest.StatusFilter.anyOf(STATUS_INCOMPLETE, STATUS_PENDING))
                .deletion(GfRedblockSearchRequest.DeletionFilter.notDeleted()));
        search.resultsPerPage = CACHE_LOAD_PAGE_SIZE;
        search.currentPage = page;

        return redblockApiService.searchRedblocks(projectKey, search).thenCompose(result -> {
            if (result.isFailure())
                return CompletableFuture.failedFuture(new IllegalStateException("Could not search project " + projectKey + " (page " + page + "): " + result.getErrorMessage()));

            // the search only returns the lightweight model, so the full redblocks of the page are fetched in one bulk
            // request. This bypasses the cache, so redblocks added to the api after the cache was loaded are found too
            var hits = result.getData().getResults();
            var hasMorePages = !hits.isEmpty() && page * CACHE_LOAD_PAGE_SIZE < result.getData().getTotalResults();
            var keys = hits.stream().map(hit -> hit.getKey()).toList();
            return getRedblocksByKeys(keys).thenCompose(fetched -> {
                if (fetched.isFailure())
                    return CompletableFuture.failedFuture(new IllegalStateException("Could not load RedBlocks of project " + projectKey + " (page " + page + "): " + fetched.getErrorMessage()));
                return CompletableFuture.allOf(fetched.getData().stream().map(action).toArray(CompletableFuture[]::new));
            }).thenCompose(v -> hasMorePages
                    ? forEachActiveRedblock(projectKey, page + 1, action)
                    : CompletableFuture.completedFuture(null));
        });
    }

    /**
     * Fetches several redblocks from the api in one request, bypassing the cache, then caches the active ones and evicts
     * the rest. Fails if the request fails or any of the redblocks can't be found.
     */
    @Override
    public CompletableFuture<Result<List<GfRedblock>>> getRedblocksByKeys(List<String> redblockKeys) {
        if (redblockKeys.isEmpty()) return CompletableFuture.completedFuture(Result.success(List.of()));
        return redblockApiService.getRedblocks(redblockKeys).thenApply(result -> {
            if (result.isFailure()) return Result.failure(result.getErrorMessage());
            if (!result.getData().notFound().isEmpty()) return Result.failure("RedBlocks not found: " + String.join(", ", result.getData().notFound()));

            var redblocks = result.getData().redblocks();
            redblocks.forEach(redblock -> {
                if (redblock.isActive()) activeRedblocks.put(redblock.getKey(), redblock);
                else activeRedblocks.remove(redblock.getKey());
            });
            return Result.success(redblocks);
        });
    }

    private CompletableFuture<Result<GfRedblock>> changeStatus(String redblockKey, Player changedBy, String newStatus) {
        return fetchRedblock(redblockKey).thenCompose(ifSuccess(redblock -> resolveUserId(changedBy)
                .thenCompose(ifSuccess(userId -> redblockApiService.addRedblockStatus(redblockKey, newStatus, userId)))
                .thenCompose(ifSuccess(_ -> refreshRedblock(redblockKey)))
                .thenCompose(ifSuccess(updated -> STATUS_APPROVED.equals(newStatus) ? removeRedblockDisplay(updated) : createRedblockDisplay(updated, resolveAssignedUsers(updated).join(), updated.getRoleAssignments().stream().map(GfRedblockRoleAssignment::getRoleName).toList())))));
    }

    /**
     * Fetches a redblock from the api and puts it in the cache if it is active, or evicts it if it is not.
     */
    private CompletableFuture<Result<GfRedblock>> fetchRedblock(String redblockKey) {
        var cached = activeRedblocks.get(redblockKey);
        if (cached != null) return CompletableFuture.completedFuture(Result.success(cached));
        return refreshRedblock(redblockKey);
    }

    /**
     * Always fetches a redblock from the api, bypassing the cache, then caches it if it is active or evicts it if not.
     */
    private CompletableFuture<Result<GfRedblock>> refreshRedblock(String redblockKey) {
        return redblockApiService.getRedblock(redblockKey).thenApply(result -> result.ifSuccess(redblock -> {
            if (redblock.isActive()) activeRedblocks.put(redblock.getKey(), redblock);
            else activeRedblocks.remove(redblock.getKey());
        }));
    }

    private CompletableFuture<Result<Long>> resolveUserId(Player player) {
        var user = userService.getUserByUuid(player.getUniqueId());
        if (user != null) return CompletableFuture.completedFuture(Result.success(user.getUserId()));
        return userApiService.getUserByMinecraftUuid(player.getUniqueId()).thenApply(result -> result.map(GfUser::getUserId));
    }

    /**
     * Resolves the users assigned to a redblock, using the user cache first and the api for any that are not cached.
     * Users that cannot be resolved are left out.
     */
    private CompletableFuture<List<GfUser>> resolveAssignedUsers(GfRedblock redblock) {
        var lookups = redblock.getUserAssignments().stream()
                .map(assignment -> {
                    var cached = userService.getUserById(assignment.getAssignedTo());
                    if (cached != null) return CompletableFuture.completedFuture(Result.success(cached));
                    return userApiService.getUserById(assignment.getAssignedTo()).thenApply(result -> result.ifFailure(error ->
                            logger.warning("Failed to resolve user " + assignment.getAssignedTo() + " assigned to RedBlock " + redblock.getKey() + ": " + error)));
                })
                .toList();

        return CompletableFuture.allOf(lookups.toArray(CompletableFuture[]::new)).thenApply(v -> lookups.stream()
                .map(CompletableFuture::join)
                .filter(Result::isSuccess)
                .map(Result::getData)
                .toList());
    }

    private @Nullable Location getLocation(GfRedblock redblock) {
        var world = configService.getWorld(configService.getProjectKeyOf(redblock.getKey()));
        return world == null ? null : new Location(world, redblock.getX(), redblock.getY(), redblock.getZ());
    }

    // endregion
}
