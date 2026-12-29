package org.example.kalkulationsprogramm.service.dateistaende;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.springframework.stereotype.Component;

/** Kopiert eine Datei stückweise und rechnet dabei die Prüfsumme, nie mit der ganzen Datei im Speicher. */
@Component
class DateiKopie {

    /**
     * Schreibt den Inhalt von {@code von} neu nach {@code nach}; eine Datei, die dort liegt, wird ersetzt.
     *
     * @return SHA-256 des kopierten Inhalts als Hex-Text
     */
    String kopiere(Path von, Path nach) throws IOException {
        Files.deleteIfExists(nach);
        MessageDigest sha256 = sha256();
        try (InputStream quelle = Files.newInputStream(von, LinkOption.NOFOLLOW_LINKS);
                FileChannel ziel = FileChannel.open(nach, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            quelle.transferTo(new DigestOutputStream(Channels.newOutputStream(ziel), sha256));
            // Sonst kann nach einem Stromausfall der neue Name schon auf eine leere Datei zeigen.
            ziel.force(true);
        }
        return HexFormat.of().formatHex(sha256.digest());
    }

    /** SHA-256 des restlichen Datenstroms als Hex-Text; schließt ihn nicht. */
    static String pruefsumme(InputStream quelle) throws IOException {
        MessageDigest sha256 = sha256();
        quelle.transferTo(new DigestOutputStream(OutputStream.nullOutputStream(), sha256));
        return HexFormat.of().formatHex(sha256.digest());
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 fehlt in dieser Java-Umgebung", e);
        }
    }
}
