package net.greenfieldmc.core.greenfieldapi.models.outbox;

/**
 * The body of POST /outbox.
 * @param type The message type, as {category}.{name}
 * @param data The message content
 */
public record GfOutboxPublishRequest(String type, Object data) {
}
