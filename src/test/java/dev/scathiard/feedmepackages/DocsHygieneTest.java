package dev.scathiard.feedmepackages;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class DocsHygieneTest {
    private static final Pattern KEY = Pattern.compile("([\\w-]+):(?:[ \\t]+(.*))?");
    private static final Pattern LIST_ITEM = Pattern.compile("( *)-[ \\t]+(.+)");
    private static final Pattern SCALAR = Pattern.compile(
            "(?:'((?:[^']|'')*)'|(\"(?:[^\"\\\\]|\\\\.)*\")|([^'\"\\s].*?))(?:[ \\t]+#.*)?");
    private static final Pattern FENCE = Pattern.compile(" {0,3}(`{3,}|~{3,})(.*)");
    private static final Pattern CODE_SPAN = Pattern.compile("(?s)(?<!`)(`+)(?!`).*?(?<!`)\\1(?!`)");
    private static final Pattern LINK = Pattern.compile("!?\\[[^\\]]*\\]\\(([^)]+)\\)");
    private static final Pattern LINK_TITLE = Pattern.compile("\\s+(?:\"[^\"]*\"|'[^']*')$");
    private static final Pattern VERSION_HEADING = Pattern.compile("(?m)^## \\[[^\\]\\r\\n]+\\]");

    private final Path repoRoot = findRepoRoot();
    private final Path docsDir = repoRoot.resolve("docs");

    private static Path findRepoRoot() {
        Path start = Path.of("").toAbsolutePath().normalize();
        for (Path dir = start; dir != null; dir = dir.getParent()) {
            if (Files.isRegularFile(dir.resolve("settings.gradle")) && Files.isRegularFile(dir.resolve("gradle.properties")))
                return dir;
        }
        return fail("No repository with settings.gradle and gradle.properties at or above " + start);
    }

    @Test
    void docsTopLevelWhitelist() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(docsDir), "docs/ not present in public-only checkout");
        Set<String> dirs = new HashSet<>(), files = new HashSet<>();
        try (var entries = Files.newDirectoryStream(docsDir)) {
            for (Path entry : entries) {
                String name = entry.getFileName().toString();
                if (Files.isDirectory(entry)) {
                    if (!name.equals(".git")) dirs.add(name);
                } else {
                    assertTrue(Files.isRegularFile(entry), "Unexpected docs entry: " + entry);
                    files.add(name);
                }
            }
        }
        assertEquals(Set.of("spec", "decision"), dirs, "Directories in " + docsDir);
        assertEquals(Set.of("工作流.md", "工作流.canvas", "Github规范.md", "工程与测试指南.md"), files, "Files in " + docsDir);
    }

    @Test
    void docsFrontmatterAndActiveStatus() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(docsDir), "docs/ not present in public-only checkout");
        for (Path file : markdownFiles(docsDir)) {
            String text = readLf(file);
            Header header = frontmatter(file, text);
            Path relative = docsDir.relativize(file);
            String expected = relative.getNameCount() == 1 ? "guide" : relative.getName(0).toString();
            assertTrue(relative.getNameCount() == 1 || Set.of("spec", "decision").contains(expected), file + ": unexpected document location");
            assertEquals(expected, header.values().get("doc_type"), file + ": doc_type");
            assertEquals("active", header.values().get("status"), file + ": status");
            assertTrue(header.values().getOrDefault("updated", "").matches("\\d{4}-\\d{2}-\\d{2}"), file + ": expected updated: YYYY-MM-DD");
        }
    }

    @Test
    void docsRelativeMarkdownLinksResolve() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(docsDir), "docs/ not present in public-only checkout");
        List<Path> files = markdownFiles(docsDir);
        Path agents = repoRoot.resolve("AGENTS.md");
        if (Files.exists(agents)) files.add(agents);
        for (Path file : files) {
            for (Path target : localLinks(file, true))
                assertTrue(Files.exists(target), file + ": broken link to " + target);
        }
    }

    @Test
    void specAndDecisionCodeRefsExist() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(docsDir), "docs/ not present in public-only checkout");
        for (String subdir : List.of("spec", "decision")) {
            for (Path file : markdownFiles(docsDir.resolve(subdir))) {
                List<String> refs = frontmatter(file, readLf(file)).lists().get("code_refs");
                assertTrue(refs != null && !refs.isEmpty(), file + ": code_refs must be a nonempty list");
                for (String ref : refs) {
                    Path target = relativeTarget(file, repoRoot, ref);
                    assertTrue(Files.exists(target), file + ": missing code_refs entry: " + ref);
                }
            }
        }
    }

    @Test
    void workflowCanvasIsValidJsonCanvas() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(docsDir), "docs/ not present in public-only checkout");
        Path file = docsDir.resolve("工作流.canvas");
        String json = readLf(file);
        Object parsed = assertDoesNotThrow(() -> StrictJson.parse(json), file + ": invalid JSON");
        assertInstanceOf(Map.class, parsed, file + ": expected a JSON object");
        @SuppressWarnings("unchecked")
        Map<String, Object> canvas = (Map<String, Object>) parsed;
        Set<String> nodeIds = new HashSet<>();
        for (Object node : array(canvas, "nodes", file)) {
            String id = canvasString(node, "id", file + " nodes");
            assertTrue(nodeIds.add(id), file + ": duplicate node ID " + id);
        }
        Set<String> allIds = new HashSet<>(nodeIds);
        for (Object edge : array(canvas, "edges", file)) {
            String id = canvasString(edge, "id", file + " edges");
            assertTrue(allIds.add(id), file + ": duplicate canvas ID " + id);
            for (String field : List.of("fromNode", "toNode")) {
                String endpoint = canvasString(edge, field, file + " edge " + id);
                assertTrue(nodeIds.contains(endpoint), file + ": edge " + id + " has unknown " + field + " " + endpoint);
            }
        }
    }

    @Test
    void publicRootBilingualDocsIntegrity() throws IOException {
        Path chinese = repoRoot.resolve("README.md"), english = repoRoot.resolve("readme.en.md");
        for (Path from : List.of(chinese, english)) {
            Path to = from.equals(chinese) ? english : chinese;
            // A Linux checkout also needs the exact filename case when the test runs on Windows.
            assertTrue(localLinks(from, false).stream().anyMatch(link -> link.toString().equals(to.toString())),
                    from + ": missing language link to " + to.getFileName());
        }
        Path changelog = repoRoot.resolve("CHANGELOG.md");
        assertTrue(VERSION_HEADING.matcher(prose(readUtf8(changelog))).find(), changelog + ": missing ## [version] heading");
        readUtf8(repoRoot.resolve("UNLICENSE"));
    }

    private static List<Path> markdownFiles(Path dir) throws IOException {
        assertTrue(Files.isDirectory(dir), "Missing document directory: " + dir);
        List<Path> files = new ArrayList<>();
        collectMarkdown(dir, files);
        assertFalse(files.isEmpty(), "No Markdown files in " + dir);
        return files;
    }

    private static void collectMarkdown(Path dir, List<Path> files) throws IOException {
        try (var entries = Files.newDirectoryStream(dir)) {
            for (Path entry : entries) {
                String name = entry.getFileName().toString();
                if (name.equals(".git")) continue;
                if (Files.isDirectory(entry, LinkOption.NOFOLLOW_LINKS)) collectMarkdown(entry, files);
                else if (name.endsWith(".md") && Files.isRegularFile(entry)) files.add(entry);
            }
        }
    }

    private static String readUtf8(Path file) throws IOException {
        assertTrue(Files.isRegularFile(file), "Missing file: " + file);
        byte[] bytes = Files.readAllBytes(file);
        boolean bom = bytes.length >= 3 && bytes[0] == (byte) 0xEF && bytes[1] == (byte) 0xBB && bytes[2] == (byte) 0xBF;
        assertFalse(bom, file + ": UTF-8 BOM");
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException ex) {
            return fail(file + ": invalid UTF-8", ex);
        }
    }

    private static String readLf(Path file) throws IOException {
        String text = readUtf8(file);
        assertFalse(text.contains("\r"), file + ": expected LF line endings");
        return text;
    }

    private record Header(Map<String, String> values, Map<String, List<String>> lists) {}

    // The project uses a flat YAML mapping of scalars and block lists.
    private static Header frontmatter(Path file, String text) {
        String[] lines = text.split("\n", -1);
        assertEquals("---", lines[0], file + ": missing opening ---");
        var header = new Header(new HashMap<>(), new HashMap<>());
        List<String> list = null;
        int listIndent = -1;
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i].stripTrailing();
            if (line.equals("---")) return header;
            if (line.isEmpty() || line.stripLeading().startsWith("#")) continue;
            String where = file + ":" + (i + 1);
            var item = LIST_ITEM.matcher(line);
            if (item.matches()) {
                assertNotNull(list, where + ": list item requires a preceding key:");
                int indent = item.group(1).length();
                assertTrue(listIndent == -1 || listIndent == indent, where + ": inconsistent list indentation");
                listIndent = indent;
                String value = scalar(item.group(2).strip(), where);
                assertFalse(value.isBlank(), where + ": empty list item");
                list.add(value);
                continue;
            }
            var key = KEY.matcher(line);
            assertTrue(key.matches(), where + ": expected key: value or - item");
            String name = key.group(1);
            assertFalse(header.values().containsKey(name) || header.lists().containsKey(name), where + ": duplicate key " + name);
            String raw = key.group(2);
            list = null;
            listIndent = -1;
            if (raw == null || raw.startsWith("#")) {
                list = new ArrayList<>();
                header.lists().put(name, list);
            } else {
                header.values().put(name, scalar(raw, where));
            }
        }
        return fail(file + ": missing closing ---");
    }

    private static String scalar(String raw, String where) {
        var match = SCALAR.matcher(raw);
        assertTrue(match.matches(), where + ": malformed YAML scalar " + raw);
        if (match.group(1) != null) return match.group(1).replace("''", "'");
        if (match.group(2) != null)
            return assertDoesNotThrow(() -> (String) StrictJson.parse(match.group(2)), where + ": invalid quoted scalar");
        String plain = match.group(3);
        assertFalse("!&*[]{},#|>@%`".indexOf(plain.charAt(0)) >= 0 || plain.matches("[-?:](?:\\s.*)?"),
                where + ": expected a plain or quoted scalar, or a block list");
        assertFalse(plain.matches(".*:(?:\\s.*|$)"), where + ": quote a scalar containing a mapping separator");
        return plain;
    }

    private static String prose(String markdown) {
        StringBuilder text = new StringBuilder();
        String open = null;
        for (String line : markdown.lines().toList()) {
            var fence = FENCE.matcher(line);
            if (open != null) {
                if (fence.matches() && fence.group(1).startsWith(open) && fence.group(2).isBlank()) open = null;
            } else if (fence.matches() && !(fence.group(1).startsWith("`") && fence.group(2).contains("`"))) {
                open = fence.group(1);
            } else {
                text.append(line).append('\n');
            }
        }
        return CODE_SPAN.matcher(text).replaceAll(" ");
    }

    private static List<Path> localLinks(Path file, boolean includeImages) throws IOException {
        List<Path> links = new ArrayList<>();
        var matcher = LINK.matcher(prose(readUtf8(file)));
        while (matcher.find()) {
            if (!includeImages && matcher.group().startsWith("!")) continue;
            String target = LINK_TITLE.matcher(matcher.group(1).strip()).replaceFirst("");
            if (target.startsWith("<") && target.endsWith(">")) target = target.substring(1, target.length() - 1);
            String lower = target.toLowerCase(Locale.ROOT);
            if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("mailto:") || target.startsWith("#")) continue;
            int fragment = target.indexOf('#');
            String path = fragment < 0 ? target : target.substring(0, fragment);
            // URLDecoder uses HTML form rules. A literal plus in a Markdown path is a filename character.
            String decoded = assertDoesNotThrow(() -> URLDecoder.decode(path.replace("+", "%2B"), StandardCharsets.UTF_8),
                    file + ": invalid percent escape in " + path);
            links.add(relativeTarget(file, file.getParent(), decoded));
        }
        return links;
    }

    private static Path relativeTarget(Path document, Path base, String value) {
        Path path = assertDoesNotThrow(() -> Path.of(value), document + ": invalid path " + value);
        assertTrue(path.getRoot() == null && !value.isBlank(), document + ": expected a relative path, got " + value);
        return base.resolve(path).normalize();
    }

    @SuppressWarnings("unchecked")
    private static List<Object> array(Map<String, Object> object, String field, Path file) {
        Object value = object.get(field);
        assertTrue(value instanceof List<?> list && !list.isEmpty(), file + ": expected nonempty " + field + " array");
        return (List<Object>) value;
    }

    private static String canvasString(Object element, String field, String where) {
        assertInstanceOf(Map.class, element, where + ": expected an object");
        Object value = ((Map<?, ?>) element).get(field);
        assertTrue(value instanceof String text && !text.isBlank(), where + ": expected nonempty string " + field);
        return (String) value;
    }

    /** Zero-dependency strict RFC 8259 JSON parser for pure-JUnit tests without runtime deps. */
    private static final class StrictJson {
        private final String src;
        private int pos;

        private StrictJson(String src) {
            this.src = src;
        }

        static Object parse(String text) {
            StrictJson parser = new StrictJson(text);
            parser.skipWs();
            Object value = parser.readValue();
            parser.skipWs();
            if (parser.pos != parser.src.length())
                throw new IllegalArgumentException("Trailing content at index " + parser.pos);
            return value;
        }

        private Object readValue() {
            if (pos >= src.length()) throw new IllegalArgumentException("Unexpected end of JSON");
            return switch (src.charAt(pos)) {
                case '{' -> readObject();
                case '[' -> readArray();
                case '"' -> readString();
                case 't' -> readLiteral("true", Boolean.TRUE);
                case 'f' -> readLiteral("false", Boolean.FALSE);
                case 'n' -> readLiteral("null", null);
                default -> readNumber();
            };
        }

        private Map<String, Object> readObject() {
            pos++; // '{'
            skipWs();
            Map<String, Object> map = new LinkedHashMap<>();
            if (peek('}')) {
                pos++;
                return map;
            }
            while (true) {
                skipWs();
                if (!peek('"')) throw new IllegalArgumentException("Expected object key at " + pos);
                String key = readString();
                skipWs();
                expect(':');
                skipWs();
                if (map.put(key, readValue()) != null)
                    throw new IllegalArgumentException("Duplicate JSON key: " + key);
                skipWs();
                if (peek('}')) {
                    pos++;
                    return map;
                }
                expect(',');
            }
        }

        private List<Object> readArray() {
            pos++; // '['
            skipWs();
            List<Object> list = new ArrayList<>();
            if (peek(']')) {
                pos++;
                return list;
            }
            while (true) {
                skipWs();
                list.add(readValue());
                skipWs();
                if (peek(']')) {
                    pos++;
                    return list;
                }
                expect(',');
            }
        }

        private String readString() {
            expect('"');
            StringBuilder out = new StringBuilder();
            while (pos < src.length()) {
                char c = src.charAt(pos++);
                if (c == '"') return out.toString();
                if (c < 0x20) throw new IllegalArgumentException("Unescaped control char at " + (pos - 1));
                if (c == '\\') {
                    if (pos >= src.length()) throw new IllegalArgumentException("Unterminated escape");
                    char esc = src.charAt(pos++);
                    switch (esc) {
                        case '"', '\\', '/' -> out.append(esc);
                        case 'b' -> out.append('\b');
                        case 'f' -> out.append('\f');
                        case 'n' -> out.append('\n');
                        case 'r' -> out.append('\r');
                        case 't' -> out.append('\t');
                        case 'u' -> {
                            if (pos + 4 > src.length()) throw new IllegalArgumentException("Incomplete unicode escape");
                            String hex = src.substring(pos, pos + 4);
                            out.append((char) Integer.parseInt(hex, 16));
                            pos += 4;
                        }
                        default -> throw new IllegalArgumentException("Invalid escape \\" + esc);
                    }
                } else {
                    out.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated JSON string");
        }

        private Object readLiteral(String literal, Object value) {
            if (!src.startsWith(literal, pos))
                throw new IllegalArgumentException("Unexpected token at " + pos);
            pos += literal.length();
            return value;
        }

        private Number readNumber() {
            int start = pos;
            if (peek('-')) pos++;
            if (peek('0')) {
                pos++;
            } else if (pos < src.length() && src.charAt(pos) >= '1' && src.charAt(pos) <= '9') {
                while (pos < src.length() && Character.isDigit(src.charAt(pos))) pos++;
            } else {
                throw new IllegalArgumentException("Invalid JSON number at " + start);
            }
            boolean floating = false;
            if (peek('.')) {
                floating = true;
                pos++;
                int fracStart = pos;
                while (pos < src.length() && Character.isDigit(src.charAt(pos))) pos++;
                if (pos == fracStart) throw new IllegalArgumentException("Empty fraction at " + pos);
            }
            if (peek('e') || peek('E')) {
                floating = true;
                pos++;
                if (peek('+') || peek('-')) pos++;
                int expStart = pos;
                while (pos < src.length() && Character.isDigit(src.charAt(pos))) pos++;
                if (pos == expStart) throw new IllegalArgumentException("Empty exponent at " + pos);
            }
            String token = src.substring(start, pos);
            return floating ? Double.valueOf(token) : Long.valueOf(token);
        }

        private void skipWs() {
            while (pos < src.length()) {
                char c = src.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') pos++;
                else break;
            }
        }

        private boolean peek(char expected) {
            return pos < src.length() && src.charAt(pos) == expected;
        }

        private void expect(char expected) {
            if (!peek(expected)) throw new IllegalArgumentException("Expected '" + expected + "' at " + pos);
            pos++;
        }
    }
}
