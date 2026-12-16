package org.example.kalkulationsprogramm.service.baustellenblatt;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.util.DruckTextBegrenzung;

/**
 * Die fertigen Kopfangaben eines Baustellenblatts, so wie sie gedruckt werden. Reine Klasse ohne
 * Spring: Freitexte sind einzeilig und gekürzt ({@link DruckTextBegrenzung}), leere Werte stehen
 * als „–“ da, damit man sie auf der Baustelle von Hand eintragen kann.
 *
 * <p>Adresse = Baustellen-Adresse des Projekts bzw. der Anfrage; ist sie leer, die Adresse des
 * Kunden. Bei der Anfrage steht statt der Auftragsnummer „Anfrage: Nr. &lt;id&gt;“.</p>
 *
 * @param nummerLabel „Auftragsnummer“ (Projekt) oder „Anfrage“
 * @param druckdatum  Datum im Format {@code dd.MM.yyyy}
 */
public record BaustellenblattDaten(String projekt, String nummerLabel, String nummer, String kunde,
        String adresse, String kundennummer, String druckdatum) {

    /** Platzhalter für leere Werte. */
    public static final String LEER = "–";
    /** Höchstlänge eines Werts im Blatt (Zeichen, inklusive „…“). */
    public static final int MAX_ZEICHEN = 120;

    private static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    public static BaustellenblattDaten ausProjekt(Projekt projekt, LocalDate heute) {
        Kunde kunde = projekt.getKundenId();
        String adresse = adresse(projekt.getStrasse(), projekt.getPlz(), projekt.getOrt());
        return new BaustellenblattDaten(
                wert(projekt.getBauvorhaben()),
                "Auftragsnummer",
                wert(projekt.getAuftragsnummer()),
                wert(kunde == null ? null : kunde.getName()),
                wert(adresse != null ? adresse : kundenAdresse(kunde)),
                wert(kunde == null ? null : kunde.getKundennummer()),
                heute.format(DATUM));
    }

    public static BaustellenblattDaten ausAnfrage(Anfrage anfrage, LocalDate heute) {
        Kunde kunde = anfrage.getKunde();
        String adresse = adresse(anfrage.getProjektStrasse(), anfrage.getProjektPlz(), anfrage.getProjektOrt());
        return new BaustellenblattDaten(
                wert(anfrage.getBauvorhaben()),
                "Anfrage",
                anfrage.getId() == null ? LEER : "Nr. " + anfrage.getId(),
                wert(kunde == null ? null : kunde.getName()),
                wert(adresse != null ? adresse : kundenAdresse(kunde)),
                wert(kunde == null ? null : kunde.getKundennummer()),
                heute.format(DATUM));
    }

    private static String kundenAdresse(Kunde kunde) {
        return kunde == null ? null : adresse(kunde.getStrasse(), kunde.getPlz(), kunde.getOrt());
    }

    /** „Straße, PLZ Ort“ ohne leere Teile; {@code null}, wenn alles leer ist. */
    private static String adresse(String strasse, String plz, String ort) {
        List<String> teile = new ArrayList<>(2);
        String strasseText = bereinigt(strasse);
        if (strasseText != null) {
            teile.add(strasseText);
        }
        String plzOrt = bereinigt(String.join(" ", nichtNull(plz), nichtNull(ort)));
        if (plzOrt != null) {
            teile.add(plzOrt);
        }
        return teile.isEmpty() ? null : String.join(", ", teile);
    }

    private static String wert(String text) {
        String bereinigt = DruckTextBegrenzung.begrenze(text, MAX_ZEICHEN);
        return bereinigt == null ? LEER : bereinigt;
    }

    private static String bereinigt(String text) {
        return DruckTextBegrenzung.begrenze(text, MAX_ZEICHEN);
    }

    private static String nichtNull(String text) {
        return text == null ? "" : text.strip();
    }
}
