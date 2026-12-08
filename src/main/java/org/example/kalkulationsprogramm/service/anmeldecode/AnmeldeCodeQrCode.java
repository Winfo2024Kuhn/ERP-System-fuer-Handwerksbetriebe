package org.example.kalkulationsprogramm.service.anmeldecode;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

/**
 * QR-Code zum Anmelden der Handy-App: {@code <zeiterfassung.base-url>/zeiterfassung/#token=<code>}.
 * Der Code steht im Fragment ({@code #}), nicht in der Query – der Browser schickt ihn beim Öffnen nicht an den
 * Server, er landet also in keinem Proxy- oder Zugriffs-Log. Bildgröße serverseitig auf
 * {@value #MIN_KANTE}–{@value #MAX_KANTE} Pixel begrenzt.
 */
@Component
public class AnmeldeCodeQrCode {

    static final int MIN_KANTE = 100;
    static final int MAX_KANTE = 1000;

    private final AnmeldeCodes codes;
    private final String basisAdresse;

    public AnmeldeCodeQrCode(AnmeldeCodes codes,
            @Value("${zeiterfassung.base-url:http://localhost:8080}") String basisAdresse) {
        this.codes = codes;
        this.basisAdresse = basisAdresse;
    }

    /** PNG des QR-Codes; leer, wenn der Mitarbeiter keinen anzeigbaren Code hat. */
    public Optional<byte[]> png(Long mitarbeiterId, int breite, int hoehe) {
        return codes.anzeigbarerCode(mitarbeiterId)
                .map(code -> zeichne(basisAdresse + "/zeiterfassung/#token=" + code, begrenze(breite), begrenze(hoehe)));
    }

    private static int begrenze(int kante) {
        return Math.clamp(kante, MIN_KANTE, MAX_KANTE);
    }

    private static byte[] zeichne(String inhalt, int breite, int hoehe) {
        try {
            BitMatrix matrix = new QRCodeWriter().encode(inhalt, BarcodeFormat.QR_CODE, breite, hoehe);
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", png);
            return png.toByteArray();
        } catch (WriterException e) {
            throw new IllegalStateException("QR-Code konnte nicht erzeugt werden.");
        } catch (IOException e) {
            throw new UncheckedIOException("QR-Code konnte nicht erzeugt werden.", e);
        }
    }
}
