package org.example.kalkulationsprogramm.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;

/**
 * Feste Einheit von Artikeln und Leistungs-Ordnern (Produktkategorien); Auswertungen wie
 * „Stunden je Meter“ rechnen damit. Leistungen selbst haben eine freie Einheit (Text, siehe
 * {@code util/LeistungEinheit}) und nutzen hier nur {@link #kurzform()} als Vorgabe.
 */
@Getter
@JsonFormat(shape = JsonFormat.Shape.OBJECT) // Wichtig für die API-Antwort
public enum Verrechnungseinheit {
    LAUFENDE_METER("Laufende Meter", "m"),
    QUADRATMETER("Quadratmeter", "m²"),
    KILOGRAMM("Kilogramm", "kg"),
    STUECK("Stück", "Stk");

    private final String anzeigename;
    /** Bewusst ohne Getter, damit die API-Antwort von Artikeln und Ordnern gleich bleibt. */
    @Getter(lombok.AccessLevel.NONE)
    private final String kurzform;

    Verrechnungseinheit(String anzeigename, String kurzform) {
        this.anzeigename = anzeigename;
        this.kurzform = kurzform;
    }

    /** Übliche Abkürzung („m“, „m²“, „kg“, „Stk“), wie sie in Dokumentpositionen steht. */
    public String kurzform() {
        return kurzform;
    }

    // Standard-Getter für den Enum-Namen (z.B. "LAUFENDE_METER")
    public String getName() {
        return this.name();
    }

    @JsonCreator
    public static Verrechnungseinheit fromValue(String value) {
        for (Verrechnungseinheit v : values()) {
            if (v.name().equalsIgnoreCase(value)) {
                return v;
            }
        }
        throw new IllegalArgumentException("Unbekannte Verrechnungseinheit: " + value);
    }
}
