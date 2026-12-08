package org.example.kalkulationsprogramm.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Setter
@Getter
@Entity
public class Abteilung {

    @Column(nullable = false)
    private Boolean darfMonatAbschliessen = false;
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    @OneToMany(mappedBy = "abteilung", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Arbeitsgang> arbeitsgaenge = new ArrayList<>();

    /**
     * Darf Eingangsrechnungen sehen und genehmigen (Büro-Rolle).
     * Wenn true: sieht ALLE offenen Rechnungen und darf genehmigen.
     */
    @Column(nullable = false)
    private Boolean darfRechnungenGenehmigen = false;

    /**
     * Darf genehmigte Eingangsrechnungen sehen (Buchhaltungs-Rolle).
     * Wenn true (und darfRechnungenGenehmigen=false): sieht NUR genehmigte Rechnungen.
     */
    @Column(nullable = false)
    private Boolean darfRechnungenSehen = false;

    /**
     * Steuert, ob Mitarbeiter dieser Abteilung eine Push-Benachrichtigung
     * bekommen, sobald ein Kunde ein Dokument digital annimmt
     * ("Angebot angenommen", "Auftragsbestätigung angenommen").
     */
    @Column(nullable = false)
    private Boolean darfFreigabeAnnahmePushen = true;

    /**
     * Steuert, ob Mitarbeiter dieser Abteilung eine Push-Benachrichtigung
     * auf dem Handy-Sperrbildschirm bekommen, sobald über das öffentliche
     * Webseiten-Funnel-Formular eine neue Anfrage eingegangen ist.
     */
    @Column(nullable = false)
    private Boolean darfWebseitenAnfragenPushen = true;

    /**
     * Darf Anrufliste und Anrufbeantworter sehen und bekommt das Anruf-Fenster,
     * wenn die Geschäftsnummer klingelt. Standard: aus (Datenschutz).
     */
    @Column(nullable = false)
    private Boolean darfTelefonSehen = false;

    /**
     * Mitarbeiter dieser Abteilung sehen am PC den Menü-Bereich „Zeiterfassung“.
     * Administratoren und die Geschäftsführung sehen ihn immer. Am selben Recht
     * hängt, wer am PC Krankheit anderer Mitarbeiter sieht. Standard: aus
     * (Datenschutz) – der Admin hakt gezielt an.
     */
    @Column(nullable = false)
    private Boolean darfZeiterfassungSehen = false;

    /**
     * Mitarbeiter dieser Abteilung sehen am PC den ganzen Reiter „Finanzen & Controlling“
     * (Offene Posten, Rechnungen, Belege & Kasse, Mietabrechnung, Erfolgsanalyse, Kostenstellen,
     * feste Kosten). Administratoren und die Geschäftsführung sehen ihn immer. Das Backend sperrt
     * die Daten ohne dieses Recht ({@code config.FinanzenZugriffInterceptor}). Standard: aus.
     */
    @Column(nullable = false)
    private Boolean darfFinanzenSehen = false;

    /**
     * Mitarbeiter dieser Abteilung sehen und ändern Löhne wie Admins und die Geschäftsführung
     * (Lohnabrechnungen, Lohnfelder und Stundenlohn-Verlauf der Mitarbeiter, Lohnkosten der
     * Erfolgsanalyse) – Prüfung nur über {@code service.lohn.LohnZugriff}. Lohn-Stammdaten der Firma und
     * BG-Bescheide bleiben Admin-Sache.
     * Standard: aus (Datenschutz) – der Inhaber hakt gezielt an.
     */
    @Column(nullable = false)
    private Boolean darfLohnSehen = false;

    /**
     * Mitarbeiter dieser Abteilung dürfen die Aufschläge auf den Einkaufspreis einstellen (allgemein und je Kategorie).
     * Administratoren dürfen es immer.
     */
    @Column(nullable = false)
    private Boolean darfAufschlaegeAendern = false;

    /**
     * Mitarbeiter dieser Abteilung dürfen Kostenstellen anlegen, ändern, löschen und wiederherstellen.
     * Administratoren dürfen es immer.
     */
    @Column(nullable = false)
    private Boolean darfKostenstellenVerwalten = false;
}
