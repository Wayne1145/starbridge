package dev.starbridge;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The versions Forge enforces must be the ones the release lock file ships and tests. */
class PinnedUpstreamTest {
    private static String modsToml() throws IOException {
        try (InputStream in = Objects.requireNonNull(PinnedUpstreamTest.class.getResourceAsStream("/META-INF/mods.toml"))) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String range(String toml, String modId) {
        var m = Pattern.compile("modId=\"" + Pattern.quote(modId) + "\"\\s+mandatory=\\w+\\s+versionRange=\"([^\"]+)\"").matcher(toml);
        assertTrue(m.find(), modId + " is declared");
        return m.group(1);
    }

    @Test
    void reflectionTargetsArePinnedToTheLockedBuilds() throws IOException {
        String toml = modsToml();
        String lock = Files.readString(Path.of("pack/original-spaceflight.lock.json"));
        assertEquals("[2.4.11]", range(toml, "valkyrienskies"));
        assertTrue(lock.contains("\"valkyrienskies-120-2.4.11.jar\""), "lock file ships VS 2.4.11");
        assertEquals("[0.6.2-beta]", range(toml, "retrofit"));
        assertTrue(lock.contains("\"retrofit-forge-0.6.2-beta.jar\""), "lock file ships Retrofit 0.6.2-beta");
    }
}
