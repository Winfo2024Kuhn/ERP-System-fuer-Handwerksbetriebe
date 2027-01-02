package org.example.kalkulationsprogramm.service.dokumentanalyse;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

import org.example.kalkulationsprogramm.service.LieferantDokumentPositionLeser;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionLeser.KiAntwort;
import org.example.kalkulationsprogramm.service.ki.KiAnbieterFehler;
import org.example.kalkulationsprogramm.service.ki.KiAnfrage;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.ki.KiErgebnis;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.example.kalkulationsprogramm.service.ki.KiModellStufe;
import org.example.kalkulationsprogramm.service.ki.KiNichtVerfuegbar;
import org.example.kalkulationsprogramm.service.ki.KiTeil;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Der einzige Weg, auf dem Belege an die KI gehen. Die Aufrufe laufen nacheinander (eine Sperre für die
 * ganze Anwendung) mit Mindestabstand; vorübergehende Fehler werden beim Auslesen wiederholt.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DokumentKiAufruf {

    private final KiDienst kiDienst;

    // Synchronized lock to ensure sequential API calls (prevents rate limiting &
    // race conditions)
    private static final ReentrantLock API_LOCK = new ReentrantLock(true); // fair lock

    // Minimum delay between API calls (ms) to prevent rate limiting
    private static final long API_CALL_DELAY_MS = 500;
    private static volatile long lastApiCallTime = 0;

    // Retry configuration for transient failures
    private static final int MAX_RETRIES = 3;
    private static final long INITIAL_RETRY_DELAY_MS = 2000; // 2 seconds, doubles each retry

    /** Ausgabelimit je KI-Aufruf; Gemini-Flash-Modelle erlauben bis 65.536. */
    @Value("${ai.gemini.dokument-analyse.max-output-tokens:65536}")
    private int maxOutputTokens = 65536;

    public String rufKiMitPrompt(byte[] bytes, String mimeType, String customPrompt) {
        return rufKiMitPrompt(bytes, mimeType, customPrompt, false);
    }

    public String rufKiMitPrompt(byte[] bytes, String mimeType, String customPrompt, boolean useProModel) {
        // Ohne eingerichtete KI verlässt das Dokument den Betrieb gar nicht erst.
        if (!kiDienst.verfuegbar(KiFunktion.DOKUMENT_ANALYSE)) {
            log.debug("[KI] Keine KI für Dokumente eingerichtet – Multi-Doc-Aufruf übersprungen");
            return null;
        }
        API_LOCK.lock();
        try {
            warteMindestabstand();
            log.debug("[KI] Starte Multi-Doc-Aufruf (Lock erworben)");

            KiAnfrage anfrage = KiAnfrage.mitAnweisung("")
                    .nutzer(KiTeil.datei(bytes, mimeType), KiTeil.text(customPrompt))
                    .zeitlimit(Duration.ofSeconds(120))
                    .bauen();
            KiModellStufe stufe = useProModel ? KiModellStufe.GRUENDLICH : KiModellStufe.STANDARD;
            String text;
            try {
                text = kiDienst.sende(KiFunktion.DOKUMENT_ANALYSE, stufe, anfrage).text();
            } finally {
                lastApiCallTime = System.currentTimeMillis();
            }

            // JSON aus Markdown extrahieren falls vorhanden
            if (text.contains("```json")) {
                int start = text.indexOf("```json") + 7;
                int end = text.indexOf("```", start);
                if (end > start) {
                    text = text.substring(start, end).trim();
                }
            } else if (text.contains("```")) {
                int start = text.indexOf("```") + 3;
                int end = text.indexOf("```", start);
                if (end > start) {
                    text = text.substring(start, end).trim();
                }
            }

            log.debug("[KI] Multi-Doc-Aufruf erfolgreich");
            return text.trim();

        } catch (Exception e) {
            log.error("KI-Multi-Doc-Aufruf fehlgeschlagen: {}", e.getClass().getSimpleName());
            return null;
        } finally {
            API_LOCK.unlock();
        }
    }

    /** Mindestabstand zwischen zwei KI-Aufrufen, damit der Anbieter nicht drosselt. Nur unter {@link #API_LOCK}. */
    private static void warteMindestabstand() {
        long elapsed = System.currentTimeMillis() - lastApiCallTime;
        if (elapsed < API_CALL_DELAY_MS && lastApiCallTime > 0) {
            try {
                Thread.sleep(API_CALL_DELAY_MS - elapsed);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
        }
    }

    String rufDokumentAnalyse(byte[] dokumentBytes, String mimeType, boolean useProModel,
            boolean skipArtikelPositionen) {
        KiAntwort antwort = rufDokumentAnalyseMitStatus(dokumentBytes, mimeType, useProModel, skipArtikelPositionen);
        return antwort != null ? antwort.text() : null;
    }

    KiAntwort rufDokumentAnalyseMitStatus(byte[] dokumentBytes, String mimeType, boolean useProModel,
            boolean skipArtikelPositionen) {
        // Bei skipArtikelPositionen: Kürzere Anfrage um Tokenlimit zu vermeiden
        String userText = skipArtikelPositionen
                ? "Analysiere dieses Dokument. WICHTIG: Gib artikelPositionen als leeres Array [] zurück um die Antwort kurz zu halten."
                : "Analysiere dieses Dokument.";
        return rufKi(dokumentBytes, mimeType, DokumentAnalysePrompts.SYSTEM_PROMPT_DOKUMENT_ANALYSE, userText,
                useProModel);
    }

    /**
     * Nur-Positionen-Aufruf für den {@link LieferantDokumentPositionLeser}: der
     * Prompt kommt als System-Anweisung, das Standardmodell liest.
     */
    KiAntwort rufNurPositionen(byte[] dokumentBytes, String mimeType, String prompt) {
        return rufKi(dokumentBytes, mimeType, prompt, "Lies alle Positionen dieses Dokuments aus.", false);
    }

    /**
     * Ein KI-Aufruf mit Dokument, System-Anweisung und Nutzertext über den
     * eingestellten Anbieter. Meldet über {@link KiAntwort#abgeschnitten()}, ob
     * die Antwort am Ausgabelimit endete.
     *
     * <p>Vorübergehende Fehler (Überlastung, Störung, Zeitlimit) werden bis zu
     * {@value #MAX_RETRIES}-mal mit wachsender Pause wiederholt; der letzte Versuch
     * nimmt die Stufe „Gründlich“.
     */
    private KiAntwort rufKi(byte[] dokumentBytes, String mimeType, String systemPrompt, String userText,
            boolean useProModel) {
        if (!kiDienst.verfuegbar(KiFunktion.DOKUMENT_ANALYSE)) {
            log.warn("[KI] Keine KI für das Auslesen von Dokumenten eingerichtet");
            return null;
        }
        API_LOCK.lock();
        try {
            warteMindestabstand();
            log.debug("[KI] Starte Dokumentanalyse (Lock erworben, Stufe: {})", useProModel ? "Gründlich" : "Standard");

            // maxOutputTokens wichtig für PDFs mit vielen Artikeln:
            // Lange Rechnungen haben hunderte Positionen – 16k reichten dafür nicht.
            KiAnfrage anfrage = KiAnfrage.mitAnweisung(systemPrompt)
                    .nutzer(KiTeil.datei(dokumentBytes, mimeType), KiTeil.text(userText))
                    .temperatur(0.0)
                    .json()
                    .maxAusgabe(maxOutputTokens)
                    .zeitlimit(Duration.ofSeconds(180))
                    .bauen();

            RuntimeException letzterFehler = null;
            for (int attempt = 0; attempt < MAX_RETRIES; attempt++) {
                // Beim letzten Versuch auf die gründliche Stufe wechseln
                boolean gruendlich = useProModel || attempt == MAX_RETRIES - 1;
                KiModellStufe stufe = gruendlich ? KiModellStufe.GRUENDLICH : KiModellStufe.STANDARD;
                if (gruendlich && !useProModel) {
                    log.info("[KI] Letzter Versuch - wechsle auf die Stufe Gründlich");
                }
                try {
                    KiErgebnis ergebnis = kiDienst.sende(KiFunktion.DOKUMENT_ANALYSE, stufe, anfrage);
                    lastApiCallTime = System.currentTimeMillis();
                    if (ergebnis.abgeschnitten()) {
                        log.warn("[KI] Antwort am Ausgabelimit ({} Tokens) abgeschnitten ({} / {})",
                                maxOutputTokens, ergebnis.anbieter(), ergebnis.modell());
                    }
                    // Nur Länge und Modell loggen: die Antwort enthält Geschäftsdaten (DSGVO).
                    log.info("[KI] Dokumentanalyse erfolgreich (Versuch {}, {} / {}, {} Zeichen)",
                            attempt + 1, ergebnis.anbieter(), ergebnis.modell(), ergebnis.text().length());
                    return new KiAntwort(ergebnis.text(), ergebnis.abgeschnitten());
                } catch (KiNichtVerfuegbar e) {
                    log.warn("[KI] {}", e.getMessage());
                    return null;
                } catch (KiAnbieterFehler e) {
                    lastApiCallTime = System.currentTimeMillis();
                    letzterFehler = e;
                    if (!e.voruebergehend()) {
                        log.error("[KI] Fehler ohne erneuten Versuch: {}", e.getMessage());
                        return null;
                    }
                    long delay = INITIAL_RETRY_DELAY_MS * (1L << attempt); // Exponential backoff
                    log.warn("[KI] Versuch {}/{} gescheitert ({}) - neuer Versuch in {}ms",
                            attempt + 1, MAX_RETRIES, e.getMessage(), delay);
                    if (!schlafe(delay)) {
                        break;
                    }
                } catch (RuntimeException e) {
                    lastApiCallTime = System.currentTimeMillis();
                    letzterFehler = e;
                    // Nur die Fehlerart: Meldungen können die Antwort zitieren (Rechnungsdaten).
                    log.error("[KI] Exception bei Versuch {}/{}: {}", attempt + 1, MAX_RETRIES,
                            e.getClass().getSimpleName());
                    break; // Unbekannte Fehler nicht wiederholen
                }
            }

            log.error("[KI] Alle Versuche fehlgeschlagen. Letzter Fehler: {}",
                    letzterFehler != null ? letzterFehler.getClass().getSimpleName() : "keiner");
            return null;
        } finally {
            API_LOCK.unlock();
        }
    }

    /** Wartet; false, wenn der Thread dabei unterbrochen wurde. */
    private static boolean schlafe(long millis) {
        try {
            Thread.sleep(millis);
            return true;
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** Ein Nachversuch mit „Gründlich“ lohnt nur, wenn dafür wirklich ein anderes Modell eingestellt ist. */
    boolean hatEigenesProModel() {
        Optional<String> gruendlich = kiDienst.modell(KiFunktion.DOKUMENT_ANALYSE, KiModellStufe.GRUENDLICH);
        return gruendlich.isPresent()
                && !gruendlich.equals(kiDienst.modell(KiFunktion.DOKUMENT_ANALYSE, KiModellStufe.STANDARD));
    }
}
