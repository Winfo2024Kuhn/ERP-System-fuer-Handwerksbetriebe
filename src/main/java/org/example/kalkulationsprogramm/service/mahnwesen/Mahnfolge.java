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
     * Ermittelt die nächste fällige Mahnstufe. Die Stufen folgen in fester Reihenfolge
     * (Zahlungserinnerung → 1. Mahnung → 2. Mahnung):
     *
     * <ul>
     *   <li><strong>Zahlungserinnerung</strong>: sobald die Rechnung {@code tageBisZahlungserinnerung} Tage
     *       überfällig ist.</li>
     *   <li><strong>1. und 2. Mahnung</strong>: frühestens am Tag nach Ablauf der Frist auf dem vorigen
     *       Schreiben. Endet sie am 8., folgt die nächste Stufe ab dem 9.</li>
     * </ul>
     *
     * <p>Bei einer Mahnung per Post läuft die Frist ab dem Druck. Ist die Vorstufe weder gedruckt noch gemailt, folgt
     * keine höhere Stufe – der Kunde hat den Brief ja noch nicht.</p>
     *
     * <p>Damit folgen die Stufen auch bei einer schon lange überfälligen Rechnung nie im Tagesabstand
     * aufeinander.</p>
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
            return istFristAbgelaufen(rechnung, Mahnstufe.ZAHLUNGSERINNERUNG, firma, heute)
                    ? Mahnstufe.ERSTE_MAHNUNG
                    : null;
        }
        if (!bereits.contains(Mahnstufe.ZWEITE_MAHNUNG))
        {
            return istFristAbgelaufen(rechnung, Mahnstufe.ERSTE_MAHNUNG, firma, heute)
                    ? Mahnstufe.ZWEITE_MAHNUNG
                    : null;
        }
        return null;
    }

    /** Ist die Frist auf allen Schreiben dieser Stufe vorbei? Der letzte Tag der Frist gehört noch dem Kunden. */
    private static boolean istFristAbgelaufen(ProjektGeschaeftsdokument rechnung, Mahnstufe stufe,
            Firmeninformation firma, LocalDate heute)
    {
        if (wartetAufDruck(rechnung, stufe)) return false;
        int fristTage = firma.mahnfristTage(stufe);
        return rechnung.getMahnungen().stream()
                .filter(m -> m.getMahnstufe() == stufe)
                .allMatch(m -> heute.isAfter(fristende(m, fristTage, heute)));
    }

    /** Liegt unter der Rechnung noch ein Brief dieser Stufe, den niemand gedruckt (oder gemailt) hat? */
    private static boolean wartetAufDruck(ProjektGeschaeftsdokument rechnung, Mahnstufe stufe)
    {
        return rechnung.getMahnungen().stream().anyMatch(m -> m.getMahnstufe() == stufe && m.isPerPost()
                && m.getGedrucktAm() == null && m.getEmailVersandDatum() == null);
    }

    /**
     * Das spätere von: Versand bzw. Druck plus eingestellte Frist und dem Datum, das dem Kunden genannt wurde. So
     * überholt keine Mahnung die Frist auf dem vorigen Schreiben, auch wenn die Einstellung inzwischen kürzer ist.
     */
    private static LocalDate fristende(ProjektGeschaeftsdokument mahnung, int fristTage, LocalDate heute)
    {
        LocalDate eingestellt = datumDesMahnDokuments(mahnung, heute).plusDays(fristTage);
        LocalDate genannt = mahnung.getFaelligkeitsdatum();
        return genannt != null && genannt.isAfter(eingestellt) ? genannt : eingestellt;
    }

    /**
     * Wann das Schreiben hinausging: {@code gedrucktAm} (nur per Post) → {@code emailVersandDatum} →
     * {@code rechnungsdatum} → {@code uploadDatum}. Ist alles leer, gilt es als heute verschickt, also keine
     * höhere Stufe am selben Tag.
     */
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
