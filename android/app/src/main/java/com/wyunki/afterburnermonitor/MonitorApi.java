package com.wyunki.afterburnermonitor;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** 与 Windows 端 AfterburnerWebMonitor 的零依赖 HTTP API 通信。 */
final class MonitorApi {
    private final String baseUrl;

    MonitorApi(String baseUrl) {
        this.baseUrl = normalizeBaseUrl(baseUrl);
    }

    String getBaseUrl() {
        return baseUrl;
    }

    JSONObject get(String path) throws IOException, JSONException {
        return request("GET", path, null, 3500);
    }

    JSONObject post(String path, JSONObject body) throws IOException, JSONException {
        return request("POST", path, body == null ? new JSONObject() : body, 6000);
    }

    JSONObject postLong(String path, JSONObject body) throws IOException, JSONException {
        return request("POST", path, body == null ? new JSONObject() : body, 45000);
    }

    private JSONObject request(String method, String path, JSONObject body, int timeoutMs)
            throws IOException, JSONException {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(baseUrl + path);
            // 局域网监控始终直连，避免手机/VPN/代理软件把内网请求转发到错误位置。
            connection = (HttpURLConnection) url.openConnection(Proxy.NO_PROXY);
            connection.setRequestMethod(method);
            connection.setConnectTimeout(timeoutMs);
            connection.setReadTimeout(timeoutMs);
            connection.setUseCaches(false);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Cache-Control", "no-store");
            connection.setRequestProperty("User-Agent", "AfterburnerMonitor-Android/1.0");
            if (body != null && !"GET".equals(method)) {
                byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(payload.length);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(payload);
                }
            }
            int code = connection.getResponseCode();
            InputStream stream = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String text = stream == null ? "" : readAll(stream);
            if (code < 200 || code >= 300) {
                throw new IOException("电脑服务返回 HTTP " + code + (text.isEmpty() ? "" : "：" + text));
            }
            return text.trim().isEmpty() ? new JSONObject() : new JSONObject(text);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String readAll(InputStream input) throws IOException {
        try (InputStream stream = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = stream.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }

    /** 接受 192.168.1.2、192.168.1.2:8777 或完整 http(s) 地址。 */
    static String normalizeBaseUrl(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException("请输入电脑端显示的地址");
        }
        String value = raw.trim();
        if (!value.regionMatches(true, 0, "http://", 0, 7)
                && !value.regionMatches(true, 0, "https://", 0, 8)) {
            value = "http://" + value;
        }
        while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!("http".equals(scheme) || "https".equals(scheme)) || uri.getHost() == null) {
                throw new IllegalArgumentException("地址格式不正确，例如 192.168.1.2:8777");
            }
            String path = uri.getPath();
            if (path != null && !path.isEmpty() && !"/".equals(path)) {
                throw new IllegalArgumentException("只填写服务地址，不要带 /api/data 等路径");
            }
            int port = uri.getPort() == -1 ? 8777 : uri.getPort();
            if (port < 1 || port > 65535) throw new IllegalArgumentException("端口号不正确");
            return new URI(scheme, null, uri.getHost(), port, null, null, null).toString();
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("地址格式不正确，例如 192.168.1.2:8777");
        }
    }
}
