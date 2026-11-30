package com.vyorasound.api;

import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class HttpUrlConnectionDownloader extends Downloader {
    @Override
    public Response execute(Request request) throws IOException, ReCaptchaException {
        HttpURLConnection connection = (HttpURLConnection) URI.create(request.url()).toURL().openConnection();
        connection.setRequestMethod(request.httpMethod());
        connection.setConnectTimeout(15_000);
        connection.setReadTimeout(25_000);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("User-Agent",
                "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/126 Safari/537.36");

        Map<String, List<String>> headers = request.headers();
        if (headers != null) {
            headers.forEach((name, values) -> {
                if (name != null && values != null && !values.isEmpty()) {
                    connection.setRequestProperty(name, String.join(",", values));
                }
            });
        }

        byte[] body = request.dataToSend();
        if (body != null && body.length > 0) {
            connection.setDoOutput(true);
            connection.getOutputStream().write(body);
        }

        int status = connection.getResponseCode();
        InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
        String responseBody = "";
        if (stream != null) {
            try (InputStream input = stream; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                input.transferTo(output);
                responseBody = output.toString(java.nio.charset.StandardCharsets.UTF_8);
            }
        }

        Map<String, List<String>> responseHeaders = new LinkedHashMap<>();
        connection.getHeaderFields().forEach((key, value) -> {
            if (key != null && value != null) responseHeaders.put(key, value);
        });
        String latestUrl = connection.getURL().toString();
        String message = connection.getResponseMessage();
        connection.disconnect();
        return new Response(status, message, responseHeaders, responseBody, latestUrl);
    }
}
