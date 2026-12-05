package net.greenfieldmc.core.greenfieldapi.models.outbox;

import com.google.gson.JsonElement;

import java.util.Date;

/**
 * A message taken from the api's outbox.
 */
public class GfOutboxMessage {

    private long id;

    private String type;

    private JsonElement data;

    private Date createdOn;

    public GfOutboxMessage() {
    }

    /**
     * @return Increases with every message published, so messages can be ordered and told apart in logs
     */
    public long getId() {
        return id;
    }

    /**
     * @return The message type, as {category}.{name}
     */
    public String getType() {
        return type;
    }

    /**
     * @return The message content. Its shape depends on the type
     */
    public JsonElement getData() {
        return data;
    }

    /**
     * @return When the message was published
     */
    public Date getCreatedOn() {
        return createdOn;
    }
}
