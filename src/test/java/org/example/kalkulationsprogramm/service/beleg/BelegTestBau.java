package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.repository.BelegAnhangRepository;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.example.kalkulationsprogramm.repository.BelegPositionRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.example.kalkulationsprogramm.service.BelegVorschlagService;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

/** Baut die Bausteine rund um den Beleg für Tests ohne Datenbank: echte Regeln auf Attrappen der Repositories. */
public final class BelegTestBau {

    private BelegTestBau() {
    }

    public static ScanZahlstand zahlstand() {
        return new ScanZahlstand(JsonMapper.builderWithJackson2Defaults().build());
    }

    /** Was die Attrappe für einen Beleg liefert ({@code findByBelegId}), gilt auch für das gesammelte Laden. */
    public static BelegMapper mapper(LieferantDokumentRepository dokumente, SachkontoRepository sachkonten,
                                     BelegPositionRepository positionen, BelegVorschlagService vorschlaege) {
        lenient().when(dokumente.findByBelegIds(any())).thenAnswer(aufruf -> {
            List<LieferantDokument> gefunden = new ArrayList<>();
            for (Object id : (Collection<?>) aufruf.getArgument(0)) {
                dokumente.findByBelegId((Long) id).ifPresent(dokument -> {
                    if (dokument.getBeleg() == null) {
                        Beleg beleg = new Beleg();
                        beleg.setId((Long) id);
                        dokument.setBeleg(beleg);
                    }
                    gefunden.add(dokument);
                });
            }
            return gefunden;
        });
        BelegZusatzLader zusatz = new BelegZusatzLader(new BelegDokumente(dokumente, mock(DoppelSuche.class)),
                new BelegKostenAnzeige(mock(BelegKostenstellenAnteilRepository.class),
                        mock(LieferantDokumentProjektAnteilRepository.class)), zahlstand(), sachkonten);
        return new BelegMapper(positionen, vorschlaege, zusatz, mock(BelegAnhangRepository.class));
    }
}
