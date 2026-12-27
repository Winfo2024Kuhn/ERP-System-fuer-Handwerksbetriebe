package org.example.kalkulationsprogramm.repository;

import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Kunde;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface KundeRepository extends JpaRepository<Kunde, Long>, JpaSpecificationExecutor<Kunde>
{
    Optional<Kunde> findByKundennummerIgnoreCase(String kundennummer);

    @Query("SELECT k.kundennummer FROM Kunde k WHERE k.kundennummer IS NOT NULL")
    List<String> findAlleKundennummern();

    /**
     * Groesste rein numerische Kundennummer. Bewusst in Java statt per
     * "CAST(... AS UNSIGNED)": das gibt es nur in MySQL, und auf PostgreSQL
     * wuerde ein Cast an Nummern wie "K-100" scheitern. Nicht-numerische
     * Nummern zaehlen wie bisher nicht mit.
     */
    default Optional<String> findMaxKundennummer() {
        return findAlleKundennummern().stream()
                .map(String::trim)
                .filter(nummer -> !nummer.isEmpty() && nummer.length() <= 18 && nummer.chars().allMatch(Character::isDigit))
                .max(java.util.Comparator.comparingLong(Long::parseLong));
    }

    /**
     * Sucht Kunden nach Name, Hauptansprechpartner, Kundennummer oder eigener E-Mail. Alle Ansprechpartner mit
     * E-Mail findet {@code KundeAnsprechpartnerRepository#sucheKontakte}.
     */
    @Query("SELECT DISTINCT k FROM Kunde k LEFT JOIN k.kundenEmails e " +
           "WHERE LOWER(k.name) LIKE LOWER(CONCAT('%', :query, '%')) " +
           "OR LOWER(k.ansprechspartner) LIKE LOWER(CONCAT('%', :query, '%')) " +
           "OR LOWER(k.kundennummer) LIKE LOWER(CONCAT('%', :query, '%')) " +
           "OR LOWER(e) LIKE LOWER(CONCAT('%', :query, '%'))")
    List<Kunde> searchByNameOrAnsprechpartnerOrEmail(@Param("query") String query);

    /** Lädt einen Kunden und sperrt seine Zeile bis zum Ende der Transaktion (Pflege der Ansprechpartner). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT k FROM Kunde k WHERE k.id = :id")
    Optional<Kunde> findeZumAendern(@Param("id") Long id);

    /** Genau diese Adresse steht beim Kunden selbst oder bei einem seiner Ansprechpartner. */
    String HAT_ADRESSE = "(EXISTS (SELECT 1 FROM Kunde m JOIN m.kundenEmails e WHERE m = k AND LOWER(e) = LOWER(:email)) "
            + "OR EXISTS (SELECT 1 FROM KundeAnsprechpartner a WHERE a.kunde = k AND LOWER(a.email) = LOWER(:email)))";

    /**
     * Prüft, ob eine E-Mail-Adresse bei einem Kunden oder einem seiner Ansprechpartner hinterlegt ist.
     */
    @Query("SELECT COUNT(k) > 0 FROM Kunde k WHERE " + HAT_ADRESSE)
    boolean existsByKundenEmail(@Param("email") String email);

    /**
     * Findet Kunden, die diese E-Mail-Adresse hinterlegt haben – bei sich selbst oder bei einem Ansprechpartner.
     */
    @Query("SELECT k FROM Kunde k WHERE " + HAT_ADRESSE + " ORDER BY k.id")
    List<Kunde> findByKundenEmailIgnoreCase(@Param("email") String email);

    /**
     * Kunden zu mehreren Adressen (kleingeschrieben, eigene oder die eines Ansprechpartners) samt allen eigenen
     * Adressen in einer Abfrage.
     */
    @Query("SELECT DISTINCT k FROM Kunde k LEFT JOIN FETCH k.kundenEmails "
            + "WHERE k.id IN (SELECT m.id FROM Kunde m JOIN m.kundenEmails e WHERE LOWER(e) IN :adressen) "
            + "OR k.id IN (SELECT a.kunde.id FROM KundeAnsprechpartner a WHERE LOWER(a.email) IN :adressen)")
    List<Kunde> findeZuAdressen(@Param("adressen") java.util.Collection<String> adressen);

    /**
     * Sucht potenzielle Duplikate über mehrere Felder gleichzeitig.
     * Liefert alle Kunden, die in mindestens einem der angegebenen Felder mit den
     * übergebenen Werten übereinstimmen. Die Werte sind bereits normalisiert
     * (E-Mail/Name lowercase, Telefon nur Ziffern).
     *
     * <p>{@code telefonDigits} und {@code mobilDigits} werden gegen einen
     * SQL-seitig normalisierten Vergleichsstring geprüft (alle Nicht-Ziffern raus,
     * mit führender 0 statt +49 / 0049). Nullwerte überspringen die jeweilige Bedingung.
     */
    @Query("SELECT DISTINCT k FROM Kunde k LEFT JOIN k.kundenEmails e WHERE " +
           "(:email IS NOT NULL AND LOWER(e) = :email) OR " +
           "(:telefonDigits IS NOT NULL AND k.telefon IS NOT NULL AND " +
           "  REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(k.telefon, ' ', ''), '-', ''), '/', ''), '(', ''), ')', ''), '.', ''), '+49', '0'), '0049', '0'), '+', '') = :telefonDigits) OR " +
           "(:mobilDigits IS NOT NULL AND k.mobiltelefon IS NOT NULL AND " +
           "  REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(k.mobiltelefon, ' ', ''), '-', ''), '/', ''), '(', ''), ')', ''), '.', ''), '+49', '0'), '0049', '0'), '+', '') = :mobilDigits) OR " +
           "(:name IS NOT NULL AND :plz IS NOT NULL AND LOWER(k.name) = :name AND k.plz = :plz) OR " +
           "(:name IS NOT NULL AND :strasse IS NOT NULL AND LOWER(k.name) = :name AND " +
           "  REPLACE(REPLACE(LOWER(k.strasse), 'straße', 'str.'), 'strasse', 'str.') = :strasse)")
    List<Kunde> findePotenzielleDuplikate(@Param("email") String emailLower,
                                          @Param("telefonDigits") String telefonDigits,
                                          @Param("mobilDigits") String mobilDigits,
                                          @Param("name") String nameLower,
                                          @Param("plz") String plz,
                                          @Param("strasse") String strasseLower);

    /**
     * Schlanke Zeilen für das Rufnummern-Verzeichnis der Telefon-Zuordnung:
     * [id, name, kundennummer, ort, telefon, mobiltelefon].
     */
    @Query("SELECT k.id, k.name, k.kundennummer, k.ort, k.telefon, k.mobiltelefon FROM Kunde k "
            + "WHERE (k.telefon IS NOT NULL AND k.telefon <> '') OR (k.mobiltelefon IS NOT NULL AND k.mobiltelefon <> '')")
    List<Object[]> findeTelefonverzeichnis();

    /**
     * Kunden für das FRITZ!Box-Telefonbuch: ohne gesperrte und anonymisierte, nur mit Nummer.
     * Je Zeile {@code [id, name, anrede, telefon, mobiltelefon]}.
     */
    @Query("SELECT k.id, k.name, k.anrede, k.telefon, k.mobiltelefon FROM Kunde k "
            + "WHERE k.anonymisiertAm IS NULL AND k.gesperrtAm IS NULL "
            + "AND ((k.telefon IS NOT NULL AND k.telefon <> '') OR (k.mobiltelefon IS NOT NULL AND k.mobiltelefon <> ''))")
    List<Object[]> findeFuerTelefonbuch();
}
