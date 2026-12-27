package org.example.kalkulationsprogramm.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.flyway.autoconfigure.FlywayProperties;
import org.springframework.boot.health.autoconfigure.actuate.endpoint.HealthEndpointProperties;
import org.springframework.boot.hibernate.autoconfigure.HibernateProperties;
import org.springframework.boot.jackson.autoconfigure.JacksonProperties;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.boot.jpa.autoconfigure.JpaProperties;
import org.springframework.boot.servlet.autoconfigure.MultipartProperties;
import org.springframework.boot.servlet.autoconfigure.ServletEncodingProperties;
import org.springframework.boot.web.server.autoconfigure.ServerProperties;
import org.springframework.boot.webmvc.autoconfigure.WebMvcProperties;
import org.springframework.core.env.PropertiesPropertySource;
import org.springframework.core.env.StandardEnvironment;

/**
 * Bindet die ECHTEN Einstellungen aus {@code src/main/resources} an die
 * Spring-Boot-Klassen, die sie beim Start lesen.
 *
 * <p>Die Tests laufen sonst nur mit {@code src/test/resources/application.properties},
 * die gleichnamige Datei des Programms wird von ihr verdeckt. So blieb unbemerkt,
 * dass Spring Boot 4.2 den Wert {@code ant_path_matcher} für
 * {@code spring.mvc.pathmatch.matching-strategy} nicht mehr kennt: Die CI war grün,
 * das Programm startete nicht. Ein ungültiger Wert in einer dieser Gruppen lässt
 * jetzt schon den Build scheitern.
 *
 * <p>Gelesen wird mit {@link Properties} (UTF-8) statt mit Boots eigenem Lader;
 * solange die Dateien keine Mehrfach-Dokumente ({@code #---}) enthalten, ist das gleich.
 */
class AnwendungsEinstellungenTest {

    private static final Path RESSOURCEN = Path.of("src", "main", "resources");

    static Stream<Arguments> gruppen() {
        return Stream.of("application.properties", "application-docker.properties")
                .flatMap(datei -> Stream.of(
                        Arguments.of(datei, "spring.mvc", WebMvcProperties.class),
                        Arguments.of(datei, "spring.jackson", JacksonProperties.class),
                        Arguments.of(datei, "spring.flyway", FlywayProperties.class),
                        Arguments.of(datei, "spring.jpa", JpaProperties.class),
                        Arguments.of(datei, "spring.jpa.hibernate", HibernateProperties.class),
                        Arguments.of(datei, "spring.datasource", DataSourceProperties.class),
                        Arguments.of(datei, "spring.servlet.multipart", MultipartProperties.class),
                        Arguments.of(datei, "spring.servlet.encoding", ServletEncodingProperties.class),
                        Arguments.of(datei, "server", ServerProperties.class),
                        Arguments.of(datei, "management.endpoint.health", HealthEndpointProperties.class)));
    }

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("gruppen")
    @DisplayName("Jede Einstellungsgruppe der Programm-Konfiguration lässt sich wie beim Start binden")
    void einstellungenLassenSichBinden(String datei, String praefix, Class<?> ziel) throws IOException {
        Binder binder = Binder.get(umgebungAus(datei));

        assertThatCode(() -> binder.bindOrCreate(praefix, ziel)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Das Docker-Profil setzt den Notschalter der E-Mail-KI nicht; ein- und ausgeschaltet wird nur in den Einstellungen")
    void emailKiImDockerNichtAbgeschaltet() throws IOException {
        assertThat(umgebungAus("application.properties").getProperty("ai.email.enabled")).isEqualTo("true");
        assertThat(umgebungAus("application-docker.properties").getProperty("ai.email.enabled")).isNull();
    }

    private static StandardEnvironment umgebungAus(String datei) throws IOException {
        Properties werte = new Properties();
        try (var leser = Files.newBufferedReader(RESSOURCEN.resolve(datei))) {
            werte.load(leser);
        }
        StandardEnvironment umgebung = new StandardEnvironment();
        umgebung.getPropertySources().addFirst(new PropertiesPropertySource(datei, werte));
        return umgebung;
    }
}
