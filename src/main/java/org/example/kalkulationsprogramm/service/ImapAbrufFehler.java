package org.example.kalkulationsprogramm.service;

import jakarta.mail.Folder;
import jakarta.mail.internet.AddressException;

/**
 * Fehler beim Abruf über IMAP einordnen: verständlicher Text für den Abruf-Status, kurze
 * Log-Zeile ohne Personendaten, vorübergehende Störung (Datenbank kurz weg) und getrennte
 * Verbindung. Genutzt vom Abruf ({@link EmailImportService}) und vom Spam-Abgleich auf dem Server.
 * Rein, ohne Spring.
 */
public final class ImapAbrufFehler {

    private ImapAbrufFehler() {
    }

    /** Verständlicher Text für den Abruf-Status in den Einstellungen – ohne Adressen oder Inhalte. */
    static String abrufFehlerText(Exception e) {
        Throwable t = e;
        while (t != null) {
            if (t instanceof jakarta.mail.AuthenticationFailedException) {
                return "Anmeldung fehlgeschlagen – bitte Passwort und Anmeldename prüfen.";
            }
            if (t instanceof java.net.UnknownHostException) {
                return "Server nicht gefunden – bitte den Namen des Posteingangs-Servers prüfen.";
            }
            if (t instanceof java.net.SocketTimeoutException || t instanceof java.net.ConnectException) {
                return "Server nicht erreichbar – bitte Server und Port prüfen.";
            }
            t = t.getCause();
        }
        return "Abruf fehlgeschlagen – bitte die Verbindung testen.";
    }

    /** Störung, die von selbst wieder verschwindet – kein Fehler der Nachricht selbst. */
    static boolean istVoruebergehend(Throwable e) {
        Throwable t = e;
        for (int tiefe = 0; tiefe < 20 && t != null; tiefe++) {
            if (t instanceof org.springframework.dao.TransientDataAccessException
                    || t instanceof org.springframework.dao.RecoverableDataAccessException
                    || t instanceof org.springframework.dao.DataAccessResourceFailureException
                    || t instanceof org.springframework.transaction.CannotCreateTransactionException
                    || t instanceof java.sql.SQLTransientException
                    || t instanceof java.sql.SQLRecoverableException) {
                return true;
            }
            t = t.getCause();
        }
        return false;
    }

    /**
     * Fehler fürs Log: Art des Fehlers plus erste Zeile der eigentlichen Ursache.
     * Nur die erste Zeile, weil PostgreSQL in den Folgezeilen ("Detail: Key …")
     * die betroffenen Werte nennt – das können Adressen sein. Bei ungültigen
     * Adressen steht die Adresse schon in der ersten Zeile, dort nur die Art.
     */
    public static String fehlerKurz(Throwable e) {
        Throwable ursache = e;
        for (int tiefe = 0; tiefe < 20 && ursache.getCause() != null; tiefe++) {
            ursache = ursache.getCause();
        }
        String meldung = ursache.getMessage() == null || ursache instanceof AddressException
                ? "" : ursache.getMessage().lines().findFirst().orElse("");
        if (meldung.length() > 200) {
            meldung = meldung.substring(0, 200) + "…";
        }
        String text = ursache == e ? e.getClass().getSimpleName()
                : e.getClass().getSimpleName() + " / " + ursache.getClass().getSimpleName();
        return meldung.isBlank() ? text : text + ": " + meldung;
    }

    static boolean isFolderOrStoreClosed(Throwable t, Folder folder) {
        if (folder != null && !folder.isOpen()) {
            return true;
        }
        Throwable curr = t;
        while (curr != null) {
            if (curr instanceof jakarta.mail.FolderClosedException || curr instanceof jakarta.mail.StoreClosedException) {
                return true;
            }
            curr = curr.getCause();
        }
        return false;
    }
}
