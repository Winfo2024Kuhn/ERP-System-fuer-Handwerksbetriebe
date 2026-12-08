package org.example.kalkulationsprogramm.service.zeiterfassung;

import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.ArbeitsgangRepository;
import org.example.kalkulationsprogramm.repository.ArbeitsgangStundensatzRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.MonatsSaldoService;
import org.example.kalkulationsprogramm.service.TagesSollService;
import org.example.kalkulationsprogramm.service.UrlaubskontoService;
import org.example.kalkulationsprogramm.service.UrlaubsverfallService;
import org.example.kalkulationsprogramm.service.ZeitbuchungAuditService;
import org.example.kalkulationsprogramm.service.ZeitbuchungUeberschneidungService;
import org.example.kalkulationsprogramm.service.ZeitkontoKorrekturService;
import org.example.kalkulationsprogramm.service.ZeitkontoService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;

/** Baut die echten Zeiterfassungs-Dienste mit den Attrappen eines Tests zusammen (wie Spring es tut). */
final class ZeiterfassungDienste {

    private ZeiterfassungDienste() {
    }

    static StempelService stempel(AnmeldeCodes anmeldeCodes, ProjektRepository projekte,
                                  ArbeitsgangRepository arbeitsgaenge, ArbeitsgangStundensatzRepository stundensaetze,
                                  ZeitbuchungRepository buchungen, ZeitbuchungAuditService audit,
                                  MonatsSaldoService monatsSaldo, ZeitbuchungUeberschneidungService ueberschneidung,
                                  ZeitkontoService zeitkonto) {
        HandyBuchungBeenden beenden = new HandyBuchungBeenden(buchungen, audit, monatsSaldo, ueberschneidung);
        PlatzFuerHandyBuchung platz = new PlatzFuerHandyBuchung(buchungen, beenden, ueberschneidung);
        HandyAnstechen anstechen = new HandyAnstechen(projekte, arbeitsgaenge, stundensaetze, buchungen, audit,
                monatsSaldo, ueberschneidung, platz);
        return new StempelService(anmeldeCodes, buchungen, zeitkonto, anstechen, new HandyFeierabend(buchungen, beenden));
    }

    static ZeiterfassungSaldoService saldo(AnmeldeCodes anmeldeCodes, MitarbeiterRepository mitarbeiter,
                                           AbwesenheitRepository abwesenheiten, ZeitbuchungRepository buchungen,
                                           ZeitkontoService zeitkonto, MonatsSaldoService monatsSaldo,
                                           UrlaubskontoService urlaubskonto, UrlaubsverfallService urlaubsverfall,
                                           TagesSollService tagesSoll, ZeitkontoKorrekturService korrekturen) {
        HandyGesamtsaldo gesamt = new HandyGesamtsaldo(buchungen, abwesenheiten, tagesSoll, korrekturen, monatsSaldo);
        return new ZeiterfassungSaldoService(anmeldeCodes, mitarbeiter, abwesenheiten, zeitkonto, monatsSaldo,
                urlaubskonto, urlaubsverfall, gesamt);
    }
}
