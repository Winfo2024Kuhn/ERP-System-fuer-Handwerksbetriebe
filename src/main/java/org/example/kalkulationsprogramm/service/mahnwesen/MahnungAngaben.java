package org.example.kalkulationsprogramm.service.mahnwesen;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;

/**
 * Was eine Mahnung ausmacht: angemahnte Rechnung, Stufe, Nummer, Briefdatum und neue Zahlungsfrist.
 * Gemeinsame Grundlage für Mahnlauf und Druck.
 *
 * @param perPost Brief statt E-Mail
 */
public record MahnungAngaben(ProjektGeschaeftsdokument rechnung, Mahnstufe stufe, String nummer, LocalDate datum,
        LocalDate faelligAm, long tageUeberfaellig, boolean perPost)
{
    /**
     * Angaben mit Briefdatum {@code heute}, der Frist aus den Firmeneinstellungen (mindestens 1 Tag) und
     * der festen Mahnnummer der Stufe. Die Rechnung muss ein Fälligkeitsdatum haben.
     */
    public static MahnungAngaben fuer(ProjektGeschaeftsdokument rechnung, Mahnstufe stufe, Firmeninformation firma,
            LocalDate heute)
    {
        return new MahnungAngaben(rechnung, stufe, nummer(rechnung, stufe), heute,
                heute.plusDays(Math.max(1, firma.getMahnverfahrenNeuesZahlungszielTage())),
                Math.max(1, ChronoUnit.DAYS.between(rechnung.getFaelligkeitsdatum(), heute)), false);
    }

    /** Dieselbe Mahnung als Brief: wird gedruckt und per Post verschickt statt per E-Mail. */
    public MahnungAngaben alsBrief()
    {
        return alsBrief(nummer);
    }

    /** Brief unter der Nummer, die eine schon gespeicherte Mahnung hat. */
    MahnungAngaben alsBrief(String gespeicherteNummer)
    {
        return new MahnungAngaben(rechnung, stufe, gespeicherteNummer, datum, faelligAm, tageUeberfaellig, true);
    }

    public String label()
    {
        return switch (stufe)
        {
            case ZAHLUNGSERINNERUNG -> "Zahlungserinnerung";
            case ERSTE_MAHNUNG -> "1. Mahnung";
            case ZWEITE_MAHNUNG -> "2. Mahnung";
        };
    }

    /** Name der PDF-Datei, ohne Zeichen, die in Dateinamen verboten sind. */
    public String dateiname()
    {
        return "Mahnung_" + stufe.name() + "_" + nummer.replaceAll("[\\\\/:*?\"<>|\\s]", "_") + ".pdf";
    }

    /**
     * Eindeutige Mahnnummer aus der Rechnungsnummer und einem Stufen-Suffix, z. B.
     * "RE-2026/05/0042-Z" / "-M1" / "-M2".
     */
    private static String nummer(ProjektGeschaeftsdokument rechnung, Mahnstufe stufe)
    {
        String suffix = switch (stufe)
        {
            case ZAHLUNGSERINNERUNG -> "-Z";
            case ERSTE_MAHNUNG -> "-M1";
            case ZWEITE_MAHNUNG -> "-M2";
        };
        return MahnPlatzhalter.nullSafe(rechnung.getDokumentid()) + suffix;
    }
}
