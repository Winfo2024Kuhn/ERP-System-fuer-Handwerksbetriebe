package org.example.kalkulationsprogramm.dto.Anfrage;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Notiz im Tagebuch einer Anfrage; beim Anlegen und Ändern zugleich die Eingabe. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AnfrageNotizDto {
    private Long id;
    private String notiz;
    private String erstelltAm;
    private Long mitarbeiterId;
    private String mitarbeiterVorname;
    private String mitarbeiterNachname;
    private boolean mobileSichtbar;
    private boolean nurFuerErsteller;
    private boolean canEdit;
    private List<AnfrageNotizBildDto> bilder;
}
