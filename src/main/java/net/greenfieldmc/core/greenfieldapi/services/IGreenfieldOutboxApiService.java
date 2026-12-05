package net.greenfieldmc.core.greenfieldapi.services;

import net.greenfieldmc.core.greenfieldapi.models.Result;
import net.greenfieldmc.core.greenfieldapi.models.outbox.GfOutboxMessage;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Publishes messages to the api's outbox, which other clients (e.g. the discord bot) take and act on.
 */
public interface IGreenfieldOutboxApiService {

    /**
     * Publishes a message to the outbox. Needs the api role "Outbox.{category}.Write" (or "Outbox.{category}") for the type.
     * @param type The message type, as {category}.{name}, e.g. "redblock.notifysingle"
     * @param data The message content, serialised as JSON
     * @return A successful result once the api has accepted the message
     */
    CompletableFuture<Result<Void>> publish(String type, Object data);

    /**
     * Removes and returns the oldest waiting messages of the given types; each message is only ever returned once.
     * Needs the api role "Outbox.{category}.Read" (or "Outbox.{category}") for every type asked for.
     * @param types The message types to take; empty takes from every category the client may read
     * @param limit The most messages to return, 1 to 500
     * @return The taken messages, oldest first; empty if none are waiting
     */
    CompletableFuture<Result<List<GfOutboxMessage>>> take(List<String> types, int limit);

}
