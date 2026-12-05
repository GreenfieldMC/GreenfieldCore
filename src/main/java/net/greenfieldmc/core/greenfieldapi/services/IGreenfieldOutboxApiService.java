package net.greenfieldmc.core.greenfieldapi.services;

import net.greenfieldmc.core.greenfieldapi.models.Result;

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

}
