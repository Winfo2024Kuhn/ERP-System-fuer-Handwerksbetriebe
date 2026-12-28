package org.example.kalkulationsprogramm.service.anfragezugang;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageNotiz;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageZugangDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.AnfrageNotizRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.service.mail.AnfrageMailVersand;
import org.example.kalkulationsprogramm.util.Briefanrede;
import org.example.kalkulationsprogramm.util.DruckTextBegrenzung;
import org.example.kalkulationsprogramm.util.EmailAdressen;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Zugang für die E-Mail-Adressen einer Anfrage freigeben, verlängern und entziehen. Der Stand kommt immer vom
 * Freigabe-Dienst, im ERP bleiben nur Notiz und Mail. Bewusst ohne {@code @Transactional}: Während der Dienst oder
 * der Mailserver antwortet, wird keine Datenbankverbindung gehalten.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnfrageZugangService {

    static final String FEHLGESCHLAGEN =
            "Die Freigabe hat gerade nicht geklappt. Bitte in ein paar Minuten noch einmal versuchen.";
    private static final String ENTZIEHEN_FEHLGESCHLAGEN =
            "Das Entziehen hat gerade nicht geklappt, der Zugang kann noch frei sein. Bitte in ein paar Minuten noch einmal versuchen.";
    private static final String LAEUFT_SCHON =
            "Für diese Adresse läuft gerade schon eine Änderung. Bitte gleich noch einmal versuchen.";
    private static final String STAND_FEHLT =
            "Der aktuelle Stand lässt sich gerade nicht abrufen. Bitte in ein paar Minuten noch einmal versuchen.";
    private static final String NICHT_EINGERICHTET = "Für diese Anfrage lässt sich kein Zugang freigeben.";
    private static final String FREMDE_ADRESSE = "Diese E-Mail-Adresse steht nicht in der Anfrage.";
    private static final String UNGUELTIGE_ADRESSE =
            "Diese E-Mail-Adresse ist ungültig. Bitte zuerst in der Anfrage korrigieren.";

    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    /** Je Schritt beim Mailserver, siehe {@link AnfrageMailVersand.Mail}. */
    private static final Duration MAIL_ZEITLIMIT = Duration.ofSeconds(20);
    private static final int MAX_NAME = 200;

    private final AnfrageRepository anfrageRepository;
    private final AnfrageZugangEinstellungen einstellungen;
    private final ZugangDienstClient dienst;
    private final AnfrageMailVersand mailVersand;
    private final AnfrageNotizRepository notizRepository;
    private final LaufendeVorgaenge<AnfrageZugangDto> laufende = new LaufendeVorgaenge<>(AnfrageZugangService::laeuftSchon);

    public AnfrageZugangDto stand(Long anfrageId) {
        Anfrage anfrage = lade(anfrageId);
        if (!einstellungen.giltFuer(anfrage)) {
            return AnfrageZugangDto.unsichtbar();
        }
        try {
            return antwort(anfrage, standVomDienst(anfrage), null);
        } catch (ZugangDienstException e) {
            return antwort(anfrage, null, null);
        }
    }

    /** Freigeben; ist die Adresse schon frei, ist es eine Verlängerung. */
    public AnfrageZugangDto freigeben(Long anfrageId, String email, Mitarbeiter verfasser) {
        Anfrage anfrage = ladeFreigebbare(anfrageId);
        String adresse = adresseAus(anfrage, email);
        return laufende.einmal(ZugangStand.schluessel(adresse), "freigeben|" + anfrageId,
                () -> freigeben(anfrage, adresse, verfasser));
    }

    public AnfrageZugangDto entziehen(Long anfrageId, String email, Mitarbeiter verfasser) {
        Anfrage anfrage = ladeFreigebbare(anfrageId);
        String adresse = adresseAus(anfrage, email);
        return laufende.einmal(ZugangStand.schluessel(adresse), "entziehen|" + anfrageId,
                () -> entziehen(anfrage, adresse, verfasser));
    }

    private AnfrageZugangDto freigeben(Anfrage anfrage, String adresse, Mitarbeiter verfasser) {
        ZugangStand vorher;
        ZugangFreigabe freigabe;
        try {
            vorher = standVomDienst(anfrage);
            freigabe = dienst.freigeben(adresse, name(anfrage.getKunde()));
        } catch (ZugangDienstException e) {
            throw fehlgeschlagen(FEHLGESCHLAGEN);
        }
        String vorgang = vorher.gueltigBis(adresse) == null ? "freigegeben" : "verlängert";
        notiere(anfrage, verfasser, einstellungen.bezeichnung() + " " + vorgang + " für " + adresse
                + " bis " + freigabe.gueltigBis().format(DATUM) + ".");
        // Erst nach der Notiz: Ein hängendes Postfach soll sie nicht aufhalten.
        Boolean mailVerschickt = freigabe.mail() == null ? null : verschicke(anfrage, adresse, freigabe.mail());
        return antwort(anfrage, vorher.mit(adresse, freigabe.gueltigBis()), mailVerschickt);
    }

    /** Klappt auch, wenn nur der Stand gerade fehlt: Das Entziehen soll nicht daran hängen. */
    private AnfrageZugangDto entziehen(Anfrage anfrage, String adresse, Mitarbeiter verfasser) {
        ZugangStand vorher = null;
        try {
            vorher = standVomDienst(anfrage);
        } catch (ZugangDienstException e) {
            // Grund steht schon im Log; die Antwort meldet die Störung.
        }
        try {
            dienst.entziehen(adresse);
        } catch (ZugangDienstException e) {
            throw fehlgeschlagen(ENTZIEHEN_FEHLGESCHLAGEN);
        }
        if (vorher == null || vorher.gueltigBis(adresse) != null) {
            notiere(anfrage, verfasser, einstellungen.bezeichnung() + " entzogen für " + adresse + ".");
        }
        return antwort(anfrage, vorher == null ? null : vorher.mit(adresse, null), null);
    }

    // --- Prüfungen ---

    private Anfrage lade(Long anfrageId) {
        return anfrageRepository.findById(anfrageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Anfrage nicht gefunden."));
    }

    private Anfrage ladeFreigebbare(Long anfrageId) {
        Anfrage anfrage = lade(anfrageId);
        if (!einstellungen.giltFuer(anfrage)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, NICHT_EINGERICHTET);
        }
        return anfrage;
    }

    /** Die Adresse in der Schreibweise der Anfrage; nie der Wert aus dem Browser. */
    private static String adresseAus(Anfrage anfrage, String email) {
        String gesucht = email == null ? "" : email.strip();
        String adresse = adressen(anfrage).stream().filter(gesucht::equalsIgnoreCase).findFirst()
                .orElseThrow(() -> new UngueltigeEingabeException(FREMDE_ADRESSE));
        if (!istGueltig(adresse)) {
            throw new UngueltigeEingabeException(UNGUELTIGE_ADRESSE);
        }
        return adresse;
    }

    /** Adressen der Anfrage in ihrer Reihenfolge, ohne leere und doppelte. */
    private static List<String> adressen(Anfrage anfrage) {
        List<String> adressen = new ArrayList<>();
        if (anfrage.getKundenEmails() != null) {
            for (String roh : anfrage.getKundenEmails()) {
                String adresse = roh == null ? "" : roh.strip();
                if (!adresse.isEmpty() && adressen.stream().noneMatch(adresse::equalsIgnoreCase)) {
                    adressen.add(adresse);
                }
            }
        }
        return adressen;
    }

    private static boolean istGueltig(String adresse) {
        return adresse.equals(EmailAdressen.ersteAdresse(adresse));
    }

    // --- Schritte ---

    private ZugangStand standVomDienst(Anfrage anfrage) {
        List<String> gueltige = adressen(anfrage).stream().filter(AnfrageZugangService::istGueltig).toList();
        return gueltige.isEmpty() ? new ZugangStand(Map.of()) : dienst.stand(gueltige);
    }

    private boolean verschicke(Anfrage anfrage, String adresse, ZugangFreigabe.Mail text) {
        return ZugangMailText.bereinigt(adresse, text)
                .map(mail -> mailVersand.versende(anfrage, mail.mitZeitlimit(MAIL_ZEITLIMIT)))
                .orElseGet(() -> {
                    log.warn("Anfrage {}: Der Freigabe-Dienst lieferte keine brauchbare Mail.", anfrage.getId());
                    return false;
                });
    }

    /** Der Dienst hat schon geschaltet: Eine Notiz, die sich nicht speichern lässt, macht daraus keinen Fehler. */
    private void notiere(Anfrage anfrage, Mitarbeiter verfasser, String text) {
        AnfrageNotiz notiz = new AnfrageNotiz();
        notiz.setAnfrage(anfrage);
        notiz.setMitarbeiter(verfasser);
        notiz.setNotiz(text);
        // Die Handy-App bekommt auch sonst keine E-Mail-Adressen der Anfrage.
        notiz.setMobileSichtbar(false);
        try {
            notizRepository.save(notiz);
        } catch (RuntimeException e) {
            log.error("Anfrage {}: Notiz zur Freigabe nicht gespeichert ({})", anfrage.getId(),
                    e.getClass().getSimpleName());
        }
    }

    /** Ansprechpartner, sonst Kundenname, für die Anrede in der Mail des Dienstes. */
    private static String name(Kunde kunde) {
        String name = kunde == null ? null
                : DruckTextBegrenzung.begrenze(Briefanrede.angesprochener(kunde.getAnsprechspartner(), kunde.getName()), MAX_NAME);
        return name == null ? "" : name;
    }

    /** @param stand {@code null}, wenn der Dienst ihn gerade nicht liefert */
    private AnfrageZugangDto antwort(Anfrage anfrage, ZugangStand stand, Boolean mailVerschickt) {
        List<AnfrageZugangDto.Zugang> zugaenge = adressen(anfrage).stream().map(email -> {
            LocalDate bis = stand == null ? null : stand.gueltigBis(email);
            return new AnfrageZugangDto.Zugang(email, bis != null, bis);
        }).toList();
        return new AnfrageZugangDto(true, einstellungen.bezeichnung(), stand == null ? STAND_FEHLT : null, zugaenge,
                mailVerschickt);
    }

    private static ResponseStatusException laeuftSchon() {
        return new ResponseStatusException(HttpStatus.CONFLICT, LAEUFT_SCHON);
    }

    private static ResponseStatusException fehlgeschlagen(String meldung) {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, meldung);
    }
}
