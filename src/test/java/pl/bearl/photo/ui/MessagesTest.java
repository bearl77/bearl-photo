package pl.bearl.photo.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import pl.bearl.photo.app.UserText;

class MessagesTest {

    private static final Pattern ARGUMENT = Pattern.compile("\\{(\\d+)[^}]*}");

    @AfterEach
    void backToPolish() {
        Messages.setLanguage(Language.POLISH);
    }

    @Test
    void everyLanguageHasTheSameKeys() {
        Set<String> polish = Messages.keys(Language.POLISH);
        for (Language language : Language.values()) {
            assertThat(new TreeSet<>(Messages.keys(language))).as("klucze %s", language)
                    .isEqualTo(new TreeSet<>(polish));
        }
    }

    @Test
    void everyTextUsesTheSameArgumentsInEveryLanguage() {
        for (String key : Messages.keys(Language.POLISH)) {
            Set<String> expected = arguments(Messages.pattern(Language.POLISH, key));
            for (Language language : Language.values()) {
                assertThat(arguments(Messages.pattern(language, key))).as("argumenty %s w %s", key, language)
                        .isEqualTo(expected);
            }
        }
    }

    @Test
    void textFollowsCurrentLanguage() {
        Messages.setLanguage(Language.ENGLISH);
        assertThat(Messages.get("photos.many")).isEqualTo("photos");

        Messages.setLanguage(Language.POLISH);
        assertThat(Messages.get("photos.many")).isEqualTo("zdjęć");
    }

    @Test
    void applicationTextIsComposedInCurrentLanguage() {
        UserText text = UserText.of("problem.eject.exitCode", "udisksctl", 1);

        assertThat(Messages.text(text)).isEqualTo("udisksctl zakończył się kodem 1");
        Messages.setLanguage(Language.ENGLISH);
        assertThat(Messages.text(text)).isEqualTo("udisksctl exited with code 1");
        assertThat(Messages.text(UserText.plain("target is busy"))).isEqualTo("target is busy");
    }

    @Test
    void everyKeyUsedByApplicationLayerExists() throws IOException {
        Pattern used = Pattern.compile("UserText\\.of\\(\"([^\"]+)\"");
        Set<String> keys = new TreeSet<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                Matcher matcher = used.matcher(Files.readString(file));
                while (matcher.find()) {
                    keys.add(matcher.group(1));
                }
            }
        }
        assertThat(keys).isNotEmpty();
        for (Language language : Language.values()) {
            assertThat(Messages.keys(language)).as("klucze w %s", language).containsAll(keys);
        }
    }

    private static Set<String> arguments(String pattern) {
        Set<String> found = new TreeSet<>();
        Matcher matcher = ARGUMENT.matcher(pattern);
        while (matcher.find()) {
            found.add(matcher.group(1));
        }
        return found;
    }
}
