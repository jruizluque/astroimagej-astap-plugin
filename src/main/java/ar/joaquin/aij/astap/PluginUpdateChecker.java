package ar.joaquin.aij.astap;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class PluginUpdateChecker {
    private static final String RELEASE_URL =
            "https://api.github.com/repos/jruizluque/astroimagej-astap-plugin/releases/latest";

    enum Status {
        NO_RELEASE,
        CURRENT,
        UPDATE_AVAILABLE
    }

    static final class Result {
        final Status status;
        final String releaseUrl;

        private Result(Status status, String releaseUrl) {
            this.status = status;
            this.releaseUrl = releaseUrl;
        }
    }

    static final class RateLimitException extends IOException {
        private static final long serialVersionUID = 1L;

        private RateLimitException() {
            super("GitHub API rate limit exceeded.");
        }
    }

    private PluginUpdateChecker() {
    }

    static Result checkForUpdates(String currentVersion) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) URI.create(RELEASE_URL).toURL().openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(15000);
        connection.setRequestProperty("Accept", "application/vnd.github+json");
        connection.setRequestProperty("User-Agent", "AstroImageJ-ASTAP-Plugin");
        try {
            int status = connection.getResponseCode();
            if (status == HttpURLConnection.HTTP_NOT_FOUND) {
                return new Result(Status.NO_RELEASE, null);
            }
            if (status != HttpURLConnection.HTTP_OK) {
                throw apiError(status, readErrorBody(connection));
            }
            String body;
            try (InputStream stream = connection.getInputStream()) {
                body = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            }
            return parseResponse(status, body, currentVersion);
        } finally {
            connection.disconnect();
        }
    }

    static Result parseResponse(int status, String body, String currentVersion) throws IOException {
        if (status == HttpURLConnection.HTTP_NOT_FOUND) {
            return new Result(Status.NO_RELEASE, null);
        }
        if (status != HttpURLConnection.HTTP_OK) {
            throw apiError(status, body);
        }
        if (body == null) {
            throw new IOException("GitHub release response is empty.");
        }

        Object parsed = new JsonParser(body).parse();
        if (!(parsed instanceof Map)) {
            throw new IOException("GitHub release response is not a JSON object.");
        }
        Map<?, ?> release = (Map<?, ?>) parsed;
        String tagName = requiredString(release, "tag_name");
        if (compareVersions(tagName, currentVersion) <= 0) {
            return new Result(Status.CURRENT, null);
        }
        return new Result(Status.UPDATE_AVAILABLE, releasePageUrl(release));
    }

    private static String readErrorBody(HttpURLConnection connection) throws IOException {
        InputStream stream = connection.getErrorStream();
        if (stream == null) {
            return "";
        }
        try (InputStream errorStream = stream) {
            return new String(errorStream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static IOException apiError(int status, String body) {
        String normalized = body.toLowerCase(Locale.ROOT);
        if (status == HttpURLConnection.HTTP_FORBIDDEN
                && (normalized.contains("api rate limit exceeded")
                || normalized.contains("secondary rate limit"))) {
            return new RateLimitException();
        }
        return new IOException("GitHub API returned HTTP " + status);
    }

    static int compareVersions(String first, String second) throws IOException {
        BigInteger[] firstParts = parseVersion(first);
        BigInteger[] secondParts = parseVersion(second);
        for (int i = 0; i < firstParts.length; i++) {
            int comparison = firstParts[i].compareTo(secondParts[i]);
            if (comparison != 0) {
                return comparison;
            }
        }
        return 0;
    }

    private static BigInteger[] parseVersion(String value) throws IOException {
        String normalized = value == null ? "" : value.trim();
        if (normalized.startsWith("v") || normalized.startsWith("V")) {
            normalized = normalized.substring(1);
        }
        String[] parts = normalized.split("\\.", -1);
        if (parts.length != 3) {
            throw new IOException("Invalid plugin version: " + value);
        }
        BigInteger[] parsed = new BigInteger[3];
        for (int i = 0; i < parts.length; i++) {
            if (!parts[i].matches("0|[1-9][0-9]*")) {
                throw new IOException("Invalid plugin version: " + value);
            }
            parsed[i] = new BigInteger(parts[i]);
        }
        return parsed;
    }

    private static String releasePageUrl(Map<?, ?> release) throws IOException {
        Object assetsValue = release.get("assets");
        if (!(assetsValue instanceof List)) {
            throw new IOException("The latest GitHub release does not include assets.");
        }
        for (Object assetValue : (List<?>) assetsValue) {
            if (!(assetValue instanceof Map)) {
                continue;
            }
            Map<?, ?> asset = (Map<?, ?>) assetValue;
            Object name = asset.get("name");
            if (!(name instanceof String) || !((String) name).toLowerCase(Locale.ROOT).endsWith(".jar")) {
                continue;
            }
            return trustedReleasePageUrl(requiredString(release, "html_url"));
        }
        throw new IOException("The latest GitHub release does not include a JAR asset.");
    }

    private static String trustedReleasePageUrl(String releaseUrl) throws IOException {
        URI uri;
        try {
            uri = URI.create(releaseUrl);
        } catch (IllegalArgumentException exception) {
            throw new IOException("The release page URL is invalid.", exception);
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())
                || !"github.com".equalsIgnoreCase(uri.getHost())
                || uri.getUserInfo() != null) {
            throw new IOException("The release page URL is not a trusted GitHub HTTPS URL.");
        }
        return releaseUrl;
    }

    private static String requiredString(Map<?, ?> values, String key) throws IOException {
        Object value = values.get(key);
        if (!(value instanceof String) || ((String) value).trim().isEmpty()) {
            throw new IOException("GitHub release response is missing " + key + ".");
        }
        return ((String) value).trim();
    }

    private static final class JsonParser {
        private final String input;
        private int position;

        private JsonParser(String input) {
            this.input = input;
        }

        private Object parse() throws IOException {
            Object value = readValue();
            skipWhitespace();
            if (position != input.length()) {
                throw error("Unexpected content after JSON value");
            }
            return value;
        }

        private Object readValue() throws IOException {
            skipWhitespace();
            if (position >= input.length()) {
                throw error("Incomplete JSON value");
            }
            switch (input.charAt(position)) {
                case '{':
                    return readObject();
                case '[':
                    return readArray();
                case '"':
                    return readString();
                case 't':
                    return readLiteral("true", Boolean.TRUE);
                case 'f':
                    return readLiteral("false", Boolean.FALSE);
                case 'n':
                    return readLiteral("null", null);
                default:
                    return readNumber();
            }
        }

        private Map<String, Object> readObject() throws IOException {
            Map<String, Object> result = new LinkedHashMap<>();
            position++;
            skipWhitespace();
            if (take('}')) {
                return result;
            }
            while (true) {
                skipWhitespace();
                if (position >= input.length() || input.charAt(position) != '"') {
                    throw error("Expected an object key");
                }
                String key = readString();
                skipWhitespace();
                if (!take(':')) {
                    throw error("Expected ':'");
                }
                result.put(key, readValue());
                skipWhitespace();
                if (take('}')) {
                    return result;
                }
                if (!take(',')) {
                    throw error("Expected ',' or '}'");
                }
            }
        }

        private List<Object> readArray() throws IOException {
            List<Object> result = new ArrayList<>();
            position++;
            skipWhitespace();
            if (take(']')) {
                return result;
            }
            while (true) {
                result.add(readValue());
                skipWhitespace();
                if (take(']')) {
                    return result;
                }
                if (!take(',')) {
                    throw error("Expected ',' or ']'");
                }
            }
        }

        private String readString() throws IOException {
            position++;
            StringBuilder result = new StringBuilder();
            while (position < input.length()) {
                char current = input.charAt(position++);
                if (current == '"') {
                    return result.toString();
                }
                if (current != '\\') {
                    if (current < 0x20) {
                        throw error("Unescaped control character in string");
                    }
                    result.append(current);
                    continue;
                }
                if (position >= input.length()) {
                    throw error("Incomplete string escape");
                }
                char escaped = input.charAt(position++);
                switch (escaped) {
                    case '"':
                    case '\\':
                    case '/':
                        result.append(escaped);
                        break;
                    case 'b':
                        result.append('\b');
                        break;
                    case 'f':
                        result.append('\f');
                        break;
                    case 'n':
                        result.append('\n');
                        break;
                    case 'r':
                        result.append('\r');
                        break;
                    case 't':
                        result.append('\t');
                        break;
                    case 'u':
                        if (position + 4 > input.length()) {
                            throw error("Incomplete Unicode escape");
                        }
                        try {
                            result.append((char) Integer.parseInt(input.substring(position, position + 4), 16));
                        } catch (NumberFormatException exception) {
                            throw error("Invalid Unicode escape");
                        }
                        position += 4;
                        break;
                    default:
                        throw error("Invalid string escape");
                }
            }
            throw error("Unterminated string");
        }

        private Object readNumber() throws IOException {
            int start = position;
            take('-');
            if (take('0')) {
                if (position < input.length() && Character.isDigit(input.charAt(position))) {
                    throw error("Invalid JSON number");
                }
            } else {
                readRequiredDigits();
            }
            if (take('.')) {
                readRequiredDigits();
            }
            if (position < input.length() && (input.charAt(position) == 'e' || input.charAt(position) == 'E')) {
                position++;
                if (position < input.length() && (input.charAt(position) == '+' || input.charAt(position) == '-')) {
                    position++;
                }
                readRequiredDigits();
            }
            if (start == position) {
                throw error("Invalid JSON value");
            }
            try {
                return new BigDecimal(input.substring(start, position));
            } catch (NumberFormatException exception) {
                throw error("Invalid JSON number");
            }
        }

        private void readRequiredDigits() throws IOException {
            int start = position;
            while (position < input.length() && input.charAt(position) >= '0' && input.charAt(position) <= '9') {
                position++;
            }
            if (start == position) {
                throw error("Expected a digit in JSON number");
            }
        }

        private Object readLiteral(String literal, Object value) throws IOException {
            if (!input.startsWith(literal, position)) {
                throw error("Invalid JSON value");
            }
            position += literal.length();
            return value;
        }

        private boolean take(char expected) {
            if (position < input.length() && input.charAt(position) == expected) {
                position++;
                return true;
            }
            return false;
        }

        private void skipWhitespace() {
            while (position < input.length() && Character.isWhitespace(input.charAt(position))) {
                position++;
            }
        }

        private IOException error(String message) {
            return new IOException(message + " at position " + position);
        }
    }
}
