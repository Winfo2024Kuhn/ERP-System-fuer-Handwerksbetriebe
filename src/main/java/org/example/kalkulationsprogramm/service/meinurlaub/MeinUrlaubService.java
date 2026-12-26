package org.example.kalkulationsprogramm.service.meinurlaub;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.config.TelefonKonfiguration;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.meinurlaub.MeinAntragDto;
import org.example.kalkulationsprogramm.dto.meinurlaub.MeinAntragSpeichern;
import org.example.kalkulationsprogramm.dto.meinurlaub.MeinUrlaubskontoDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.UrlaubsantragRepository;
import org.example.kalkulationsprogramm.service.AngemeldetesProfil;
import org.example.kalkulationsprogramm.service.UrlaubsantragService;
import org.example.kalkulationsprogramm.service.UrlaubsrueckzugService;
import org.example.kalkulationsprogramm.service.abwesenheit.AbwesenheitVorschlag;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import lombok.RequiredArgsConstructor;

/**
 * „Meine Anträge“: eigenes Urlaubskonto und eigene Anträge. Der Mitarbeiter kommt ausschließlich aus der Anmeldung: am PC
 * aus dem Profil, in der Handy-App ({@link MobilePrincipal}, nur Liste und Zurückziehen) aus dem geprüften Zugang. Gerechnet und gespeichert wird im {@link UrlaubsantragService}, also genau wie in der Handy-App.
 */
@Service
@RequiredArgsConstructor
public class MeinUrlaubService {

    private static final Set<Urlaubsantrag.Typ> WAEHLBAR = Set.of(Urlaubsantrag.Typ.URLAUB, Urlaubsantrag.Typ.ZEITAUSGLEICH,
            Urlaubsantrag.Typ.FORTBILDUNG, Urlaubsantrag.Typ.KRANKHEIT);
    private static final int MAX_BEMERKUNG = 2000;
    private static final int FRUEHESTES_JAHR = 2000;
    private static final int SPAETESTES_JAHR = 2100;

    private final AngemeldetesProfil angemeldet;
    private final UrlaubsantragRepository antraege;
    private final UrlaubsantragService urlaubsantraege;
    private final UrlaubsrueckzugService rueckzuege;
    private final AbwesenheitVorschlag vorschlag;
    private final Clock clock;

    @Transactional(readOnly = true)
    public MeinUrlaubskontoDto konto(Integer jahr, Authentication authentication) {
        int gewaehlt = jahr == null ? LocalDate.now(clock.withZone(TelefonKonfiguration.ZEITZONE)).getYear() : jahr;
        if (gewaehlt < FRUEHESTES_JAHR || gewaehlt > SPAETESTES_JAHR) {
            throw new UngueltigeEingabeException("Bitte wähl ein Jahr zwischen 2000 und 2100.");
        }
        Mitarbeiter mitarbeiter = angemeldet.laden(authentication).getMitarbeiter();
        return mitarbeiter == null ? MeinUrlaubskontoDto.ohneMitarbeiter(gewaehlt)
                : MeinUrlaubskontoDto.von(gewaehlt, urlaubsantraege.getUrlaubskonto(mitarbeiter.getId(), gewaehlt));
    }

    @Transactional(readOnly = true)
    public Seite<MeinAntragDto> antraege(Urlaubsantrag.Status status, int seite, int groesse, Authentication authentication) {
        Ich ich = ich(authentication);
        Page<Urlaubsantrag> gefunden = antraege.findEigene(ich.mitarbeiterId(), status, SeitenAnfrage.von(seite, groesse,
                SeitenAnfrage.MAX_GROESSE, Sort.by(Sort.Order.desc("vonDatum"), Sort.Order.desc("id"))));
        Set<Long> vorgeschlagen = vorgeschlagen(ich, gefunden.getContent());
        return Seite.aus(gefunden, a -> MeinAntragDto.von(a, vorgeschlagen.contains(a.getId())));
    }

    @Transactional(readOnly = true)
    public UrlaubsantragService.UrlaubsVorschau vorschau(LocalDate von, LocalDate bis, Authentication authentication) {
        Long mitarbeiterId = ich(authentication).mitarbeiterId();
        return mitKlartext(() -> urlaubsantraege.vorschau(mitarbeiterId, von, bis));
    }

    @Transactional
    public MeinAntragDto stellen(MeinAntragSpeichern eingabe, Authentication authentication) {
        Ich ich = ich(authentication);
        if (eingabe == null || eingabe.typ() == null || !WAEHLBAR.contains(eingabe.typ())) {
            throw new UngueltigeEingabeException("Bitte wähl aus, was du beantragen willst.");
        }
        String bemerkung = StringUtils.hasText(eingabe.bemerkung()) ? eingabe.bemerkung().strip() : null;
        if (bemerkung != null && bemerkung.length() > MAX_BEMERKUNG) {
            throw new UngueltigeEingabeException("Die Bemerkung ist zu lang (höchstens " + MAX_BEMERKUNG + " Zeichen).");
        }
        return dto(ich, mitKlartext(() -> urlaubsantraege.createAntrag(ich.mitarbeiterId(), eingabe.von(), eingabe.bis(),
                bemerkung, eingabe.typ())));
    }

    @Transactional
    public MeinAntragDto zurueckziehen(Long id, Authentication authentication) {
        Ich ich = ich(authentication);
        return dto(ich, mitKlartext(() -> rueckzuege.zurueckziehen(id, ich.mitarbeiterId())));
    }

    private MeinAntragDto dto(Ich ich, Urlaubsantrag antrag) {
        return MeinAntragDto.von(antrag, vorgeschlagen(ich, List.of(antrag)).contains(antrag.getId()));
    }

    private Set<Long> vorgeschlagen(Ich ich, List<Urlaubsantrag> eigene) {
        return ich.profil() == null ? Set.of() : vorschlag.antragIds(ich.profil(), eigene);
    }

    /** @param profil {@code null} in der Handy-App: Dort gibt es kein Postfach, also auch keinen Vorschlag dafür */
    private record Ich(Long mitarbeiterId, FrontendUserProfile profil) {
    }

    private Ich ich(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof MobilePrincipal handy) {
            return new Ich(handy.mitarbeiterId(), null);
        }
        FrontendUserProfile ich = angemeldet.laden(authentication);
        if (ich.getMitarbeiter() == null) {
            throw new UngueltigeEingabeException(
                    "Dir ist noch kein Mitarbeiter zugeordnet. Das macht ein Admin in der Benutzerverwaltung.");
        }
        return new Ich(ich.getMitarbeiter().getId(), ich);
    }

    /** Verletzte Fachregeln meldet der Dienst als IllegalStateException mit fertigem Satz; daraus wird 400. */
    private static <T> T mitKlartext(Supplier<T> aufruf) {
        try {
            return aufruf.get();
        } catch (IllegalStateException e) {
            throw new UngueltigeEingabeException(e.getMessage());
        }
    }
}
