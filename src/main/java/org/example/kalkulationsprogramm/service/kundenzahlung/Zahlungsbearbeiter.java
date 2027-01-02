package org.example.kalkulationsprogramm.service.kundenzahlung;

import org.example.kalkulationsprogramm.domain.FrontendUserProfile;

/** Wer eine Zahlung erfasst, für das Protokoll; beides darf fehlen. */
public record Zahlungsbearbeiter(FrontendUserProfile profil, String ipAdresse) {
}
