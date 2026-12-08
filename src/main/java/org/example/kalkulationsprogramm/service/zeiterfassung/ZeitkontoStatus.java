package org.example.kalkulationsprogramm.service.zeiterfassung;

import java.util.Map;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ZeitkontoVersion;

/**
 * Zustand des Arbeitszeitkontos für die Handy-App: ob die Zeiterfassung an ist, ob ein Konto geführt wird
 * (Geschäftsführung nicht) und ob für heute eine Arbeitszeit hinterlegt ist – samt Hinweistext. Gleiche Felder
 * im Saldo ({@link ZeiterfassungSaldoService}) und im Buchungszeitfenster ({@link Buchungszeitfenster}).
 */
final class ZeitkontoStatus {

    private ZeitkontoStatus() {
    }

    /** Legt {@code fuehrtZeitkonto}, {@code istGeschaeftsfuehrer}, {@code kontenGefuehrt}, {@code eingerichtet} und {@code hinweis} ab. */
    static void fuegeHinzu(Map<String, Object> result, Mitarbeiter mitarbeiter, Optional<ZeitkontoVersion> version) {
        boolean fuehrtZeitkonto = Boolean.TRUE.equals(mitarbeiter.getFuehrtZeitkonto());
        boolean istGf = Boolean.TRUE.equals(mitarbeiter.getIstGeschaeftsfuehrer());
        result.put("fuehrtZeitkonto", fuehrtZeitkonto);
        result.put("istGeschaeftsfuehrer", istGf);
        result.put("kontenGefuehrt", !istGf);
        result.put("eingerichtet", version.isPresent() || istGf);
        result.put("hinweis", !fuehrtZeitkonto ? "Die Zeiterfassung ist ausgeschaltet."
                : istGf ? "Als Geschäftsführung erfassen Sie Projektzeiten ohne Arbeitszeitkonto."
                : version.isEmpty() ? "Noch keine Arbeitszeit hinterlegt." : null);
    }
}
