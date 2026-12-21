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

    @Test
    void japaneseAreaGroupMessagesAreHumanReadable() throws IOException {
        Properties properties = load("messages.properties");
        assertEquals("北部", properties.getProperty("spot.area.group.north"));
        assertEquals("中部", properties.getProperty("spot.area.group.central"));
        assertEquals("南部", properties.getProperty("spot.area.group.south"));
    }

    @Test
    void areaRequiredAndErrorMessagesExistInEveryBundle() throws IOException {
        for (String bundle : LOCALE_BUNDLES) {
            Properties properties = load(bundle);
            assertNotNull(properties.getProperty("spot.area.required"), bundle);
            assertNotNull(properties.getProperty("error.title"), bundle);
            assertNotNull(properties.getProperty("error.heading"), bundle);
        }
    }

    @Test
    void japaneseAreaRequiredAndErrorMessagesAreReadable() throws IOException {
        Properties properties = load("messages.properties");
        assertEquals("滞在エリアを1つ以上選択してください",
                properties.getProperty("spot.area.required"));
        assertEquals("ページを表示できませんでした", properties.getProperty("error.heading"));
    }

    private Properties load(String bundle) throws IOException {
        Properties properties = new Properties();
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(bundle)) {
            assertNotNull(input, bundle + " was not found");
            properties.load(new InputStreamReader(input, StandardCharsets.UTF_8));
        }
        return properties;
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
