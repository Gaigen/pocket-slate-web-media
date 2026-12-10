package com.pocketslate.browser;

import com.retroconsoleweb.BrowserSurface;

import java.net.IDN;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

final class BrowserAddress {
    private static final Pattern HOST = Pattern.compile(
            "(?i)^(https?://)?(\\[[^\\]\\s]+]|[^\\s:/?#@]+)(:[0-9]+)?([/?#].*)?$");
    private static final Pattern SCHEME = Pattern.compile("(?i)^(?:[a-z][a-z0-9+.-]*://|about:|blob:|data:|file:|javascript:|mailto:)");

    private BrowserAddress() {}

    static String resolve(String input) {
        String value = input.strip();
        if (value.isEmpty()) return null;

        var match = HOST.matcher(value);
        if (match.matches()) {
            String host = match.group(2);
            if (match.group(1) != null || host.contains(".") || host.startsWith("[") || host.equalsIgnoreCase("localhost")) {
                try {
                    String ascii = host.startsWith("[") ? host : IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES);
                    String port = match.group(3);
                    String path = match.group(4);
                    String url = URI.create("https://" + ascii + (port == null ? "" : port)
                            + (path == null ? "" : path)).toASCIIString();
                    if (BrowserSurface.isWebAddress(url)) return url;
                } catch (IllegalArgumentException ignored) {
                    // An explicit URL will get the address error below.
                }
            }
        }
        if (SCHEME.matcher(value).find()) return null;
        return "https://duckduckgo.com/?q=" + URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    static String host(String url) {
        return IDN.toUnicode(URI.create(url).getHost());
    }
}
