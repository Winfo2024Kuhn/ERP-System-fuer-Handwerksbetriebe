package org.example.kalkulationsprogramm.service.steuer;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.dto.Anfrage.AnfrageResponseDto;
import org.example.kalkulationsprogramm.dto.Projekt.ProjektResponseDto;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.PreisDokumentZeile;
import org.example.kalkulationsprogramm.service.projektpreis.NettoAusDokumenten;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/**
 * Nettopreise von Projekten und Anfragen. Dort steht nur der Bruttopreis; das Netto kommt aus den
 * Dokumenten, die ihn bestimmen ({@link NettoAusDokumenten}). Lädt sie immer gesammelt für eine
 * ganze Liste (eine Abfrage, kein N+1).
 */
@Service
@RequiredArgsConstructor
public class Nettopreise {

    private final AusgangsGeschaeftsDokumentRepository dokumentRepository;
    private final SteuerartErmittlung steuerartErmittlung;

    /** Setzt {@code nettoPreis}; ohne Bruttopreis bleibt er leer. */
    public void ergaenzeProjekte(Collection<ProjektResponseDto> projekte) {
        List<ProjektResponseDto> mitPreis = projekte.stream().filter(p -> p.getBruttoPreis() != null).toList();
        if (mitPreis.isEmpty()) {
            return;
        }
        ProjektNettopreise netto = fuerProjekte(mitPreis.stream().map(ProjektResponseDto::getId).toList());
        mitPreis.forEach(p -> p.setNettoPreis(netto.fuer(p.getId(), p.getBruttoPreis())));
    }

    /** Setzt {@code betragNetto}; ohne Betrag bleibt er leer. */
    public void ergaenzeAnfragen(Collection<AnfrageResponseDto> anfragen) {
        List<AnfrageResponseDto> mitPreis = anfragen.stream().filter(a -> a.getBetrag() != null).toList();
        if (mitPreis.isEmpty()) {
            return;
        }
        Map<Long, List<AusgangsGeschaeftsDokument>> dokumente = lade(
                mitPreis.stream().map(AnfrageResponseDto::getId).toList(),
                dokumentRepository::findePreisDokumenteJeAnfrage);
        BigDecimal firmensatz = steuerartErmittlung.aktuell().getSatz();
        mitPreis.forEach(a -> a.setBetragNetto(NettoAusDokumenten.anfrage(a.getBetrag(),
                dokumente.getOrDefault(a.getId(), List.of()), firmensatz)));
    }

    /** Nettorechner für viele Projekte auf einmal; IDs dürfen {@code null} und doppelt sein. */
    public ProjektNettopreise fuerProjekte(Collection<Long> projektIds) {
        return new ProjektNettopreise(lade(projektIds, dokumentRepository::findePreisDokumenteJeProjekt),
                steuerartErmittlung.aktuell().getSatz());
    }

    private static Map<Long, List<AusgangsGeschaeftsDokument>> lade(Collection<Long> ids,
            Function<Collection<Long>, List<PreisDokumentZeile>> abfrage) {
        List<Long> gesucht = ids.stream().filter(Objects::nonNull).distinct().toList();
        return gesucht.isEmpty() ? Map.of() : alsDokumente(abfrage.apply(gesucht));
    }

    /**
     * Macht aus den Zeilen lose Dokumente, damit dieselben Preisregeln gelten wie beim Speichern des
     * Bruttopreises. Sie hängen an keiner Datenbank-Sitzung und werden nie gespeichert.
     */
    private static Map<Long, List<AusgangsGeschaeftsDokument>> alsDokumente(List<PreisDokumentZeile> zeilen) {
        Map<Long, AusgangsGeschaeftsDokument> jeId = new HashMap<>();
        zeilen.forEach(zeile -> jeId.put(zeile.id(), alsDokument(zeile)));
        for (PreisDokumentZeile zeile : zeilen) {
            if (zeile.vorgaengerId() != null) {
                AusgangsGeschaeftsDokument vorgaenger = jeId.get(zeile.vorgaengerId());
                jeId.get(zeile.id()).setVorgaenger(vorgaenger != null ? vorgaenger : fremderVorgaenger(zeile));
            }
        }
        return zeilen.stream().collect(Collectors.groupingBy(PreisDokumentZeile::bezugId,
                Collectors.mapping(zeile -> jeId.get(zeile.id()), Collectors.toList())));
    }

    private static AusgangsGeschaeftsDokument alsDokument(PreisDokumentZeile zeile) {
        AusgangsGeschaeftsDokument dokument = new AusgangsGeschaeftsDokument();
        dokument.setId(zeile.id());
        dokument.setTyp(zeile.typ());
        dokument.setStorniert(zeile.storniert());
        dokument.setGebucht(zeile.gebucht());
        dokument.setVersandDatum(zeile.versandDatum());
        dokument.setBetragNetto(zeile.betragNetto());
        dokument.setBetragBrutto(zeile.betragBrutto());
        dokument.wendeSteuerAn(zeile.steuerart(), zeile.mwstSatz());
        dokument.setPositionenJson(zeile.positionenJson());
        return dokument;
    }

    /** Vorgänger außerhalb der geladenen Liste, z. B. ein Angebot, das nur an der Anfrage hängt. */
    private static AusgangsGeschaeftsDokument fremderVorgaenger(PreisDokumentZeile zeile) {
        AusgangsGeschaeftsDokument vorgaenger = new AusgangsGeschaeftsDokument();
        vorgaenger.setId(zeile.vorgaengerId());
        vorgaenger.setTyp(zeile.vorgaengerTyp());
        return vorgaenger;
    }
}
