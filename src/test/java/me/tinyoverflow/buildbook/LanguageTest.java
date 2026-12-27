package me.tinyoverflow.buildbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class LanguageTest {
    private static final Pattern PLACEHOLDER = Pattern.compile("%(?:\\d+\\$)?[sd]");
    private static final Pattern KEY = Pattern.compile("(?:translatable\\(|Text |pick\\.large\" : first == null \\? )\"?(buildbook\\.[a-z_.]*[a-z])[\"}]");

    private static Map<String, List<String>> placeholders(String language) throws IOException {
        var found = new TreeMap<String, List<String>>();
        var json = JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/buildbook/lang/" + language + ".json"))).getAsJsonObject();
        json.entrySet().forEach(it -> found.put(it.getKey(), PLACEHOLDER.matcher(it.getValue().getAsString()).results().map(MatchResult::group).sorted().toList()));
        return found;
    }

    @Test
    void bothLanguagesHaveTheSameKeysAndPlaceholders() throws IOException {
        assertEquals(placeholders("de_de"), placeholders("en_us"));
    }

    @Test
    void everyUsedTextExists() throws IOException {
        var known = placeholders("en_us").keySet();
        int found = 0;
        try (Stream<Path> files = Files.walk(Path.of("src/main"))) {
            for (Path file : files.filter(it -> it.toString().endsWith(".java") || it.toString().endsWith(".xml")).toList()) {
                for (MatchResult key : KEY.matcher(Files.readString(file)).results().toList()) {
                    // The rest of the key is added in the code.
                    if (known.stream().noneMatch(it -> it.equals(key.group(1)))) throw new AssertionError(file + ": " + key.group(1));
                    found++;
                }
            }
        }
        assertTrue(found > 40, "Only " + found + " texts found");
    }
}
