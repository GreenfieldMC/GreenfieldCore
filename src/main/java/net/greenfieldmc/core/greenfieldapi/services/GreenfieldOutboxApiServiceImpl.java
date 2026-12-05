package net.greenfieldmc.core.greenfieldapi.services;

import com.google.gson.JsonObject;
import net.greenfieldmc.core.greenfieldapi.models.Result;
import net.greenfieldmc.core.greenfieldapi.models.outbox.GfOutboxPublishRequest;

import java.util.concurrent.CompletableFuture;

public class GreenfieldOutboxApiServiceImpl implements IGreenfieldOutboxApiService {

    private final IAuthedClientService clientService;

    public GreenfieldOutboxApiServiceImpl(IAuthedClientService clientService) {
        this.clientService = clientService;
    }

    @Override
    public CompletableFuture<Result<Void>> publish(String type, Object data) {
        // the api answers with the published message, which nothing here needs
        return clientService.makePostRequest("/outbox", new GfOutboxPublishRequest(type, data), JsonObject.class)
                .thenApply(result -> result.map(message -> (Void) null));
    }
}
