package org.example.kalkulationsprogramm.service.zeitbuchung;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Arbeitsgang;
import org.example.kalkulationsprogramm.domain.ArbeitsgangStundensatz;
import org.example.kalkulationsprogramm.domain.BuchungsTyp;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Produktkategorie;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektProduktkategorie;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.junit.jupiter.api.Test;

/** Anzeige einer Zeitbuchung, wie sie Buchungsliste, Kalender und Projekt-Auswertung liefern (Issue #451). */
class ZeitbuchungAnzeigeTest {

    private static Arbeitsgang arbeitsgang(long id, String beschreibung) {
        Arbeitsgang a = new Arbeitsgang();
        a.setId(id);
        a.setBeschreibung(beschreibung);
        return a;
    }

    @Test
    void arbeitsbuchungMitStundensatzUndKategoriePfad() {
        Mitarbeiter max = new Mitarbeiter();
        max.setVorname("Max");
        max.setNachname("Mustermann");
        Projekt projekt = new Projekt();
        projekt.setId(5L);
        projekt.setBauvorhaben("Geländer Musterstraße");
        projekt.setAuftragsnummer("2026/11/09600");
        Kunde kunde = new Kunde();
        kunde.setName("Max Mustermann");
        projekt.setKundenId(kunde);
        ArbeitsgangStundensatz satz = new ArbeitsgangStundensatz();
        satz.setArbeitsgang(arbeitsgang(3L, "Montage"));
        Produktkategorie oben = new Produktkategorie();
        oben.setBezeichnung("Geländer");
        Produktkategorie unten = new Produktkategorie();
        unten.setId(9L);
        unten.setBezeichnung("Edelstahl");
        unten.setUebergeordneteKategorie(oben);
        ProjektProduktkategorie ppk = new ProjektProduktkategorie();
        ppk.setProduktkategorie(unten);

        Zeitbuchung b = new Zeitbuchung();
        b.setId(1L);
        b.setMitarbeiter(max);
        b.setProjekt(projekt);
        b.setArbeitsgangStundensatz(satz);
        b.setArbeitsgang(arbeitsgang(4L, "Wird vom Stundensatz überstimmt"));
        b.setProjektProduktkategorie(ppk);
        b.setStartZeit(LocalDateTime.of(2026, 9, 1, 7, 5));
        b.setEndeZeit(LocalDateTime.of(2026, 9, 1, 9, 50));
        b.setNotiz("<script>alert(1)</script>");

        Map<String, Object> map = ZeitbuchungAnzeige.alsMap(b);

        assertThat(map).containsEntry("projektId", 5L).containsEntry("projektName", "Geländer Musterstraße")
                .containsEntry("projektAuftragsnummer", "2026/11/09600")
                .containsEntry("projektKunde", "Max Mustermann")
                .containsEntry("arbeitsgangId", 3L).containsEntry("arbeitsgangName", "Montage")
                .containsEntry("produktkategorieId", 9L).containsEntry("produktkategorieName", "Edelstahl")
                .containsEntry("produktkategoriePfad", "Geländer/Edelstahl")
                .containsEntry("mitarbeiterName", "Max Mustermann").containsEntry("qualifikationName", null)
                .containsEntry("startZeit", "07:05").containsEntry("endeZeit", "09:50")
                .containsEntry("startDateTime", "2026-09-01T07:05").containsEntry("endeDateTime", "2026-09-01T09:50")
                .containsEntry("dauerMinuten", 165L).containsEntry("dauerFormatiert", "2:45")
                // Text geht unverändert als JSON-Wert raus; das Frontend zeigt ihn als Text an.
                .containsEntry("notiz", "<script>alert(1)</script>")
                .containsEntry("typ", "ARBEIT");
    }

    @Test
    void pauseOhneProjektUndLaufendeBuchungOhneEnde() {
        Zeitbuchung pause = new Zeitbuchung();
        pause.setTyp(BuchungsTyp.PAUSE);
        pause.setArbeitsgang(arbeitsgang(4L, "Pause machen"));
        pause.setStartZeit(LocalDateTime.of(2026, 9, 1, 12, 0));

        Map<String, Object> map = ZeitbuchungAnzeige.alsMap(pause);

        assertThat(map).containsEntry("projektId", null).containsEntry("projektName", "Pause")
                .containsEntry("projektAuftragsnummer", null).containsEntry("projektKunde", null)
                .containsEntry("arbeitsgangId", 4L).containsEntry("arbeitsgangName", "Pause machen")
                .containsEntry("produktkategoriePfad", null)
                .containsEntry("mitarbeiterName", "Unbekannt")
                .containsEntry("endeZeit", null).containsEntry("dauerMinuten", null).containsEntry("dauerFormatiert", null)
                .containsEntry("typ", "PAUSE");
    }

    @Test
    void ohneTypUndOhneProjektKeinPausenName() {
        Zeitbuchung b = new Zeitbuchung();
        b.setTyp(null);

        assertThat(ZeitbuchungAnzeige.alsMap(b)).containsEntry("projektName", null)
                .containsEntry("arbeitsgangId", null).containsEntry("startZeit", null).containsEntry("typ", "ARBEIT");
    }
}
