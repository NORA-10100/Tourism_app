package com.example.kakeibo.language;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

class MessageBundleKeyCoverageTests {

    private static final String[] LOCALE_BUNDLES = {
        "messages_en.properties",
        "messages_zh_CN.properties",
        "messages_zh_TW.properties",
        "messages_ko.properties"
    };

    @Test
    void everyLocaleBundleContainsAllDefaultMessageKeys() throws IOException {
        Set<String> defaultKeys = loadKeys("messages.properties");

        for (String bundle : LOCALE_BUNDLES) {
            Set<String> localeKeys = loadKeys(bundle);
            Set<String> missing = new TreeSet<>(defaultKeys);
            missing.removeAll(localeKeys);
            Set<String> extra = new TreeSet<>(localeKeys);
            extra.removeAll(defaultKeys);

            assertEquals(Set.of(), missing, bundle + " is missing message keys");
            assertEquals(Set.of(), extra, bundle + " has unknown message keys");
        }
    }

    private Set<String> loadKeys(String bundle) throws IOException {
        InputStream resource = getClass().getClassLoader().getResourceAsStream(bundle);
        assertNotNull(resource, bundle + " was not found");

        Properties properties = new Properties();
        try (InputStreamReader reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties.stringPropertyNames();
    }
}
