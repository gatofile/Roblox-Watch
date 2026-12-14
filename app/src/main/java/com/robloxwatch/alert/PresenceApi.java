package com.robloxwatch.alert;

import android.content.Context;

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
        Account(long id, String username) { this.id = id; this.username = username; }
    }

    static Account lookup(String username) throws IOException, JSONException {
        JSONObject body = new JSONObject().put("usernames", new JSONArray().put(username))
                .put("excludeBannedUsers", false);
        JSONArray result = post(null, "https://users.roblox.com/v1/usernames/users", body)
                .getJSONArray("data");
        if (result.length() == 0) return null;
        JSONObject user = result.getJSONObject(0);
        return new Account(user.getLong("id"), user.getString("name"));
    }

    static int check(Context context, long id) throws IOException, JSONException {
        String cookie; try { cookie = SessionStore.get(context); } catch (Exception e) { throw new IOException("Could not read saved Roblox session.", e); }
        if (cookie == null || cookie.isEmpty()) throw new IOException("Sign in to Roblox again.");
        JSONObject body = new JSONObject().put("userIds", new JSONArray().put(id));
        JSONArray result = post(cookie, "https://presence.roblox.com/v1/presence/users", body)
                .getJSONArray("userPresences");
        for (int i = 0; i < result.length(); i++) {
            JSONObject presence = result.getJSONObject(i);
            if (presence.getLong("userId") == id) return presence.getInt("userPresenceType");
        }
        throw new IOException("Roblox did not return presence for this user.");
    }

    static Account authenticatedUser(Context context) throws IOException, JSONException {
        String cookie; try { cookie = SessionStore.get(context); } catch (Exception e) { throw new IOException("Could not read saved Roblox session.", e); }
        if (cookie == null || cookie.isEmpty()) throw new IOException("No Roblox session.");
        HttpURLConnection connection = (HttpURLConnection) new URL(
                "https://users.roblox.com/v1/users/authenticated").openConnection();
        try {
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(12000);
            connection.setRequestProperty("Cookie", ".ROBLOSECURITY=" + cookie);
            connection.setRequestProperty("Accept", "application/json");
            int code = connection.getResponseCode();
            if (code == 401 || code == 403) throw new IOException("Roblox sign-in expired. Sign in again.");
            if (code != 200) throw new IOException("Could not verify Roblox sign-in (HTTP " + code + ").");
            JSONObject user = read(connection.getInputStream());
            return new Account(user.getLong("id"), user.getString("name"));
        } finally { connection.disconnect(); }
    }

    private static JSONObject post(String cookie, String endpoint, JSONObject body)
            throws IOException, JSONException {
        HttpURLConnection connection = open(endpoint, cookie);
        try {
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setDoOutput(true);
            byte[] request = body.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(request.length);
            try (OutputStream stream = connection.getOutputStream()) { stream.write(request); }
            int code = connection.getResponseCode();
            String csrf = connection.getHeaderField("x-csrf-token");
            if (code == 403 && cookie != null && csrf != null && !csrf.isEmpty()) {
                connection.disconnect();
                connection = open(endpoint, cookie);
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setRequestProperty("x-csrf-token", csrf);
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(request.length);
                try (OutputStream stream = connection.getOutputStream()) { stream.write(request); }
                code = connection.getResponseCode();
            }
            if (code == 401) throw new IOException("Roblox sign-in expired or authentication was rejected (HTTP 401).");
            if (code == 403) throw new IOException("Roblox rejected this session (HTTP 403). Sign in again.");
            if (code != 200) throw new IOException("Roblox API error (HTTP " + code + ").");
            return read(connection.getInputStream());
        } finally { connection.disconnect(); }
    }

    private static HttpURLConnection open(String endpoint, String cookie) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(endpoint).openConnection();
        c.setConnectTimeout(12000);
        c.setReadTimeout(12000);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Accept", "application/json");
        c.setRequestProperty("User-Agent", "RobloxWatch Android");
        if (cookie != null) c.setRequestProperty("Cookie", ".ROBLOSECURITY=" + cookie);
        return c;
    }

    private static JSONObject read(InputStream stream) throws IOException, JSONException {
        try (InputStream in = stream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = in.read(buffer)) != -1) {
                if (out.size() + count > 32768) throw new IOException("Roblox response too large.");
                out.write(buffer, 0, count);
            }
            return new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
        }
    }
}