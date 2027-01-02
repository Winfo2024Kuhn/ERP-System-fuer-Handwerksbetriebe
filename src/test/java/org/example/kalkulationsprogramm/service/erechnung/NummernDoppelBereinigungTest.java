package org.example.kalkulationsprogramm.service.erechnung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.ErsetzungsEntscheidung;
import org.example.kalkulationsprogramm.domain.LieferantDokumentErsetzung;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantDokumentVerknuepfungSperre;
import org.example.kalkulationsprogramm.domain.LieferantReklamation;
import org.example.kalkulationsprogramm.dto.lieferantduplikat.NummernDoppelGruppeDto;
import org.example.kalkulationsprogramm.service.lieferantduplikat.DoppelZusammenfuehrung;
import org.example.kalkulationsprogramm.service.lieferantduplikat.NummernDoppelBereinigung;
import org.example.kalkulationsprogramm.service.offeneposten.FreigegebeneRechnungSperre;
import org.example.kalkulationsprogramm.service.offeneposten.RechnungsGenehmigungRecht;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;

/**
 * {@code /api/lieferant-dokumente/duplicates} mit echter Datenbank. Jeder Fall prüft zuerst die Vorschau
 * und dann das Löschen gegen dieselbe Erwartung.
 */
@ExtendWith(OutputCaptureExtension.class)
class NummernDoppelBereinigungTest extends DoppelteBelegeTestBasis {

    private static final Authentication ADMIN = new TestingAuthenticationToken("max.mustermann", null);

    /** Was jemand am Beleg von Hand gemacht haben kann. */
    enum Pflege {
        BEZAHLT, FREIGEGEBEN, LAGERBESTELLUNG, GEPRUEFT, PROJEKT, SCAN, REKLAMATION
    }

    @ParameterizedTest
    @EnumSource(Pflege.class)
    @DisplayName("Nur der jüngere ist gepflegt: Er bleibt mit seinen Angaben, der ältere geht")
    void nurDerJuengereIstGepflegt(Pflege pflege) {
        var aelter = beleg(PDF, null, false);
        var juenger = beleg("uuid_juenger.pdf", null, false);
        pflege(juenger, pflege);

        pruefeBereinigung(juenger, aelter);

        transaktion.executeWithoutResult(status -> assertThat(istGepflegt(lade(juenger), pflege)).isTrue());
    }

    @Test
    @DisplayName("Keiner gepflegt: sichtbar vor ausgeblendet, dann mit Mail-Anhang, sonst der älteste")
    void keinerGepflegt() {
        var ausgeblendet = beleg(PDF, null, false);
        ausgeblendet.setAusgeblendet(true);
        dokumentRepository.saveAndFlush(ausgeblendet);
        var ohneAnhang = beleg("uuid_ohne.pdf", null, false);
        var mitAnhang = beleg("uuid_mit.pdf", null, false);
        haengeAn(mitAnhang, "rechnung.pdf");
        var juengster = beleg("uuid_juengster.pdf", null, false);

        pruefeBereinigung(mitAnhang, ausgeblendet, ohneAnhang, juengster);
    }

    @Test
    @DisplayName("Geänderte AB mit gleicher Nummer ist eine Fassung und bleibt, die Kopie davon geht")
    void geaenderteAuftragsbestaetigungBleibt() {
        var alt = ab("uuid_ab1.pdf", "1190.00");
        var neu = ab("uuid_ab2.pdf", "1166.20");
        var kopieDerNeuen = ab("uuid_ab3.pdf", "1166.20");

        assertThat(nummernDoppel().vorschau(ADMIN).duplikateGesamt()).isEqualTo(1);
        nummernDoppel().loesche(ADMIN);

        assertThat(dokumentRepository.findAll()).extracting(LieferantDokument::getId)
                .containsExactlyInAnyOrder(alt.getId(), neu.getId());
        assertThat(dokumentRepository.findById(kopieDerNeuen.getId())).isEmpty();
    }

