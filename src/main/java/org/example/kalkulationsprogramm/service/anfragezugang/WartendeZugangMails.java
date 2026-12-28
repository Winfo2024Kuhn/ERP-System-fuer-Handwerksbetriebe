package org.example.kalkulationsprogramm.service.anfragezugang;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.AnfrageZugangMail;
import org.example.kalkulationsprogramm.repository.AnfrageZugangMailRepository;
import org.example.kalkulationsprogramm.service.mail.AnfrageMailVersand;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Merkt sich Mails, die erst einige Minuten nach der Freigabe rausgehen, über einen Neustart hinweg. Jeder Schritt
 * ist eine eigene kurze Transaktion; verschickt wird außerhalb davon ({@link ZugangMailZeitgeber}). Aufrufer halten
 * die Adresse über {@link ZugangVorgaenge} fest, deshalb ändert nie jemand gleichzeitig denselben Eintrag.
 */
@Service
@RequiredArgsConstructor
class WartendeZugangMails {

    static final int MAX_VERSUCHE = 3;
    private static final Duration ABSTAND = Duration.ofMinutes(5);
    /** Stand das Programm länger still, passt der Text nicht mehr: Notiz statt verspäteter Mail. */
    private static final Duration VERFALL = Duration.ofDays(1);

    private final AnfrageZugangMailRepository repository;
    private final Clock clock;

    /** @param sendbar {@code false}: zu alt oder schon zu oft versucht, nur noch aufgeben */
    record Versuch(AnfrageZugangMail mail, boolean sendbar) {

        boolean istLetzter() {
            return !sendbar || mail.getVersuche() >= MAX_VERSUCHE;
        }
    }

    /** Ersetzt eine Mail, die für diese Anfrage und Adresse schon wartet. Neue Zeile: Eine ID steht für genau eine Mail. */
    @Transactional
    public void merke(Long anfrageId, Long mitarbeiterId, AnfrageMailVersand.Mail mail, Duration verzoegerung) {
        repository.loesche(anfrageId, mail.empfaenger());
        AnfrageZugangMail eintrag = new AnfrageZugangMail();
        eintrag.setAnfrageId(anfrageId);
        eintrag.setMitarbeiterId(mitarbeiterId);
        eintrag.setEmail(mail.empfaenger());
        eintrag.setBetreff(mail.betreff());
        eintrag.setHtml(mail.html());
        eintrag.setNaechsterVersuch(clock.instant().plus(verzoegerung));
        repository.save(eintrag);
    }

    /** Wann die wartenden Mails einer Anfrage rausgehen, je kleingeschriebener Adresse. */
    @Transactional(readOnly = true)
    public Map<String, Instant> geplant(Long anfrageId) {
        Map<String, Instant> geplant = new HashMap<>();
        repository.findByAnfrageId(anfrageId)
                .forEach(mail -> geplant.put(ZugangStand.schluessel(mail.getEmail()), mail.getNaechsterVersuch()));
        return geplant;
    }

    @Transactional
    public void loesche(Long anfrageId, String adresse) {
        repository.loesche(anfrageId, adresse);
    }

    /** Nach dem Entziehen darf nichts mehr rausgehen, auch nicht aus einer anderen Anfrage. */
    @Transactional
    public void loescheAlleAn(String adresse) {
        repository.loescheAlleAn(adresse);
    }

    @Transactional
    public void loesche(AnfrageZugangMail mail) {
        repository.deleteById(mail.getId());
    }

    @Transactional(readOnly = true)
    public List<AnfrageZugangMail> faellige() {
        return repository.findTop20ByNaechsterVersuchLessThanEqualOrderByNaechsterVersuchAscIdAsc(clock.instant());
    }

    /**
     * Zählt den Versuch und merkt den nächsten vor, bevor verschickt wird: Bricht das Programm mittendrin ab, folgt
     * höchstens nach dem Abstand ein weiterer Versuch. Leer, wenn die Mail inzwischen weg oder verschoben ist.
     */
    @Transactional
    public Optional<Versuch> beginneVersuch(Long id) {
        Instant jetzt = clock.instant();
        return repository.findById(id).filter(mail -> !mail.getNaechsterVersuch().isAfter(jetzt)).map(mail -> {
            boolean sendbar = mail.getVersuche() < MAX_VERSUCHE
                    && mail.getNaechsterVersuch().isAfter(jetzt.minus(VERFALL));
            mail.setVersuche(mail.getVersuche() + 1);
            mail.setNaechsterVersuch(jetzt.plus(ABSTAND));
            return new Versuch(mail, sendbar);
        });
    }
}
