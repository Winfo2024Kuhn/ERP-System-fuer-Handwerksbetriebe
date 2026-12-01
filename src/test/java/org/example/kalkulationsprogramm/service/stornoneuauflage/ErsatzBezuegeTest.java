package org.example.kalkulationsprogramm.service.stornoneuauflage;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentResponseDto;
import org.example.kalkulationsprogramm.repository.ErsatzBezug;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ErsatzBezuegeTest {

    private static AusgangsGeschaeftsDokumentResponseDto dto(Long id, String nummer) {
        AusgangsGeschaeftsDokumentResponseDto dto = new AusgangsGeschaeftsDokumentResponseDto();
        dto.setId(id);
        dto.setDokumentNummer(nummer);
        return dto;
    }

    @Test
    @DisplayName("Beide Richtungen: Ersatz zeigt „Ersatz für“, stornierte Rechnung „Ersetzt durch“")
    void beideRichtungen() {
        var storniert = dto(14L, "RE-2026/11/00014");
        var ersatz = dto(20L, "RE-2026/12/00020");
        var andere = dto(30L, "AB-2026/10/00003");
        List<Collection<Long>> abfragen = new ArrayList<>();

        ErsatzBezuege.ergaenze(List.of(storniert, ersatz, andere), ids -> {
            abfragen.add(ids);
            return List.of(new ErsatzBezug(20L, "RE-2026/12/00020", 14L, "RE-2026/11/00014", null));
        });

        assertThat(abfragen).singleElement().satisfies(ids -> assertThat(ids).containsExactlyInAnyOrder(14L, 20L, 30L));
        assertThat(ersatz.getErsatzFuerId()).isEqualTo(14L);
        assertThat(ersatz.getErsatzFuerNummer()).isEqualTo("RE-2026/11/00014");
        assertThat(ersatz.getErsetztDurchId()).isNull();
        assertThat(storniert.getErsetztDurchId()).isEqualTo(20L);
        assertThat(storniert.getErsetztDurchNummer()).isEqualTo("RE-2026/12/00020");
        assertThat(storniert.getErsatzFuerId()).isNull();
        assertThat(andere.getErsatzFuerId()).isNull();
        assertThat(andere.getErsetztDurchId()).isNull();
    }

    @Test
    @DisplayName("Stornorechnung zur ersetzten Rechnung zeigt ebenfalls „Ersetzt durch“ (dieselbe Abfrage)")
    void stornorechnungZeigtErsatz() {
        var stornoBeleg = dto(15L, "ST-2026/11/00015");
        var storniert = dto(14L, "RE-1");
        List<Collection<Long>> abfragen = new ArrayList<>();

        ErsatzBezuege.ergaenze(List.of(stornoBeleg, storniert), ids -> {
            abfragen.add(ids);
            return List.of(new ErsatzBezug(20L, "RE-2", 14L, "RE-1", 15L));
        });

        assertThat(abfragen).hasSize(1);
        assertThat(stornoBeleg.getErsetztDurchId()).isEqualTo(20L);
        assertThat(stornoBeleg.getErsetztDurchNummer()).isEqualTo("RE-2");
        assertThat(stornoBeleg.getErsatzFuerId()).isNull();
        assertThat(storniert.getErsetztDurchId()).isEqualTo(20L);
    }

    @Test
    @DisplayName("Kette: Ersatz, der selbst storniert und ersetzt wurde, trägt beide Bezüge")
    void kette() {
        var mitte = dto(20L, "RE-2");
        ErsatzBezuege.ergaenze(List.of(mitte), ids -> List.of(
                new ErsatzBezug(20L, "RE-2", 14L, "RE-1", null),
                new ErsatzBezug(25L, "RE-3", 20L, "RE-2", null)));

        assertThat(mitte.getErsatzFuerId()).isEqualTo(14L);
        assertThat(mitte.getErsetztDurchId()).isEqualTo(25L);
        assertThat(mitte.getErsetztDurchNummer()).isEqualTo("RE-3");
    }

    @Test
    @DisplayName("Virtuelle Mahnungen (negative IDs) und leere Listen lösen keine Abfrage aus")
    void ohneEchteIdsKeineAbfrage() {
        List<Collection<Long>> abfragen = new ArrayList<>();
        ErsatzBezuege.ergaenze(List.of(dto(-5L, "M-1"), dto(null, null)), ids -> {
            abfragen.add(ids);
            return List.of();
        });
        ErsatzBezuege.ergaenze(List.of(), ids -> {
            abfragen.add(ids);
            return List.of();
        });
        assertThat(abfragen).isEmpty();
    }

    @Test
    @DisplayName("Einzelnes Dokument: null bleibt null, sonst wie die Liste")
    void einzeln() {
        assertThat(ErsatzBezuege.ergaenze((AusgangsGeschaeftsDokumentResponseDto) null, ids -> List.of())).isNull();
        var ersatz = dto(20L, "RE-2");
        assertThat(ErsatzBezuege.ergaenze(ersatz, ids -> List.of(new ErsatzBezug(20L, "RE-2", 14L, "RE-1", null))))
                .isSameAs(ersatz);
        assertThat(ersatz.getErsatzFuerNummer()).isEqualTo("RE-1");
    }
}
