package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.domain.WareneingangMangel.BESCHAEDIGT;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.dto.WareneingangDto.Eingabe;
import org.example.kalkulationsprogramm.dto.WareneingangDto.KontrolleErgebnis;
import org.example.kalkulationsprogramm.dto.WareneingangDto.LieferungDetail;
import org.example.kalkulationsprogramm.repository.WareneingangKontrolleRepository;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangKonflikt.Code;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

/** Nichts gilt als kontrolliert, was der Mitarbeiter nicht gesehen hat; verlorene Antworten lassen sich nachfragen. */
class KontrolleAbsicherungTest extends WareneingangTestBasis {

    private static final String NEU_GELESEN = "Der Lieferschein wurde inzwischen neu gelesen. Bitte noch einmal prüfen.";

    @Autowired LaufendesNachlesen laufend;
    @Autowired WareneingangSchutz schutz;
    @Autowired WareneingangKontrolleRepository kontrollen;

    // ===================== Prüfwert =====================

    @Test
    void neuAusgelesenBeiAllesPasst409() {
        Long ls = lieferschein("LS-1", ware(ROHR, "4"));
        Eingabe gesehen = vomHandy(ls);
        tx.executeWithoutResult(s -> em.createQuery("DELETE FROM LieferantDokumentPosition").executeUpdate());
        lies(ls, "4");

        neuGelesen(ls, gesehen);
        assertThat(erfassung.speichere(max, ls, vomHandy(ls)).kontrolle().id()).isNotNull();
    }

    @Test
    void handySahKeinePositionenUndDieKiHatInzwischenWelcheGelesen409() {
        Long ls = lieferschein("LS-1");
        LieferungDetail detail = abfrage.detail(max, ls);
        assertThat(detail.positionen()).isEmpty();
        assertThat(detail.stand()).isNotBlank();
        lies(ls, "4");

        neuGelesen(ls, new Eingabe(UUID.randomUUID(), detail.stand(), List.of()));
    }

    @Test
    void dieselbeZeileMitAndererMenge409() {
        Long ls = lieferschein("LS-1", ware(ROHR, "4"));
        Eingabe gesehen = vomHandy(ls);
        tx.executeWithoutResult(s -> em.createQuery("UPDATE LieferantDokumentPosition p SET p.menge = 5").executeUpdate());
        neuGelesen(ls, gesehen);
    }

    /** Ab jetzt fehlt auf dem Lieferschein etwas, das der Mitarbeiter nicht gesehen hat. */
    @Test
    void inzwischenVerknuepfteBestellung409() {
        Long ls = lieferschein("LS-1", ware(ROHR, "4"));
        Eingabe gesehen = vomHandy(ls);
        verknuepfe(ls, bestellung("AB-1", ware(ROHR, "4"), ware(FLACHSTAHL, "10")));
        neuGelesen(ls, gesehen);
    }

    @Test
    void weitereLieferungZurBestellungStoertNicht() {
        Long ab = bestellung("AB-1", ware(FLACHSTAHL, "10"));
        Long ls = lieferschein("LS-1", ware(FLACHSTAHL, "4"));
        verknuepfe(ls, ab);
        Eingabe gesehen = vomHandy(ls);
        verknuepfe(lieferschein("LS-2", ware(FLACHSTAHL, "6")), ab);
        assertThat(erfassung.speichere(max, ls, gesehen).kontrolle().id()).isNotNull();
    }

    @Test
    void schonKontrolliertGehtVorNeuGelesen() {
        Long ls = lieferschein("LS-1");
        erfassung.speichere(max, ls, vomHandy(ls));
        erwarteKonflikt(Code.SCHON_KONTROLLIERT, "Diese Lieferung wurde schon kontrolliert.",
                () -> erfassung.speichere(erika, ls, new Eingabe(UUID.randomUUID(), "alt", List.of())));
    }

    @Test
    void ohnePruefwert400() {
        Long ls = lieferschein("LS-1");
        for (String stand : new String[] {null, "", " "}) {
            erwarte(HttpStatus.BAD_REQUEST, "unvollständig",
                    () -> erfassung.speichere(max, ls, new Eingabe(UUID.randomUUID(), stand, List.of())));
        }
        erwarteKonflikt(Code.NEU_GELESEN, NEU_GELESEN, () -> erfassung.speichere(max, ls,
                new Eingabe(UUID.randomUUID(), "<script>alert(1)</script>'; DROP TABLE x; --", List.of())));
    }

    // ===================== Codes =====================

