package org.example.kalkulationsprogramm.dto.Email;

import java.util.List;

/** Höchstens drei Vorschläge; leer, wenn keiner brauchbar war. */
public record EmailKiAntwortenResponse(List<Vorschlag> vorschlaege) {

    /**
     * @param titel kurz, höchstens 40 Zeichen, z. B. „Zusagen“
     * @param body  bereinigtes HTML mit Anrede, ohne Grußformel
     */
    public record Vorschlag(String titel, String body) {
    }
}
