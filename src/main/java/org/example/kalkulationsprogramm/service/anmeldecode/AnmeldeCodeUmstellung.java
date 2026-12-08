package org.example.kalkulationsprogramm.service.anmeldecode;

import java.util.List;
import java.util.Locale;

import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepositoryErweiterung.AlterAnmeldeCode;
import org.example.kalkulationsprogramm.service.mail.MailSecretService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessResourceUsageException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.extern.slf4j.Slf4j;

/**
 * Einmal-Lauf beim Start (Stufe 2 der Umstellung aus Migration V461): Für jeden Menschen mit altem
 * Klartext-Code in {@code mitarbeiter.login_token} die verschlüsselte Fassung schreiben (und einen fehlenden
 * Hash ergänzen), danach den Klartext auf {@code NULL} setzen. Die Handys bleiben angemeldet, weil der Hash
 * schon aus der Migration stammt.
 *
 * <p>Ohne Schlüssel ({@code mail.credentials.encryption-key}) – oder wenn das Verschlüsseln scheitert – wird
 * der Klartext trotzdem gelöscht: Der Code gilt weiter, lässt sich im Büro aber nicht mehr anzeigen (nur
 * Warnung mit der Anzahl, nie ein Code im Log). Hat das Büro inzwischen schon einen neuen Code erzeugt, bleibt
 * dieser stehen. Codes, die sich nur in Groß-/Kleinschreibung unterscheiden, gelten beide nicht (wie in V461).
 *
 * <p>Idempotent (bearbeitet nur Zeilen mit Klartext), in Blöcken nach ID, eine Transaktion je Person. Gibt es
 * die Altspalte nicht (neue Datenbank ohne sie, Unit-Tests auf H2, später entfernt), ist nichts zu tun. Das SQL
 * steht im Repository-Fragment {@code MitarbeiterRepositoryErweiterung}. Abschaltbar mit
 * {@code anmeldecode.umstellung-beim-start=false}.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "anmeldecode.umstellung-beim-start", havingValue = "true", matchIfMissing = true)
public class AnmeldeCodeUmstellung {

    static final int BLOCK = 100;

    /** Was der Lauf getan hat (nur Anzahlen). */
    public record Ergebnis(int verschluesselt, int ohneSchluessel, int verworfen) {
    }

    private final MitarbeiterRepository repository;
    private final TransactionTemplate jePerson;
    private final MailSecretService verschluesselung;

    public AnmeldeCodeUmstellung(MitarbeiterRepository repository, PlatformTransactionManager transaktionen,
            MailSecretService verschluesselung) {
        this.repository = repository;
        this.jePerson = new TransactionTemplate(transaktionen);
        this.jePerson.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.verschluesselung = verschluesselung;
    }

    /** Läuft synchron beim Start, damit der Klartext so früh wie möglich verschwindet; stört den Start nie. */
    @EventListener(ApplicationReadyEvent.class)
    public void nachDemStart() {
        try {
            Ergebnis ergebnis = stelleUm();
            int gesamt = ergebnis.verschluesselt() + ergebnis.ohneSchluessel() + ergebnis.verworfen();
            if (gesamt > 0) {
                log.info("[AnmeldeCodes] Umstellung: {} verschlüsselt, {} ohne Schlüssel, {} ungültige gelöscht.",
                        ergebnis.verschluesselt(), ergebnis.ohneSchluessel(), ergebnis.verworfen());
            }
            if (ergebnis.ohneSchluessel() > 0) {
                log.warn("[AnmeldeCodes] Kein (funktionierender) Schlüssel mail.credentials.encryption-key: {} "
                        + "Anmelde-Codes gelten weiter, lassen sich im Büro aber nicht mehr anzeigen.",
                        ergebnis.ohneSchluessel());
            }
        } catch (RuntimeException e) {
            // Darf den Start nicht verhindern – beim nächsten Start neuer Versuch. Nur die Fehlerart loggen.
            log.error("[AnmeldeCodes] Umstellung fehlgeschlagen: {}", e.getClass().getSimpleName());
        }
    }

    public Ergebnis stelleUm() {
        int verworfen;
        try {
            verworfen = jePerson.execute(status -> repository.verwirfAlteCodesMitDoppelterSchreibweise());
        } catch (InvalidDataAccessResourceUsageException keineAltspalte) {
            return new Ergebnis(0, 0, 0);
        }
        int verschluesselt = 0;
        int ohneSchluessel = 0;
        List<AlterAnmeldeCode> block = repository.alteAnmeldeCodes(0, BLOCK);
        while (!block.isEmpty()) {
            for (AlterAnmeldeCode alt : block) {
                switch (stelleUm(alt)) {
                    case VERSCHLUESSELT -> verschluesselt++;
                    case OHNE_SCHLUESSEL -> ohneSchluessel++;
                    case VERWORFEN -> verworfen++;
                }
            }
            block = repository.alteAnmeldeCodes(block.getLast().id(), BLOCK);
        }
        return new Ergebnis(verschluesselt, ohneSchluessel, verworfen);
    }

    private enum Ausgang { VERSCHLUESSELT, OHNE_SCHLUESSEL, VERWORFEN }

    private Ausgang stelleUm(AlterAnmeldeCode alt) {
        String roh = alt.code() == null ? null : alt.code().trim();
        if (!AnmeldeCodeHash.istCodeFormat(roh)) {
            loescheKlartext(alt.id());
            return Ausgang.VERWORFEN;
        }
        String code = roh.toLowerCase(Locale.ROOT);
        String verschluesselt = verschluessele(code);
        try {
            jePerson.executeWithoutResult(status ->
                    repository.stelleAltenAnmeldeCodeUm(alt.id(), AnmeldeCodeHash.von(code), verschluesselt));
        } catch (DataIntegrityViolationException gleicherHash) {
            // Derselbe Code gehört schon jemand anderem: Klartext trotzdem weg, dieser Code gilt nicht.
            loescheKlartext(alt.id());
            return Ausgang.VERWORFEN;
        }
        return verschluesselt != null ? Ausgang.VERSCHLUESSELT : Ausgang.OHNE_SCHLUESSEL;
    }

    /** Verschlüsselte Fassung oder {@code null} (kein Schlüssel, oder Verschlüsseln scheitert – etwa JCE). */
    private String verschluessele(String code) {
        if (!verschluesselung.isConfigured()) {
            return null;
        }
        try {
            return verschluesselung.encrypt(code);
        } catch (RuntimeException kaputterSchluessel) {
            return null;
        }
    }

    private void loescheKlartext(long id) {
        jePerson.executeWithoutResult(status -> repository.loescheAltenAnmeldeCode(id));
    }
}
