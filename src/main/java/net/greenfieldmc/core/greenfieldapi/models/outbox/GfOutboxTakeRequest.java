package net.greenfieldmc.core.greenfieldapi.models.outbox;

import java.util.List;

/**
 * The body of POST /outbox/take.
 * @param types The message types to take; empty takes from every category the client may read
 * @param limit The most messages to return, 1 to 500
 */
public record GfOutboxTakeRequest(List<String> types, int limit) {
}
