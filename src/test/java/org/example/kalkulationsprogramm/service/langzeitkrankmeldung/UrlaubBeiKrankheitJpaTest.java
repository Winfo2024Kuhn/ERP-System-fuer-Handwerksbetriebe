package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag.Status;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag.Typ;
import org.example.kalkulationsprogramm.dto.AntragDto;
import org.example.kalkulationsprogramm.dto.Langzeitkrankmeldung.UrlaubInKrankheitDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.server.ResponseStatusException;

/** Urlaub während der Krankheit: Erst mit bestätigtem Attest werden Urlaubstage zu Krankheitstagen (§ 9 BUrlG). */
public class UrlaubBeiKrankheitJpaTest extends LangeKrankheitTestbasis {

    /** Montag bis Freitag. */
    private static final LocalDate VON = LocalDate.of(2026, 12, 7);
    private static final LocalDate BIS = LocalDate.of(2026, 12, 11);

    private static List<String> urlaub(LocalDate von, LocalDate bis) {
        return werktage(von, bis).stream().map(t -> t + " URLAUB 8.00").toList();
    }

    private void attestBestaetigen(Long id) {
        Long version = meldung(id).getVersion();
        neuLaden();
        attest.urlaubZurueckgeben(id, version);
    }

    private static void konflikt(ThrowingCallable aufruf) {
        assertThatThrownBy(aufruf).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }

    // ==================== Lange Krankheit ====================

    @Test
    @DisplayName("Ohne Attest bleibt Urlaub Urlaub; mit Attest wird er Krankheit, der Resturlaub steigt, der Antrag bleibt genehmigt")
    void attestGibtUrlaubZurueck() {
        Urlaubsantrag antrag = genehmigt(Typ.URLAUB, VON, BIS);
        assertThat(resturlaub()).isEqualByComparingTo("25");
        Long id = krankSeit(BEGINN);

        assertThat(kalender(VON, BIS)).containsExactlyElementsOf(urlaub(VON, BIS));
        assertThat(detail(id).getUrlaubInKrankheit()).isEqualTo(new UrlaubInKrankheitDto(5, VON, BIS));
        assertThat(krankmeldungen.toDtos(List.of(meldung(id))).getFirst().getUrlaubInKrankheit().tage()).isEqualTo(5);

        attestBestaetigen(id);

        assertThat(kalender(VON, BIS)).containsExactlyElementsOf(krank(VON, BIS));
        assertThat(resturlaub()).isEqualByComparingTo("30");
        assertThat(em.find(Urlaubsantrag.class, antrag.getId()).getStatus()).isEqualTo(Status.GENEHMIGT);
        assertThat(tag(VON).getErsetzterUrlaubsantrag().getId()).isEqualTo(antrag.getId());
        assertThat(tag(VON).getLangzeitkrankmeldung().getId()).isEqualTo(id);
        assertThat(detail(id).getUrlaubInKrankheit()).isNull();
        assertThat(detail(id).getAttestBestaetigtAm()).isEqualTo(HEUTE);
    }

    @Test
    @DisplayName("Nach der Bestätigung gibt der Lauf auch späteren Urlaub zurück, aber erst am jeweiligen Tag")
    void spaetererUrlaub() {
        genehmigt(Typ.URLAUB, HEUTE, HEUTE.plusDays(2));
        Long id = krankSeit(BEGINN);
        assertThat(detail(id).getUrlaubInKrankheit()).isEqualTo(new UrlaubInKrankheitDto(1, HEUTE, HEUTE));
        attestBestaetigen(id);
        assertThat(kalender(HEUTE, HEUTE.plusDays(2))).containsExactly(HEUTE + " KRANKHEIT 8.00",
                HEUTE.plusDays(1) + " URLAUB 8.00", HEUTE.plusDays(2) + " URLAUB 8.00");

        planerAm(HEUTE.plusDays(2));
        assertThat(kalender(HEUTE, HEUTE.plusDays(2))).containsExactlyElementsOf(krank(HEUTE, HEUTE.plusDays(2)));
    }

