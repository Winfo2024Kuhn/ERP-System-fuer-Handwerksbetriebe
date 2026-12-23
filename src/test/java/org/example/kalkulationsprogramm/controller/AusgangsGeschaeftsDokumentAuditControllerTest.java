package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentAudit;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentAuditAktion;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentAuditRepository;
import org.junit.jupiter.api.Test;

/** CSV des Prüfprotokolls: Die Steuerart steht als letzte Spalte, die alten Spalten bleiben, wo sie waren. */
class AusgangsGeschaeftsDokumentAuditControllerTest {

    @Test
    void csvNenntDieSteuerartJeEintrag() {
        AusgangsGeschaeftsDokumentAuditRepository audit = mock(AusgangsGeschaeftsDokumentAuditRepository.class);
        when(audit.findByGeaendertAmBetweenOrderByChainIndexAsc(any(), any()))
                .thenReturn(List.of(eintrag(Steuerart.REGEL), eintrag(Steuerart.KLEINUNTERNEHMER)));

        String csv = new AusgangsGeschaeftsDokumentAuditController(audit, null, null, null)
                .exportCsv("2026-12-01", "2026-12-31").getBody();

        List<String> zeilen = csv.lines().toList();
        assertThat(zeilen.getFirst()).startsWith("ChainIndex;Zeitpunkt;").endsWith(";EntryHash;Steuerart");
        assertThat(zeilen.get(1)).endsWith(";REGEL");
        assertThat(zeilen.get(2)).endsWith(";KLEINUNTERNEHMER");
        int spalten = zeilen.getFirst().split(";", -1).length;
        assertThat(zeilen).allSatisfy(zeile -> assertThat(zeile.split(";", -1)).hasSize(spalten));
    }

    private static AusgangsGeschaeftsDokumentAudit eintrag(Steuerart art) {
        AusgangsGeschaeftsDokumentAudit eintrag = new AusgangsGeschaeftsDokumentAudit();
        eintrag.setGeaendertAm(LocalDateTime.of(2026, 12, 5, 10, 0));
        eintrag.setAktion(AusgangsGeschaeftsDokumentAuditAktion.values()[0]);
        eintrag.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        eintrag.setDokumentNummer("RE-2026-1");
        eintrag.setSteuerart(art);
        return eintrag;
    }
}
