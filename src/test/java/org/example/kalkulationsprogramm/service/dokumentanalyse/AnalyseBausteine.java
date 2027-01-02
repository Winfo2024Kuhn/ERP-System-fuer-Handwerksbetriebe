package org.example.kalkulationsprogramm.service.dokumentanalyse;

import org.example.kalkulationsprogramm.service.DokumentAnalyseService;
import org.example.kalkulationsprogramm.service.preisuebernahme.PreisUebernahmeAnmeldung;
import org.springframework.context.annotation.Import;

/** Alle Klassen des Auslesens als Spring-Beans, für Datenbanktests mit eigener {@code @Import}-Liste. */
@Import({ DokumentAnalyseService.class, DokumentVorschau.class, PositionenNachlese.class, BelegVerknuepfung.class,
        BelegPartnerAbgleich.class, DokumentKiAufruf.class, KiDokumentAnalyse.class, KiAntwortLeser.class,
        KiVorschauLeser.class, ERechnungDatenLeser.class, AnalyseDateiZugriff.class, PreisUebernahmeAnmeldung.class,
        AngabenSperre.class })
public class AnalyseBausteine {
}
