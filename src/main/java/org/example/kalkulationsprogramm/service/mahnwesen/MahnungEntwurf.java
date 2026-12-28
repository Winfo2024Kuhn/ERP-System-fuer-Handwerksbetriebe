package org.example.kalkulationsprogramm.service.mahnwesen;

import java.util.Map;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.service.leistungsdatum.Leistungszeitraum;
import org.example.kalkulationsprogramm.service.steuer.DokumentSteuer;

/**
 * Mahnung samt Ausgangsdokument der angemahnten Rechnung (Altrechnungen haben keins, dann {@code null}) und
 * Platzhalter-Werten. Baut {@link MahnungPdfBau#entwurf}; Mail und PDF nutzen denselben Entwurf.
 */
public record MahnungEntwurf(MahnungAngaben angaben, AusgangsGeschaeftsDokument angemahnt,
        Map<String, String> platzhalter)
{
    Leistungszeitraum leistung()
    {
        return leistungVon(angemahnt);
    }

    /** Altrechnungen ohne Ausgangsdokument sind immer regelbesteuert. */
    DokumentSteuer steuer()
    {
        return angemahnt != null ? DokumentSteuer.aus(angemahnt) : DokumentSteuer.fuer(Steuerart.REGEL);
    }

    static Leistungszeitraum leistungVon(AusgangsGeschaeftsDokument angemahnt)
    {
        return angemahnt != null ? Leistungszeitraum.von(angemahnt) : Leistungszeitraum.LEER;
    }
}
