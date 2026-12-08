package org.example.kalkulationsprogramm.dto.Mitarbeiter;

/**
 * Anmelde-Code der Handy-App für das Büro ({@code GET/POST /api/mitarbeiter/{id}/anmelde-code}).
 *
 * @param vorhanden {@code true}, wenn der Mitarbeiter einen gültigen Code hat
 * @param anzeigbar {@code true}, wenn das Programm den Code wieder anzeigen kann (verschlüsselt gespeichert
 *                  und mit dem eingerichteten Schlüssel lesbar)
 * @param code      der Code, nur wenn anzeigbar – oder einmalig direkt nach dem Erzeugen ohne Schlüssel
 */
public record AnmeldeCodeDto(boolean vorhanden, boolean anzeigbar, String code) {

    public static AnmeldeCodeDto keiner() {
        return new AnmeldeCodeDto(false, false, null);
    }

    public static AnmeldeCodeDto nichtAnzeigbar() {
        return new AnmeldeCodeDto(true, false, null);
    }

    /** Ohne Code: {@code toString()} landet sonst etwa über DEBUG-Logs von Spring MVC im Log. */
    @Override
    public String toString() {
        return "AnmeldeCodeDto[vorhanden=" + vorhanden + ", anzeigbar=" + anzeigbar + ", code="
                + (code == null ? "null" : "***") + "]";
    }
}
