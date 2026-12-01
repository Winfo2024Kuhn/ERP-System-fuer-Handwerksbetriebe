package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** Einordnung von Abruf-Fehlern: Log-Zeile ohne Personendaten, vorübergehende Störung, getrennte Verbindung. */
class ImapAbrufFehlerTest {

    @Nested
    class Verbindung {

        @Test
        void isFolderOrStoreClosedErkenntVerbindungsabbruch() {
            jakarta.mail.Folder openFolder = mock(jakarta.mail.Folder.class);
            when(openFolder.isOpen()).thenReturn(true);

            jakarta.mail.Folder closedFolder = mock(jakarta.mail.Folder.class);
            when(closedFolder.isOpen()).thenReturn(false);

            // Folder ist geschlossen
            assertThat(ImapAbrufFehler.isFolderOrStoreClosed(new RuntimeException("test"), closedFolder)).isTrue();

            // FolderOpen, aber Exception ist FolderClosedException
            jakarta.mail.FolderClosedException folderClosedEx = new jakarta.mail.FolderClosedException(openFolder, "closed");
            assertThat(ImapAbrufFehler.isFolderOrStoreClosed(folderClosedEx, openFolder)).isTrue();

            // Gewrappte Exception (z.B. RuntimeException mit Cause FolderClosedException)
            RuntimeException wrapped = new RuntimeException("wrapped", folderClosedEx);
            assertThat(ImapAbrufFehler.isFolderOrStoreClosed(wrapped, openFolder)).isTrue();

            // Normale Exception bei offenem Folder
            assertThat(ImapAbrufFehler.isFolderOrStoreClosed(new IllegalArgumentException("normale Exception"), openFolder)).isFalse();
        }
    }

    @Nested
    class FehlerKurz {

        @Test
        void nenntNurDieErsteZeileDerUrsache() {
            var fehler = new RuntimeException("außen", new IllegalStateException("Zeile eins\nDetail: Max Mustermann"));
            assertThat(ImapAbrufFehler.fehlerKurz(fehler))
                    .isEqualTo("RuntimeException / IllegalStateException: Zeile eins");
        }

        @Test
        void ohneUrsacheUndOhneMeldungNurDieArt() {
            assertThat(ImapAbrufFehler.fehlerKurz(new IllegalStateException())).isEqualTo("IllegalStateException");
        }

        @Test
        void ungueltigeAdresseNurMitArt() {
            var fehler = new RuntimeException(new jakarta.mail.internet.AddressException(
                    "Illegal address in string ``max.mustermann@example''"));
            assertThat(ImapAbrufFehler.fehlerKurz(fehler)).isEqualTo("RuntimeException / AddressException");
        }

        @Test
        void erkenntVoruebergehendeStoerungenInDerUrsachenkette() {
            assertThat(ImapAbrufFehler.istVoruebergehend(new RuntimeException(
                    new java.sql.SQLTransientConnectionException("Verbindung weg")))).isTrue();
            assertThat(ImapAbrufFehler.istVoruebergehend(
                    new org.springframework.dao.QueryTimeoutException("zu langsam"))).isTrue();
            assertThat(ImapAbrufFehler.istVoruebergehend(
                    new org.springframework.dao.DataIntegrityViolationException("zu lang"))).isFalse();
        }

        @Test
        void kuerztSehrLangeMeldungen() {
            String text = ImapAbrufFehler.fehlerKurz(new IllegalStateException("x".repeat(500)));
            assertThat(text).hasSize("IllegalStateException: ".length() + 201).endsWith("…");
        }
    }
}