    @Test
    void ausgeschaltetUndAndereLieferungHabenIhrenCode() {
        Long ls = lieferschein("LS-1");
        Long andere = lieferschein("LS-2");
        Eingabe eingabe = vomHandy(ls);
        erfassung.speichere(max, ls, eingabe);
        erwarteKonflikt(Code.ANDERE_LIEFERUNG,
                "Diese Angaben gehören zu einer anderen Lieferung. Bitte öffne die Lieferung neu.",
                () -> erfassung.speichere(max, andere, eingabe));
        einstellung.speichere(false);
        String aus = "Die Wareneingangskontrolle ist ausgeschaltet.";
        erwarteKonflikt(Code.AUSGESCHALTET, aus, () -> abfrage.liste(max, null, 0, 25));
        erwarteKonflikt(Code.AUSGESCHALTET, aus, () -> abfrage.detail(max, ls));
        erwarteKonflikt(Code.AUSGESCHALTET, aus, () -> erfassung.speichere(max, andere, allesPasst(andere)));
    }

    // ===================== Positionen werden gelesen =====================

    @Test
    void detailSagtObDieKiNochLiest() {
        Long ls = lieferschein("LS-1");
        assertThat(abfrage.detail(max, ls).positionenWerdenGelesen()).isFalse();
        laufend.beginne(ls);
        assertThat(abfrage.detail(max, ls).positionenWerdenGelesen()).isTrue();
        laufend.beende(ls);
        assertThat(abfrage.detail(max, ls).positionenWerdenGelesen()).isFalse();
    }

    // ===================== Verlorene Antwort =====================

    @Test
    void vorgangLiefertDieselbeAntwortAuchAusgeschaltet() {
        Long ls = lieferschein("LS-1", ware(ROHR, "4"));
        Eingabe eingabe = eingabe(ls, mangel(position(ls, ROHR), BESCHAEDIGT, null, "verbogen"));
        KontrolleErgebnis antwort = erfassung.speichere(max, ls, eingabe);
        einstellung.speichere(false);

        assertThat(abfrage.vorgang(max, eingabe.vorgangId())).isEqualTo(antwort);
        assertThat(zaehle("WareneingangKontrolle")).isEqualTo(1);
    }

    @Test
    void vorgangNurEigeneUndOhneSpuren() {
        Long ls = lieferschein("LS-1");
        Eingabe eingabe = vomHandy(ls);
        String keine = "Diese Kontrolle gibt es nicht.";
        erwarte(HttpStatus.NOT_FOUND, keine, () -> abfrage.vorgang(max, eingabe.vorgangId()));
        assertThat(zaehle("WareneingangKontrolle")).isZero();
        erfassung.speichere(max, ls, eingabe);
        erwarte(HttpStatus.NOT_FOUND, keine, () -> abfrage.vorgang(erika, eingabe.vorgangId()));
        darf(LieferantDokumentTyp.RECHNUNG);
        erwarte(HttpStatus.FORBIDDEN, "Lieferscheine", () -> abfrage.vorgang(max, eingabe.vorgangId()));
    }

    @Test
    void vorgangNachDemZusammenfuehrenVonDoppeln() {
        Long doppel = lieferschein("LS-1");
        Long bleibt = lieferschein("LS-1");
        Eingabe eingabe = vomHandy(doppel);
        KontrolleErgebnis antwort = erfassung.speichere(max, doppel, eingabe);
        tx.executeWithoutResult(s -> {
            schutz.zieheUm(em.find(LieferantDokument.class, doppel), em.find(LieferantDokument.class, bleibt));
            em.remove(em.find(LieferantDokument.class, doppel));
        });
        assertThat(kontrollen.existsByLieferscheinId(bleibt)).isTrue();
        assertThat(abfrage.vorgang(max, eingabe.vorgangId())).isEqualTo(antwort);
    }

    // ===================== Hilfen =====================

    /** Lieferung öffnen, „Alles passt“ antippen. */
    private Eingabe vomHandy(Long ls) {
        return new Eingabe(UUID.randomUUID(), abfrage.detail(max, ls).stand(), List.of());
    }

    private void lies(Long ls, String menge) {
        tx.executeWithoutResult(s -> {
            LieferantDokumentPosition p = new LieferantDokumentPosition();
            p.setGeschaeftsdokument(em.find(LieferantDokument.class, ls).getGeschaeftsdaten());
            p.setPositionNr(1);
            p.setPositionsArt(PositionsArt.WARE);
            p.setBezeichnung(ROHR);
            p.setMenge(new BigDecimal(menge));
            p.setMengeneinheit("Stk");
            em.persist(p);
        });
    }

    private void neuGelesen(Long ls, Eingabe eingabe) {
        erwarteKonflikt(Code.NEU_GELESEN, NEU_GELESEN, () -> erfassung.speichere(max, ls, eingabe));
        assertThat(zaehle("WareneingangKontrolle")).isZero();
    }
}
