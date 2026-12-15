package uk.ac.ntu.eprms.persistence;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepositoryFactoryTest {

    @AfterEach
    void clearPersistenceProperty() {
        System.clearProperty("eprms.persistence");
    }

    @Test
    @DisplayName("JSON mode reports the JSON status-bar label")
    void jsonModeLabel() {
        System.setProperty("eprms.persistence", "json");

        RepositoryFactory factory = RepositoryFactory.fromConfig();

        assertFalse(factory.usesJpa());
        assertEquals("JSON files", factory.modeLabel());
        assertInstanceOf(JsonProjectRepository.class, factory.projects());
        assertInstanceOf(JsonTeamMemberRepository.class, factory.members());
    }

    @Test
    @DisplayName("JPA mode reports the JPA status-bar label")
    void jpaModeLabel() {
        System.setProperty("eprms.persistence", "jpa");

        RepositoryFactory factory = RepositoryFactory.fromConfig();

        assertTrue(factory.usesJpa());
        assertEquals("JPA (H2)", factory.modeLabel());
    }

    @Test
    @DisplayName("An unknown persistence mode falls back to JSON")
    void unknownModeFallsBackToJson() {
        System.setProperty("eprms.persistence", "sqlite");

        RepositoryFactory factory = RepositoryFactory.fromConfig();

        assertFalse(factory.usesJpa());
        assertEquals("JSON files", factory.modeLabel());
        assertInstanceOf(JsonProjectRepository.class, factory.projects());
    }

    @Test
    @DisplayName("Mode names are accepted without worrying about letter case")
    void modeIsCaseInsensitive() {
        System.setProperty("eprms.persistence", " JSON ");

        RepositoryFactory factory = RepositoryFactory.fromConfig();

        assertFalse(factory.usesJpa());
        assertEquals("JSON files", factory.modeLabel());
    }
}
