package org.example.kalkulationsprogramm.service.anmeldecode;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Hash eines Anmelde-Codes der Handy-App: SHA-256 als 64 kleine Hex-Zeichen über den getrimmten,
 * klein geschriebenen Code. Nur dieser Hash steht zum Suchen in {@code mitarbeiter.anmelde_code_hash};
 * der Code selbst nie im Klartext.
 *
 * <p>Muss exakt zur Migration V461 passen ({@code encode(sha256(convert_to(lower(code),'UTF8')),'hex')}),
 * sonst wären nach dem Update alle Handys abgemeldet ({@code AnmeldeCodeUmstellungPostgresTest}).
 * Ein Salz braucht es nicht: Die Codes sind zufällige UUIDs (122 Bit), Ausprobieren lohnt nicht.
 */
public final class AnmeldeCodeHash {

    private static final Pattern CODE_FORMAT = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private AnmeldeCodeHash() {
    }

    /** @return Hash des Codes oder {@code null} bei leerem Code */
    public static String von(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String normalisiert = code.trim().toLowerCase(Locale.ROOT);
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(normalisiert.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 fehlt in dieser Java-Laufzeit.", e);
        }
    }

    /** Hat der Text die Form eines Anmelde-Codes (UUID, Groß- oder Kleinschreibung)? */
    public static boolean istCodeFormat(String code) {
        return code != null && CODE_FORMAT.matcher(code).matches();
    }
}
