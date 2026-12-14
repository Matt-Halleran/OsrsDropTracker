package com.droptracker;

import com.droptracker.PlayerDropClient.AddPlayerRequestMessage;
import com.google.gson.Gson;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.events.GameStateChanged;
import net.runelite.client.util.Text;
import okhttp3.*;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.io.IOException;

@Slf4j
@Singleton
public class AccountHandler
{
    private final Client client;
    private final OkHttpClient httpClient;
    private final Gson gson;
    private final DropTrackerConfig config;

    // Starts pending so enabling the plugin while already logged in
    // still uploads; re-armed on every LOGGED_IN.
    private boolean uploadPending = true;
    private volatile String lastUploadedPlayerKey;

    @Inject
    public AccountHandler(Client client, OkHttpClient httpClient, Gson gson, DropTrackerConfig config)
    {
        this.client = client;
        this.httpClient = httpClient;
        this.gson = gson;
        this.config = config;
    }

    public void handleGameStateChanged(GameStateChanged e)
    {
        if (e.getGameState() == GameState.LOGGED_IN)
        {
            // Local player name often isn't populated yet at LOGGED_IN;
            // attempt the upload on a following game tick instead.
            uploadPending = true;
        }
    }

    public void handleGameTick()
    {
        if (!uploadPending)
        {
            return;
        }

        if (!config.submitDrops())
        {
            // Keep uploadPending set so enabling the toggle mid-session
            // uploads on the next tick without needing a relog.
            return;
        }

        Player localPlayer = client.getLocalPlayer();
        if (localPlayer == null || localPlayer.getName() == null)
        {
            return;
        }

        uploadPending = false;

        // RuneLite returns names with non-breaking spaces; the API only
        // lowercases, so normalize to regular spaces before sending.
        String playerName = Text.removeTags(localPlayer.getName()).replace('\u00A0', ' ');
        uploadPlayerInfo(client.getAccountHash(), playerName);
    }

    private void uploadPlayerInfo(long accountHash, String playerName)
    {
        if (accountHash == -1 || playerName == null || playerName.isEmpty())
        {
            return;
        }

        // World hops re-fire LOGGED_IN; skip if this account already
        // uploaded successfully this session. Only set on success, so a
        // failed upload retries on the next login/hop.
        String playerKey = accountHash + ":" + playerName;
        if (playerKey.equals(lastUploadedPlayerKey))
        {
            return;
        }

        var apiRequest = new AddPlayerRequestMessage();
        apiRequest.playerHash = accountHash;
        apiRequest.playerName = playerName;

        String json = gson.toJson(apiRequest);

        RequestBody body = RequestBody.create(MediaType.get("application/json; charset=utf-8"), json);
        Request request = new Request.Builder()
                .url(ApiConstants.API_BASE_URL + ApiConstants.API_PLAYER_ENDPOINT)
                .post(body)
                .build();

        httpClient.newCall(request).enqueue(new Callback()
        {
            @Override
            public void onFailure(Call call, IOException e)
            {
                log.debug("Player info upload failed for {}", playerName);
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException
            {
                try (response)
                {
                    if (!response.isSuccessful())
                    {
                        log.debug("Player info upload returned {}", response.code());
                        return;
                    }

                    lastUploadedPlayerKey = playerKey;
                    log.debug("Player info uploaded for {}", playerName);
                }
            }
        });
    }
}
