package org.example.kalkulationsprogramm.repository;

import java.util.List;

/**
 * Teil von {@link MitarbeiterRepository} mit eigenem SQL für die Altspalte {@code mitarbeiter.login_token}
 * (Klartext-Anmelde-Codes vor Migration V461). Hibernate kennt die Spalte nicht mehr; nur die Umstellung
 * ({@code service/anmeldecode/AnmeldeCodeUmstellung}) nutzt diese Methoden. Fehlt die Spalte, werfen sie
 * {@link org.springframework.dao.InvalidDataAccessResourceUsageException}.
 */
public interface MitarbeiterRepositoryErweiterung {

    /** Ein alter Klartext-Code (nie loggen). */
    record AlterAnmeldeCode(long id, String code) {
        @Override
        public String toString() {
            return "AlterAnmeldeCode[id=" + id + "]";
        }
    }

    /** Nächster Block alter Codes von Menschen (keine System-Mitarbeiter), nach ID aufsteigend. */
    List<AlterAnmeldeCode> alteAnmeldeCodes(long nachId, int anzahl);

    /**
     * Löscht alte Codes ohne Hash, die bei jemand anderem in anderer Groß-/Kleinschreibung noch einmal stehen –
     * in einem Zug, damit keiner der beiden den Hash bekommt (wie in Migration V461).
     *
     * @return Anzahl gelöschter Codes
     */
    int verwirfAlteCodesMitDoppelterSchreibweise();

    /**
     * Ergänzt einen fehlenden Hash, schreibt die verschlüsselte Fassung (nur, wenn noch keine da ist und der
     * gültige Hash zu diesem Code gehört; {@code null} = ohne Schlüssel) und löscht den Klartext.
     */
    void stelleAltenAnmeldeCodeUm(long id, String hash, String verschluesselt);

    /** Löscht nur den Klartext. */
    void loescheAltenAnmeldeCode(long id);
}
