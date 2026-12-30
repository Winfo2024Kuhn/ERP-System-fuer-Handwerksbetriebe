package org.example.kalkulationsprogramm.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** SHA-256 eines Textes. Damit erkennt der Server beim Speichern, ob sich das Gezeigte inzwischen geändert hat. */
public final class Pruefwert {

    private Pruefwert() {
    }

    public static String von(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
