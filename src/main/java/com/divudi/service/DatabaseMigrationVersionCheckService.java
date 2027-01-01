package com.divudi.service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;

/**
 * Fetches the wiki-hosted DDL "Last Update" version string, so that Update
 * Database can record the schema version it applied.
 */
@Stateless
public class DatabaseMigrationVersionCheckService {

    private static final String WIKI_DDL_URL = "https://github.com/hmislk/hmis/wiki/Database-Schema-DDL-Generation-Guide";
    private static final Pattern WIKI_DDL_VERSION_PATTERN
            = Pattern.compile("Last Update\\s*-\\s*(\\d{4}\\.\\d{2}\\.\\d{2}\\s+\\d{2}[.:]\\d{2})");

    /**
     * Fetches the wiki page and extracts the "Last Update" DDL version
     * string, e.g. "2026.08.07 04.00". Returns null on any network or parse
     * failure — callers must treat null as "unknown, fall back to the
     * legacy check" rather than raising an error.
     */
    @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
    public String fetchWikiDdlVersion() {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(WIKI_DDL_URL);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("User-Agent", "HMIS-Schema-Checker/1.0");
            int status = conn.getResponseCode();
            if (status == 200) {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        Matcher m = WIKI_DDL_VERSION_PATTERN.matcher(line);
                        if (m.find()) {
                            return m.group(1).trim();
                        }
                    }
                }
            }
        } catch (Exception e) {
            // Network or parse failure — return null so caller falls back to legacy check
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
        return null;
    }
}
