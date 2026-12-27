package org.example.kalkulationsprogramm.event;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Event das ausgelöst wird, wenn E-Mail-Adressen einer Entität geändert werden.
 * Wird verwendet um rückwirkend E-Mails zuzuordnen.
 */
@Getter
@AllArgsConstructor
public class EmailAddressChangedEvent {

    /**
     * KUNDE, LIEFERANT und STEUERBERATER sind Kontakte: Ihre neuen Adressen holen automatischen Spam
     * zurück in den Posteingang ({@code KontaktSchutz}). Adressen von Ansprechpartnern werden als KUNDE bzw.
     * LIEFERANT (mit dessen ID) gemeldet – mit demselben Backfill wie die Adressen des Kontakts selbst.
     */
    public enum EntityType {
        KUNDE, LIEFERANT, ANFRAGE, PROJEKT, ANGEBOT, STEUERBERATER
    }

    /**
     * Typ der Entität, deren E-Mail-Adressen geändert wurden.
     */
    private final EntityType entityType;

    /**
     * ID der Entität.
     */
    private final Long entityId;

    /**
     * Neu hinzugefügte E-Mail-Adressen (für gezieltes Backfill).
     */
    private final List<String> newAddresses;

    /**
     * Alle aktuellen E-Mail-Adressen der Entität.
     */
    private final List<String> allAddresses;

    /**
     * True wenn die Entität gerade neu angelegt wurde.
     */
    private final boolean newEntity;

    /**
     * Factory-Methode für neu erstellte Entitäten.
     */
    public static EmailAddressChangedEvent forNewEntity(EntityType type, Long id, List<String> addresses) {
        return new EmailAddressChangedEvent(type, id, addresses, addresses, true);
    }

    /**
     * Factory-Methode für Adress-Änderungen an bestehenden Entitäten.
     */
    public static EmailAddressChangedEvent forAddressChange(EntityType type, Long id, 
            List<String> newAddresses, List<String> allAddresses) {
        return new EmailAddressChangedEvent(type, id, newAddresses, allAddresses, false);
    }

    /**
     * Neue Adresse eines Ansprechpartners, gemeldet für seinen Kunden bzw. Lieferanten. Leer, wenn sich
     * die Adresse nicht geändert hat (Groß-/Kleinschreibung zählt nicht) oder keine da ist.
     */
    public static Optional<EmailAddressChangedEvent> fuerAnsprechpartner(EntityType type, Long id, String alt, String neu) {
        List<String> adressen = hinzugekommen(alt == null ? List.of() : List.of(alt), neu == null ? List.of() : List.of(neu));
        return adressen.isEmpty() ? Optional.empty() : Optional.of(forAddressChange(type, id, adressen, adressen));
    }

    /**
     * Adressen aus {@code nachher}, die in {@code vorher} fehlen – getrimmt, klein geschrieben, ohne
     * leere und doppelte Einträge.
     */
    public static List<String> hinzugekommen(Collection<String> vorher, Collection<String> nachher) {
        Set<String> alt = normalisiert(vorher);
        return normalisiert(nachher).stream().filter(a -> !alt.contains(a)).toList();
    }

    /** Getrimmt, klein geschrieben, ohne leere und doppelte Einträge, Reihenfolge bleibt. */
    public static Set<String> normalisiert(Collection<String> adressen) {
        Set<String> ergebnis = new LinkedHashSet<>();
        if (adressen != null) {
            for (String a : adressen) {
                if (a != null && !a.isBlank()) {
                    ergebnis.add(a.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        return ergebnis;
    }
}