    @Test
    @DisplayName("Früheres Ende und Zurücknehmen stellen den Urlaub wieder her, mit Antrag und mit direkt gebuchtem halbem Tag")
    void wiederhergestellt() {
        Urlaubsantrag antrag = genehmigt(Typ.URLAUB, VON.plusDays(1), BIS);
        abwesenheiten.bucheAbwesenheit(max.getId(), VON, AbwesenheitsTyp.URLAUB, true);
        Long id = krankSeit(BEGINN);
        attestBestaetigen(id);
        assertThat(kalender(VON, BIS)).containsExactlyElementsOf(krank(VON, BIS));

        neuLaden();
        krankmeldungen.beenden(id, VON.plusDays(1));
        List<String> erwartet = new ArrayList<>(krank(VON, VON.plusDays(1)));
        erwartet.addAll(urlaub(VON.plusDays(2), BIS));
        assertThat(kalender(VON, BIS)).containsExactlyElementsOf(erwartet);
        assertThat(tag(BIS).getUrlaubsantrag().getId()).isEqualTo(antrag.getId());
        assertThat(tag(BIS).isAutomatisch()).isFalse();
        assertThat(tag(BIS).getErsetzteUrlaubsstunden()).isNull();
        assertThat(tag(BIS).getLangzeitkrankmeldung()).isNull();

        krankmeldungen.wiederEroeffnen(id);
        assertThat(kalender(VON, BIS)).containsExactlyElementsOf(krank(VON, BIS));
        neuLaden();
        krankmeldungen.abbrechen(id);
        erwartet = new ArrayList<>(List.of(VON + " URLAUB 4.00"));
        erwartet.addAll(urlaub(VON.plusDays(1), BIS));
        assertThat(kalender(BEGINN, HEUTE)).containsExactlyElementsOf(erwartet);
    }

    @Test
    @DisplayName("Storno des Urlaubs lässt die Krankheitstage stehen; danach kommt beim Zurücknehmen kein Urlaub zurück")
    void urlaubStorniert() {
        Urlaubsantrag antrag = genehmigt(Typ.URLAUB, VON, BIS);
        Long id = krankSeit(BEGINN);
        attestBestaetigen(id);

        neuLaden();
        antraege.stornoAntrag(antrag.getId());
        assertThat(kalender(VON, BIS)).containsExactlyElementsOf(krank(VON, BIS));
        krankmeldungen.abbrechen(id);
        assertThat(kalender(BEGINN, HEUTE)).isEmpty();
    }

    @Test
    @DisplayName("Von Hand gebuchter halber Krankheitstag neben halbem Urlaub: danach ein ganzer Krankheitstag, zurückgenommen wie vorher")
    void halbUndHalb() {
        abwesenheiten.bucheAbwesenheit(max.getId(), VON, AbwesenheitsTyp.KRANKHEIT, true);
        abwesenheiten.bucheAbwesenheit(max.getId(), VON, AbwesenheitsTyp.URLAUB, true);
        Long id = krankSeit(BEGINN);
        attestBestaetigen(id);
        assertThat(kalender(VON, VON)).containsExactly(VON + " KRANKHEIT 8.00");

        neuLaden();
        krankmeldungen.abbrechen(id);
        assertThat(kalender(VON, VON)).containsExactlyInAnyOrder(VON + " KRANKHEIT 4.00", VON + " URLAUB 4.00");
    }

    @Test
    @DisplayName("Einen ersetzten Tag von Hand gelöscht: Der Urlaub ist wieder da und der Lauf ändert ihn nicht erneut")
    void ersetztenTagLoeschen() {
        genehmigt(Typ.URLAUB, VON, BIS);
        Long id = krankSeit(BEGINN);
        attestBestaetigen(id);

        abwesenheiten.loescheAbwesenheit(tag(BIS).getId());
        planerAm(HEUTE.plusDays(1));

        assertThat(kalender(BIS, BIS)).containsExactlyElementsOf(urlaub(BIS, BIS));
    }

