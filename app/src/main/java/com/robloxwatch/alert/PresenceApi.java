package com.robloxwatch.alert;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

final class PresenceApi {
    static final class Account {
        final long id;
        final String username;

        Account(long id, String username) {
            this.id = id;
            this.username = username;
        }
    }

    static Account lookup(String username) throws IOException, JSONException {
        JSONObject body = new JSONObject().put("usernames", new JSONArray().put(username))
                .put("excludeBannedUsers", false);
        JSONArray result = post("https://users.roblox.com/v1/usernames/users", body)
                .getJSONArray("data");
        if (result.length() == 0) return null;
        JSONObject user = result.getJSONObject(0);
        return new Account(user.getLong("id"), user.getString("name"));
    }

    static int check(long id) throws IOException, JSONException {
        JSONObject body = new JSONObject().put("userIds", new JSONArray().put(id));
        JSONArray result = post("https://presence.roblox.com/v1/presence/users", body)
                .getJSONArray("userPresences");
        for (int i = 0; i < result.length(); i++) {
            JSONObject presence = result.getJSONObject(i);
            if (presence.getLong("userId") == id) return presence.getInt("userPresenceType");
        }
        throw new IOException("Presence missing");
    }

    private static JSONObject post(String endpoint, JSONObject body)
            throws IOException, JSONException {
        HttpURLConnection connection = (HttpURLConnection) new URL(endpoint).openConnection();
        try {
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(8000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Accept", "application/json");
            connection.setDoOutput(true);
            byte[] request = body.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(request.length);
            try (OutputStream stream = connection.getOutputStream()) {
                stream.write(request);
            }
            int responseCode = connection.getResponseCode();
            if (responseCode != 200) {
                throw new IOException("Roblox returned HTTP " + responseCode
                        + (responseCode == 401 ? " (authentication required)." :
                           responseCode == 403 ? " (request forbidden)." : "."));
            }
            try (InputStream stream = connection.getInputStream();
                 ByteArrayOutputStream response = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                int count;
                while ((count = stream.read(buffer)) != -1) {
                    if (response.size() + count > 32768) throw new IOException("Response too large");
                    response.write(buffer, 0, count);
                }
                return new JSONObject(new String(response.toByteArray(), StandardCharsets.UTF_8));
            }
        } finally {
            connection.disconnect();
        }
    }
}