    @Test
    @DisplayName("Bestätigte Ersetzung des gelöschten Doppels gilt danach für den bleibenden Beleg")
    void ersetzungZiehtMitUm() {
        var bleibt = ab("uuid_ab1.pdf", "1190.00");
        var doppel = ab("uuid_ab2.pdf", "1190.00");
        var nachfolgerin = beleg(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "AB-1201", "uuid_ab4.pdf", null, false);
        ersetzungen.saveAndFlush(new LieferantDokumentErsetzung(nachfolgerin.getId(), doppel.getId(),
                ErsetzungsEntscheidung.NEUE_VERSION, null, false));

        nummernDoppel().loesche(ADMIN);

        assertThat(dokumentRepository.findById(doppel.getId())).isEmpty();
        assertThat(ersetzungen.bestaetigte(List.of(bleibt.getId())))
                .containsExactly(java.util.Map.entry(bleibt.getId(), nachfolgerin.getId()));
    }

    private LieferantDokument ab(String datei, String brutto) {
        var ab = beleg(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "AB-1184", datei, null, false);
        transaktion.executeWithoutResult(status -> lade(ab).getGeschaeftsdaten()
                .setBetragBrutto(new java.math.BigDecimal(brutto)));
        return ab;
    }

    @Test
    @DisplayName("Mehrere gepflegt: Die Gruppe bleibt unangetastet und wird gemeldet, andere werden trotzdem bereinigt")
    void mehrereGepflegt() {
        var bezahlt = beleg(PDF, null, false);
        pflege(bezahlt, Pflege.BEZAHLT);
        var mitProjekt = beleg("uuid_projekt.pdf", null, false);
        pflege(mitProjekt, Pflege.PROJEKT);
        var leer = beleg(LESE_A, XML_A, true);
        var bleibt = beleg(LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", "uuid_ls1.pdf", null, false);
        var doppel = beleg(LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", "uuid_ls2.pdf", null, false);

        var vorschau = nummernDoppel().vorschau(ADMIN);
        assertThat(dokumentRepository.count()).isEqualTo(5);
        var antwort = nummernDoppel().loesche(ADMIN);

        assertThat(vorschau.duplikateGesamt()).isEqualTo(1);
        assertThat(vorschau.gruppenVonHandPruefen()).isEqualTo(1);
        assertThat(vorschau.message()).isEqualTo("1 Duplikat in 1 Gruppe gefunden, 1 Gruppe bitte von Hand prüfen");
        assertThat(vorschau.gruppen()).hasSize(2).filteredOn(NummernDoppelGruppeDto::vonHandPruefen)
                .containsExactly(new NummernDoppelGruppeDto("RE-4711", "RECHNUNG", "Muster GmbH", null, List.of(), 3,
                        List.of(bezahlt.getId(), mitProjekt.getId(), leer.getId()), true,
                        DoppelZusammenfuehrung.GRUND_MEHRERE_GEPFLEGT));
        assertThat(antwort.geloescht()).isEqualTo(1);
        assertThat(antwort.uebersprungen()).isEqualTo(1);
        assertThat(antwort.gruppenBereinigt()).isEqualTo(1);
        assertThat(antwort.message()).isEqualTo("1 Duplikat gelöscht, 1 Gruppe bitte von Hand prüfen");
        assertThat(antwort.vonHandPruefen())
                .isEqualTo(vorschau.gruppen().stream().filter(NummernDoppelGruppeDto::vonHandPruefen).toList());
        assertThat(dokumentRepository.findAll()).extracting(LieferantDokument::getId).containsExactlyInAnyOrder(
                bezahlt.getId(), mitProjekt.getId(), leer.getId(), bleibt.getId());
        assertThat(dokumentRepository.findById(doppel.getId())).isEmpty();
        pruefe(leer, LESE_A, XML_A, true);
        assertThat(datei(LESE_A)).exists();
    }

    @Test
    @DisplayName("Verknüpfungen in beide Richtungen und von Hand gelöste Paare gehen auf den bleibenden Beleg über")
    void verknuepfungenUndSperren() {
        var bleibt = beleg(PDF, null, false);
        var doppel = beleg("uuid_doppel.pdf", null, false);
        var lieferschein = beleg(LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", "uuid_ls.pdf", null, false);
        var gutschrift = beleg(LieferantDokumentTyp.GUTSCHRIFT, "GS-1", "uuid_gs.pdf", null, false);
        var geloest = beleg(LieferantDokumentTyp.LIEFERSCHEIN, "LS-2", "uuid_ls2.pdf", null, false);
        verknuepfe(doppel, lieferschein);
        verknuepfe(gutschrift, doppel);
        LocalDateTime gesperrtAm = LocalDateTime.of(2026, 9, 2, 8, 0);
        sperreRepository.saveAndFlush(
                new LieferantDokumentVerknuepfungSperre(doppel.getId(), geloest.getId(), gesperrtAm));

        pruefeBereinigung(bleibt, doppel);

        pruefeVerknuepft(bleibt, lieferschein);
        pruefeVerknuepft(gutschrift, bleibt);
        assertThat(sperreRepository.findByBeteiligtemDokument(bleibt.getId())).singleElement().satisfies(sperre -> {
            assertThat(sperre.getDokumentId()).isEqualTo(bleibt.getId());
            assertThat(sperre.getVerknuepftId()).isEqualTo(geloest.getId());
            assertThat(sperre.getGesperrtAm()).isEqualTo(gesperrtAm);
        });
    }

    @ParameterizedTest(name = "Rechnung verweist auf Lieferschein: {0}")
    @ValueSource(booleans = {true, false})
    @DisplayName("Rechnung und Lieferschein beide doppelt und paarweise verknüpft: Danach hängen die bleibenden zusammen")
    void verknuepfteGruppen(boolean rechnungVerweist) {
        var rechnung = beleg(PDF, null, false);
        var lieferschein = beleg(LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", "uuid_ls.pdf", null, false);
        var rechnungDoppel = beleg("uuid_re2.pdf", null, false);
        var lieferscheinDoppel = beleg(LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", "uuid_ls2.pdf", null, false);
        // Beide Richtungen: Welche Gruppe zuerst bereinigt wird, darf keine Rolle spielen
        if (rechnungVerweist) {
            verknuepfe(rechnungDoppel, lieferscheinDoppel);
        } else {
            verknuepfe(lieferscheinDoppel, rechnungDoppel);
        }

        var antwort = nummernDoppel().loesche(ADMIN);

        assertThat(antwort.geloescht()).isEqualTo(2);
        assertThat(antwort.gruppenBereinigt()).isEqualTo(2);
        assertThat(dokumentRepository.findAll()).extracting(LieferantDokument::getId)
                .containsExactlyInAnyOrder(rechnung.getId(), lieferschein.getId());
        if (rechnungVerweist) {
            pruefeVerknuepft(rechnung, lieferschein);
        } else {
            pruefeVerknuepft(lieferschein, rechnung);
        }
    }

    @Test
    @DisplayName("Eigenes PDF ohne attachment, Doppel mit attachment: Die Anzeige bleibt, der Mail-Anhang zieht um")
    void attachmentDesDoppelsVerdraengtDieEigeneDateiNicht() {
        var bleibt = beleg(PDF, null, false);
        pflege(bleibt, Pflege.BEZAHLT);
        var doppel = beleg("uuid_anderes.pdf", null, false);
        EmailAttachment anhang = haengeAn(doppel, "anderes.pdf");
        anhang.setAiProcessed(true);
        anhangRepository.saveAndFlush(anhang);
        doppel.setAttachment(anhang);
        dokumentRepository.saveAndFlush(doppel);

        pruefeBereinigung(bleibt, doppel);

        assertThat(lade(bleibt).getAttachment()).isNull();
        assertThat(findeDatei(bleibt)).contains(datei(PDF));
        assertThat(anhangRepository.findByLieferantDokumentId(bleibt.getId())).singleElement()
                .satisfies(umgehaengt -> assertThat(umgehaengt.getAiProcessed()).isTrue());
    }

    @Test
    @DisplayName("Ohne Recht zu genehmigen: Der freigegebene Beleg bleibt, die offenen Doppel gehen")
    void freigegebenerBleibtOhneRecht() {
        var aelter = beleg(PDF, null, false);
        var freigegeben = beleg("uuid_frei.pdf", null, false);
        pflege(freigegeben, Pflege.FREIGEGEBEN);
        var juenger = beleg("uuid_offen.pdf", null, false);

        // Echte Sperre, das Recht fehlt (Mock antwortet mit false)
        pruefeBereinigung(new FreigegebeneRechnungSperre(mock(RechnungsGenehmigungRecht.class)), freigegeben, aelter,
                juenger);
    }

    @Test
    @DisplayName("Sperrt die Freigabe einen Beleg, der gelöscht würde, bleibt die ganze Gruppe stehen")
    void gesperrterBelegHaeltDieGruppe() {
        var bleibt = beleg(PDF, null, false);
        var offen = beleg("uuid_offen.pdf", null, false);
        var gesperrt = beleg("uuid_gesperrt.pdf", null, false);
        var sperre = mock(FreigegebeneRechnungSperre.class);
        when(sperre.istGesperrt(any(), any(), any())).thenAnswer(aufruf -> aufruf.getArgument(2) == ADMIN
                && aufruf.<LieferantDokument>getArgument(0).getId().equals(gesperrt.getId()));

        var vorschau = nummernDoppel(sperre).vorschau(ADMIN);
        var antwort = nummernDoppel(sperre).loesche(ADMIN);

        assertThat(vorschau.duplikateGesamt()).isZero();
        assertThat(vorschau.gruppen()).isEqualTo(antwort.vonHandPruefen()).containsExactly(
                new NummernDoppelGruppeDto("RE-4711", "RECHNUNG", "Muster GmbH", null, List.of(), 3,
                        List.of(bleibt.getId(), offen.getId(), gesperrt.getId()), true,
                        NummernDoppelBereinigung.GRUND_FREIGEGEBEN));
        assertThat(antwort.geloescht()).isZero();
        assertThat(antwort.uebersprungen()).isEqualTo(1);
        assertThat(antwort.gruppenBereinigt()).isZero();
        assertThat(dokumentRepository.count()).isEqualTo(3);
    }

    @Test
    @DisplayName("Im Log steht je bereinigter Gruppe, welche ID blieb und welche gingen, ohne Nummer und Namen")
    void protokolliertNurIds(CapturedOutput log) {
        var bleibt = beleg(PDF, null, false);
        var weg = beleg("uuid_2.pdf", null, false);
        var auchWeg = beleg("uuid_3.pdf", null, false);

        nummernDoppel().loesche(ADMIN);

        assertThat(log.getAll().lines().filter(zeile -> zeile.contains("Duplikat-Bereinigung:")).toList())
                .anySatisfy(zeile -> assertThat(zeile).endsWith("Beleg " + bleibt.getId() + " bleibt, gelöscht: ["
                        + weg.getId() + ", " + auchWeg.getId() + "]"))
                .noneSatisfy(zeile -> assertThat(zeile).containsAnyOf("RE-4711", "Muster GmbH"));
    }

    @Test
    @DisplayName("Keine Doppel: dieselbe Form mit 0 und leeren Listen")
    void keineDoppel() {
        beleg(PDF, null, false);

        var vorschau = nummernDoppel().vorschau(ADMIN);
        var antwort = nummernDoppel().loesche(ADMIN);

        assertThat(vorschau.message()).isEqualTo("Keine Duplikate gefunden").isEqualTo(antwort.message());
        assertThat(vorschau.duplikateGesamt()).isZero();
        assertThat(vorschau.gruppenVonHandPruefen()).isZero();
        assertThat(vorschau.gruppen()).isEmpty();
        assertThat(antwort.geloescht()).isZero();
        assertThat(antwort.uebersprungen()).isZero();
        assertThat(antwort.gruppenBereinigt()).isZero();
        assertThat(antwort.vonHandPruefen()).isEmpty();
    }

    private void pruefeBereinigung(LieferantDokument bleibt, LieferantDokument... weg) {
        pruefeBereinigung(mock(FreigegebeneRechnungSperre.class), bleibt, weg);
    }

    /** Vorschau ändert nichts und nennt genau das, was das Löschen danach tut. */
    private void pruefeBereinigung(FreigegebeneRechnungSperre sperre, LieferantDokument bleibt,
            LieferantDokument... weg) {
        List<Long> wegIds = Stream.of(weg).map(LieferantDokument::getId).sorted().toList();
        long vorher = dokumentRepository.count();

        var vorschau = nummernDoppel(sperre).vorschau(ADMIN);

        assertThat(dokumentRepository.count()).isEqualTo(vorher);
        assertThat(vorschau.duplikateGesamt()).isEqualTo(weg.length);
        assertThat(vorschau.gruppenVonHandPruefen()).isZero();
        assertThat(vorschau.gruppen()).containsExactly(new NummernDoppelGruppeDto("RE-4711", "RECHNUNG",
                "Muster GmbH", bleibt.getId(), wegIds, weg.length + 1,
                Stream.concat(wegIds.stream(), Stream.of(bleibt.getId())).sorted().toList(), false, null));

        var antwort = nummernDoppel(sperre).loesche(ADMIN);

        assertThat(antwort.geloescht()).isEqualTo(weg.length);
        assertThat(antwort.uebersprungen()).isZero();
        assertThat(antwort.gruppenBereinigt()).isEqualTo(1);
        assertThat(antwort.vonHandPruefen()).isEmpty();
        assertThat(dokumentRepository.count()).isEqualTo(vorher - weg.length);
        assertThat(dokumentRepository.findAllById(wegIds)).isEmpty();
        assertThat(dokumentRepository.findById(bleibt.getId())).isPresent();
    }

    private void pflege(LieferantDokument beleg, Pflege pflege) {
        if (pflege == Pflege.REKLAMATION) {
            var reklamation = new LieferantReklamation();
            reklamation.setLieferant(lieferant);
            reklamation.setLieferschein(beleg);
            reklamation.setErstelltAm(LocalDateTime.of(2026, 12, 1, 8, 0));
            reklamationRepository.saveAndFlush(reklamation);
            return;
        }
        transaktion.executeWithoutResult(status -> {
            LieferantDokument geladen = lade(beleg);
            switch (pflege) {
                case BEZAHLT -> geladen.getGeschaeftsdaten().setBezahlt(true);
                case FREIGEGEBEN -> geladen.getGeschaeftsdaten().setGenehmigt(true);
                case LAGERBESTELLUNG -> geladen.getGeschaeftsdaten().setLagerbestellung(true);
                case GEPRUEFT -> geladen.getGeschaeftsdaten().alsVonHandGeprueftMarkieren();
                case SCAN -> {
                    var scan = new Beleg();
                    scan.setUploadDatum(LocalDateTime.of(2026, 12, 1, 8, 0));
                    geladen.setBeleg(belegRepository.save(scan));
                }
                default -> {
                    var anteil = new LieferantDokumentProjektAnteil();
                    anteil.setDokument(geladen);
                    anteil.setProzent(100);
                    geladen.getProjektAnteile().add(anteil);
                }
            }
        });
    }

    private boolean istGepflegt(LieferantDokument beleg, Pflege pflege) {
        return switch (pflege) {
            case BEZAHLT -> beleg.getGeschaeftsdaten().getBezahlt();
            case FREIGEGEBEN -> beleg.getGeschaeftsdaten().getGenehmigt();
            case LAGERBESTELLUNG -> beleg.getGeschaeftsdaten().getLagerbestellung();
            case GEPRUEFT -> beleg.getGeschaeftsdaten().istVonHandGeprueft();
            case PROJEKT -> beleg.getProjektAnteile().size() == 1;
            case SCAN -> beleg.getBeleg() != null;
            case REKLAMATION -> reklamationRepository.existsByLieferscheinId(beleg.getId());
        };
    }

    private EmailAttachment haengeAn(LieferantDokument beleg, String name) {
        EmailAttachment anhang = anhang(name);
        anhang.setLieferantDokument(beleg);
        return anhangRepository.saveAndFlush(anhang);
    }

    private void verknuepfe(LieferantDokument von, LieferantDokument nach) {
        transaktion.executeWithoutResult(status -> lade(von).getVerknuepfteDokumente().add(lade(nach)));
    }

    private void pruefeVerknuepft(LieferantDokument von, LieferantDokument nach) {
        transaktion.executeWithoutResult(status -> assertThat(lade(von).getVerknuepfteDokumente())
                .extracting(LieferantDokument::getId).containsExactly(nach.getId()));
    }
}