    @Test
    @DisplayName("Genehmigter Urlaub über schon eingetragene Krankheitstage wird nur an den übrigen Tagen gebucht")
    void urlaubNachtraeglichGenehmigt() {
        Urlaubsantrag antrag = offen(Typ.URLAUB, HEUTE, HEUTE.plusDays(1));
        krankSeit(BEGINN);
        neuLaden();
        antraege.approveAntrag(antrag.getId(), null);
        assertThat(kalender(HEUTE, HEUTE.plusDays(1))).containsExactly(HEUTE + " KRANKHEIT 8.00", HEUTE.plusDays(1) + " URLAUB 8.00");
    }

    @Test
    @DisplayName("Ablehnung: kein Urlaub im Zeitraum 400, veraltet 409, unbekannt 404, beendet 400, abgeschlossener Monat 409 ohne halbe Änderung")
    void zurueckgebenAbgelehnt() {
        Long id = krankSeit(BEGINN);
        Long version = meldung(id).getVersion();
        assertThatThrownBy(() -> attest.urlaubZurueckgeben(id, version)).isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("In dieser Krankheit liegen keine Urlaubstage.");
        assertThatThrownBy(() -> attest.urlaubZurueckgeben(id, version + 1)).isInstanceOf(ObjectOptimisticLockingFailureException.class);
        assertThatThrownBy(() -> attest.urlaubZurueckgeben(4711L, 0L)).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        krankmeldungen.abbrechen(id);

        genehmigt(Typ.URLAUB, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 1));
        Long zweite = krankSeit(BEGINN);
        festschreiben(2026, 11);
        konflikt(() -> attest.urlaubZurueckgeben(zweite, meldung(zweite).getVersion()));
        assertThat(kalender(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 1))).allMatch(z -> z.contains("URLAUB"));
        assertThat(meldung(zweite).getAttestBestaetigtAm()).isNull();

        neuLaden();
        krankmeldungen.beenden(zweite, HEUTE);
        assertThatThrownBy(() -> attest.urlaubZurueckgeben(zweite, meldung(zweite).getVersion())).isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Das geht nur, solange die lange Krankheit läuft.");
        assertThat(detail(zweite).getUrlaubInKrankheit()).isNull();
    }

    // ==================== Krankheitsantrag ====================

    @Test
    @DisplayName("Krank im genehmigten Urlaub lässt sich melden; ein offener Urlaub oder Urlaub über Krankheit bleibt gesperrt")
    void antragUeberUrlaub() {
        genehmigt(Typ.URLAUB, VON, BIS);
        assertThat(offen(Typ.KRANKHEIT, VON, VON.plusDays(1)).getStatus()).isEqualTo(Status.OFFEN);

        assertThatThrownBy(() -> offen(Typ.FORTBILDUNG, BIS, BIS)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> offen(Typ.KRANKHEIT, VON, VON)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("schon krankgemeldet");
        offen(Typ.URLAUB, LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 21));
        assertThatThrownBy(() -> offen(Typ.KRANKHEIT, LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 21)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("schon Urlaub beantragt");
    }

    @Test
    @DisplayName("Genehmigen ohne Antwort 400; mit Attest wird Urlaub zu Krankheit, Storno stellt ihn wieder her")
    void antragMitAttest() {
        genehmigt(Typ.URLAUB, VON, BIS);
        gestempelt(VON, "3.00");
        LocalDate montag = BIS.plusDays(3);
        Urlaubsantrag krank = offen(Typ.KRANKHEIT, VON, montag);
        assertThat(antraege.antraege(Status.OFFEN, 0, 25).eintraege()).extracting(AntragDto::urlaubstageImZeitraum).containsExactly(5);
        assertThat(antraege.antraege(Status.GENEHMIGT, 0, 25).eintraege()).extracting(AntragDto::urlaubstageImZeitraum).containsExactly(0);
        assertThatThrownBy(() -> antraege.approveAntrag(krank.getId(), null)).isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("In diesem Zeitraum liegen Urlaubstage. Bitte erst angeben, ob ein Attest vorliegt.");

        antraege.approveAntrag(krank.getId(), true);
        List<String> erwartet = new ArrayList<>(List.of(VON + " KRANKHEIT 5.00"));
        erwartet.addAll(krank(VON.plusDays(1), montag));
        assertThat(kalender(VON, montag)).containsExactlyElementsOf(erwartet);
        assertThat(resturlaub()).isEqualByComparingTo("30");
        assertThat(tag(VON).getUrlaubsantrag().getId()).isEqualTo(krank.getId());
        assertThat(tag(VON).isAutomatisch()).isFalse();

        neuLaden();
        antraege.stornoAntrag(krank.getId());
        assertThat(kalender(VON, montag)).containsExactlyElementsOf(urlaub(VON, BIS));
        assertThat(resturlaub()).isEqualByComparingTo("25");
    }

    @Test
    @DisplayName("Ohne Attest: Krankheit nur an den übrigen Tagen, Urlaub bleibt")
    void antragOhneAttest() {
        genehmigt(Typ.URLAUB, VON, BIS);
        LocalDate montag = BIS.plusDays(3);
        Urlaubsantrag krank = offen(Typ.KRANKHEIT, BIS, montag);

        antraege.approveAntrag(krank.getId(), false);

        assertThat(kalender(BIS, montag)).containsExactly(BIS + " URLAUB 8.00", montag + " KRANKHEIT 8.00");
        assertThat(resturlaub()).isEqualByComparingTo("25");
    }

    @Test
    @DisplayName("Abgeschlossener Monat: Genehmigen mit Attest 409, der Urlaub bleibt")
    void antragFestgeschrieben() {
        genehmigt(Typ.URLAUB, VON, BIS);
        Urlaubsantrag krank = offen(Typ.KRANKHEIT, VON, BIS);
        festschreiben(2026, 12);
        konflikt(() -> antraege.approveAntrag(krank.getId(), true));
        assertThat(kalender(VON, BIS)).containsExactlyElementsOf(urlaub(VON, BIS));
    }

    /** 4 Stunden krank und dazu Urlaub, beides von Hand gebucht. */
    private List<String> halbKrankUndUrlaub(boolean halberUrlaub) {
        abwesenheiten.bucheAbwesenheit(max.getId(), VON, AbwesenheitsTyp.KRANKHEIT, true);
        abwesenheiten.bucheAbwesenheit(max.getId(), VON, AbwesenheitsTyp.URLAUB, halberUrlaub);
        return genau(VON);
    }

    @Test
    @DisplayName("Halb krank, halb Urlaub, Krankheitsantrag mit Attest: Storno stellt den Tag genau so wieder her")
    void antragNebenHandkrankheitStorniert() {
        List<String> vorher = halbKrankUndUrlaub(true);
        Urlaubsantrag krank = offen(Typ.KRANKHEIT, VON, VON);
        antraege.approveAntrag(krank.getId(), true);
        assertThat(kalender(VON, VON)).containsExactly(VON + " KRANKHEIT 8.00");
        assertThat(tag(VON).getNotiz()).as("ganzer Tag, darf nicht als halber zählen").isEqualTo("Krankheit statt Urlaub");

        neuLaden();
        antraege.stornoAntrag(krank.getId());
        assertThat(genau(VON)).isEqualTo(vorher);
    }

    @Test
    @DisplayName("Über einen Antrag umgewandelt: Eine lange Krankheit fasst den Tag nicht an, auch nicht im abgeschlossenen Monat")
    void antragNebenHandkrankheitUndLangeKrankheit() {
        halbKrankUndUrlaub(true);
        antraege.approveAntrag(offen(Typ.KRANKHEIT, VON, VON).getId(), true);
        List<String> umgewandelt = genau(VON);

        LocalDate januar = LocalDate.of(2027, 1, 11);
        festschreiben(2026, 12);
        StellbareUhr.stelleAuf(januar);
        Long id = krankSeit(januar);
        neuLaden();
        krankmeldungen.abbrechen(id);
        assertThat(genau(VON)).isEqualTo(umgewandelt);
    }

    @Test
    @DisplayName("Halb krank und ganzer Urlaub: nach dem Zurücknehmen stehen beide wieder mit ihren Stunden und Notizen da")
    void halbKrankGanzerUrlaub() {
        List<String> vorher = halbKrankUndUrlaub(false);
        assertThat(vorher).containsExactly("KRANKHEIT 4.00 Halber Tag (manuell gebucht) direkt", "URLAUB 8.00 Manuell gebucht direkt");
        Long id = krankSeit(BEGINN);
        attestBestaetigen(id);
        assertThat(kalender(VON, VON)).containsExactly(VON + " KRANKHEIT 8.00");
        assertThat(tag(VON).getNotiz()).isEqualTo("Krankheit statt Urlaub");

        neuLaden();
        krankmeldungen.abbrechen(id);
        assertThat(genau(VON)).isEqualTo(vorher);
    }

    @Test
    @DisplayName("Halber Urlaubstag: umgewandelt neutral benannt, wiederhergestellt mit alter Notiz, auch beim Löschen von Hand")
    void halberUrlaubBehaeltNotiz() {
        abwesenheiten.bucheAbwesenheit(max.getId(), VON, AbwesenheitsTyp.URLAUB, true);
        abwesenheiten.bucheAbwesenheit(max.getId(), BIS, AbwesenheitsTyp.URLAUB, true);
        List<String> vorher = genau(VON);
        Long id = krankSeit(BEGINN);
        attestBestaetigen(id);
        assertThat(genau(VON)).containsExactly("KRANKHEIT 8.00 Krankheit statt Urlaub direkt");

        abwesenheiten.loescheAbwesenheit(tag(BIS).getId());
        assertThat(genau(BIS)).isEqualTo(vorher);
        neuLaden();
        krankmeldungen.abbrechen(id);
        assertThat(genau(VON)).isEqualTo(vorher);
    }

    @Test
    @DisplayName("Krankheitsantrag storniert, dessen Tag die lange Krankheit mit Urlaub verrechnet hat: bleibt krank, danach wieder Urlaub")
    void antragStorniertUndLangeKrankheit() {
        Urlaubsantrag krank = offen(Typ.KRANKHEIT, VON, VON);
        antraege.approveAntrag(krank.getId(), null);
        abwesenheiten.bucheAbwesenheit(max.getId(), VON, AbwesenheitsTyp.URLAUB, true);
        Long id = krankSeit(BEGINN);
        attestBestaetigen(id);

        neuLaden();
        antraege.stornoAntrag(krank.getId());
        assertThat(kalender(VON, VON)).containsExactly(VON + " KRANKHEIT 8.00");
        krankmeldungen.abbrechen(id);
        assertThat(genau(VON)).containsExactly("URLAUB 4.00 Halber Tag (manuell gebucht) direkt");
    }

    // ==================== Storno während der langen Krankheit ====================

    @Test
    @DisplayName("Urlaub ohne bestätigtes Attest storniert oder Rückzug genehmigt: Die Tage werden Krankheitstage, von Hand gelöschte bleiben leer")
    void urlaubOhneAttestStorniert() {
        LocalDate vorwoche = VON.minusDays(7);
        Urlaubsantrag zurueckgezogen = genehmigt(Typ.URLAUB, vorwoche, vorwoche.plusDays(4));
        Urlaubsantrag storniert = genehmigt(Typ.URLAUB, VON, BIS);
        krankSeit(BEGINN);
        abwesenheiten.loescheAbwesenheit(tag(vorwoche.minusDays(3)).getId());
        neuLaden();
        em.find(Urlaubsantrag.class, zurueckgezogen.getId()).setRueckzugBeantragtAm(HEUTE.atStartOfDay());
        neuLaden();

        antraege.stornoAntrag(storniert.getId());
        rueckzuege.genehmigen(zurueckgezogen.getId());

        assertThat(kalender(vorwoche, BIS)).containsExactlyElementsOf(krank(vorwoche, BIS));
        assertThat(tag(VON).isAutomatisch()).isTrue();
        assertThat(tag(vorwoche.minusDays(3))).as("von Hand gelöscht").isNull();
        assertThat(resturlaub()).isEqualByComparingTo("30");
    }

    @Test
    @DisplayName("Krankheitsantrag storniert: Seine Tage trägt die lange Krankheit ein, einen daraus von Hand gelöschten nicht")
    void krankheitsantragStorniert() {
        Urlaubsantrag krank = genehmigt(Typ.KRANKHEIT, VON, BIS);
        krankSeit(BEGINN);
        abwesenheiten.loescheAbwesenheit(tag(BIS).getId());
        assertThat(kalender(BIS, BIS)).isEmpty();
        neuLaden();

        antraege.stornoAntrag(krank.getId());

        assertThat(kalender(VON, BIS)).containsExactlyElementsOf(krank(VON, BIS.minusDays(1)));
        assertThat(tag(VON).isAutomatisch()).isTrue();
        assertThat(tag(VON).getUrlaubsantrag()).isNull();
    }

    @Test
    @DisplayName("Krankheitsantrag und lange Krankheit, beide mit Attest: Nach dem Storno bleibt es krank, erst das Zurücknehmen bringt den Urlaub")
    void krankheitsantragMitAttestStorniert() {
        genehmigt(Typ.URLAUB, VON, BIS);
        List<String> vorher = genau(VON);
        Urlaubsantrag krank = offen(Typ.KRANKHEIT, VON, BIS);
        antraege.approveAntrag(krank.getId(), true);
        Long id = krankSeit(BEGINN);
        meldung(id).setAttestBestaetigtAm(HEUTE);
        neuLaden();

        antraege.stornoAntrag(krank.getId());

        assertThat(kalender(VON, BIS)).containsExactlyElementsOf(krank(VON, BIS));
        assertThat(resturlaub()).isEqualByComparingTo("30");
        krankmeldungen.abbrechen(id);
        assertThat(genau(VON)).isEqualTo(vorher);
    }

    @Test
    @DisplayName("Storno trägt nur ein, was die Meldung darf: nicht vor der Einführung, nicht nach dem Ende, nicht im Voraus")
    void stornoGrenzen() {
        Urlaubsantrag urlaub = genehmigt(Typ.URLAUB, VON, HEUTE.plusDays(2));
        Long id = krankSeit(BEGINN);
        krankmeldungen.beenden(id, BIS.minusDays(1));
        meldung(id).setKrankheitstageAb(VON.plusDays(1));
        neuLaden();

        antraege.stornoAntrag(urlaub.getId());

        assertThat(kalender(VON, HEUTE.plusDays(2))).containsExactlyElementsOf(krank(VON.plusDays(1), BIS.minusDays(1)));
    }

    @Test
    @DisplayName("Büro löscht einen Urlaubstag in der langen Krankheit von Hand: Er wird Krankheitstag, einmal mehr gelöscht bleibt er leer")
    void urlaubstagVonHandGeloescht() {
        genehmigt(Typ.URLAUB, VON, BIS);
        krankSeit(BEGINN);

        abwesenheiten.loescheAbwesenheit(tag(VON).getId());
        assertThat(kalender(VON, VON)).containsExactly(VON + " KRANKHEIT 8.00");
        assertThat(kalender(VON.plusDays(1), BIS)).containsExactlyElementsOf(urlaub(VON.plusDays(1), BIS));

        abwesenheiten.loescheAbwesenheit(tag(VON).getId());
        assertThat(kalender(VON, VON)).isEmpty();
    }

    // ==================== Gespräch ====================

    @Test
    @DisplayName("Gespräch zur Rückkehr: fällig ab Tag 43, nach dem Klick mit Datum erledigt; nur solange die Krankheit läuft")
    void gespraech() {
        Long id = krankSeit(BEGINN.plusDays(1));
        assertThat(detail(id).isBemFaellig()).as("Tag 42").isFalse();
        StellbareUhr.stelleAuf(HEUTE.plusDays(1));
        assertThat(detail(id).isBemFaellig()).as("Tag 43").isTrue();

        Long version = meldung(id).getVersion();
        neuLaden();
        attest.gespraechAngeboten(id, version);
        assertThat(detail(id).isBemFaellig()).isFalse();
        assertThat(detail(id).getBemAngebotenAm()).isEqualTo(HEUTE.plusDays(1));

        krankmeldungen.beenden(id, HEUTE);
        assertThatThrownBy(() -> attest.gespraechAngeboten(id, meldung(id).getVersion())).isInstanceOf(UngueltigeEingabeException.class);
    }
}
