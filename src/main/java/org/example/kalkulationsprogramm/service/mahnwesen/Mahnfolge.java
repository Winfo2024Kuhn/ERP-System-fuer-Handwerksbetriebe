package org.example.kalkulationsprogramm.service.mahnwesen;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;

/** Welche Mahnstufe ist als Nächstes dran, und ab wann? Rein, ohne Spring und Datenbank. */
public final class Mahnfolge
{
    private Mahnfolge() {}

    /**
     * Ermittelt die naechste faellige Mahnstufe. Stufen werden in fester
     * Reihenfolge eskaliert (Zahlungserinnerung → 1. Mahnung → 2. Mahnung)
     * mit garantierten Abstaenden:
     *
     * <ul>
     *   <li><strong>Zahlungserinnerung</strong>: faellig, sobald die Rechnung
     *       {@code tageBisZahlungserinnerung} Tage ueberfaellig ist.</li>
     *   <li><strong>1. Mahnung</strong>: fruehestens
     *       {@code tageBisErsteMahnung} Tage nach dem Versand der
     *       Zahlungserinnerung.</li>
     *   <li><strong>2. Mahnung</strong>: fruehestens
     *       {@code tageBisZweiteMahnung} Tage nach dem Versand der
     *       1. Mahnung.</li>
     * </ul>
     *
     * <p>Bei einer Mahnung per Post zählt statt des Versands der Druck. Ist die Vorstufe noch nicht
     * gedruckt, folgt keine höhere Stufe – der Kunde hat den Brief ja noch nicht.</p>
     *
     * <p>Damit folgen die Stufen auch bei einer bei Aktivierung schon lange
     * ueberfaelligen Rechnung nicht im Tagesabstand aufeinander.</p>
     */
    public static Mahnstufe naechsteStufe(ProjektGeschaeftsdokument rechnung, Firmeninformation firma,
            long tageUeberfaellig, LocalDate heute)
    {
        Set<Mahnstufe> bereits = vorhandeneStufen(rechnung);

        if (!bereits.contains(Mahnstufe.ZAHLUNGSERINNERUNG))
        {
            return tageUeberfaellig >= firma.getTageBisZahlungserinnerung()
                    ? Mahnstufe.ZAHLUNGSERINNERUNG
                    : null;
        }
        if (!bereits.contains(Mahnstufe.ERSTE_MAHNUNG))
        {
            return istAbstandSeitVorstufeErreicht(rechnung, Mahnstufe.ZAHLUNGSERINNERUNG,
                    firma.getTageBisErsteMahnung(), heute)
                    ? Mahnstufe.ERSTE_MAHNUNG
                    : null;
        }
        if (!bereits.contains(Mahnstufe.ZWEITE_MAHNUNG))
        {
            return istAbstandSeitVorstufeErreicht(rechnung, Mahnstufe.ERSTE_MAHNUNG,
                    firma.getTageBisZweiteMahnung(), heute)
                    ? Mahnstufe.ZWEITE_MAHNUNG
                    : null;
        }
        return null;
    }

    /**
     * {@code true}, wenn seit dem Datum der bereits versendeten Vorstufe
     * mindestens {@code abstandTage} Tage vergangen sind. Der Abstand wird
     * auf mindestens 1 geklemmt, damit nie am selben Tag eskaliert wird.
     */
    private static boolean istAbstandSeitVorstufeErreicht(ProjektGeschaeftsdokument rechnung,
            Mahnstufe vorstufe,
            int abstandTage,
            LocalDate heute)
    {
        if (wartetAufDruck(rechnung, vorstufe)) return false;
        LocalDate vorstufenDatum = datumDerStufe(rechnung, vorstufe, heute);
        return !heute.isBefore(vorstufenDatum.plusDays(Math.max(1, abstandTage)));
    }

    /** Liegt unter der Rechnung noch ein Brief dieser Stufe, den niemand gedruckt (oder gemailt) hat? */
    private static boolean wartetAufDruck(ProjektGeschaeftsdokument rechnung, Mahnstufe stufe)
    {
        return rechnung.getMahnungen().stream().anyMatch(m -> m.getMahnstufe() == stufe && m.isPerPost()
                && m.getGedrucktAm() == null && m.getEmailVersandDatum() == null);
    }

    /**
     * Datum, an dem die uebergebene Mahnstufe versendet wurde. Existieren
     * mehrere Mahn-Dokumente derselben Stufe (z.B. manuell erstellte neben
     * automatisch versendeten — die Listen-Reihenfolge aus der DB ist dabei
     * zufaellig), zaehlt konservativ das SPAETESTE Datum. Fallback-Kette pro
     * Mahn-Dokument: {@code gedrucktAm} (nur per Post) → {@code emailVersandDatum} → {@code rechnungsdatum} →
     * {@code uploadDatum}. Ist alles {@code null} (oder das Mahn-Dokument
     * unauffindbar), gilt die Stufe als heute versendet — Ergebnis: keine
     * Eskalation am selben Tag.
     */
    private static LocalDate datumDerStufe(ProjektGeschaeftsdokument rechnung,
            Mahnstufe stufe,
            LocalDate heute)
    {
        if (rechnung.getMahnungen() == null) return heute;
        LocalDate spaetestes = null;
        for (ProjektGeschaeftsdokument mahnung : rechnung.getMahnungen())
        {
            if (mahnung.getMahnstufe() != stufe) continue;
            LocalDate datum = datumDesMahnDokuments(mahnung, heute);
            if (spaetestes == null || datum.isAfter(spaetestes)) spaetestes = datum;
        }
        return spaetestes != null ? spaetestes : heute;
    }

    /** Fallback-Kette fuer das Versanddatum eines einzelnen Mahn-Dokuments. */
    private static LocalDate datumDesMahnDokuments(ProjektGeschaeftsdokument mahnung, LocalDate heute)
    {
        if (mahnung.isPerPost() && mahnung.getGedrucktAm() != null) return mahnung.getGedrucktAm();
        if (mahnung.getEmailVersandDatum() != null) return mahnung.getEmailVersandDatum();
        if (mahnung.getRechnungsdatum() != null) return mahnung.getRechnungsdatum();
        if (mahnung.getUploadDatum() != null) return mahnung.getUploadDatum();
        return heute;
    }

    private static Set<Mahnstufe> vorhandeneStufen(ProjektGeschaeftsdokument rechnung)
    {
        if (rechnung.getMahnungen() == null || rechnung.getMahnungen().isEmpty())
        {
            return EnumSet.noneOf(Mahnstufe.class);
        }
        Set<Mahnstufe> result = EnumSet.noneOf(Mahnstufe.class);
        for (ProjektGeschaeftsdokument m : rechnung.getMahnungen())
        {
            if (m.getMahnstufe() != null) result.add(m.getMahnstufe());
        }
        return result;
    }
}
