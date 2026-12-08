package org.example.kalkulationsprogramm.service.anmeldecode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.io.ByteArrayInputStream;
import java.util.Optional;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;

@ExtendWith(MockitoExtension.class)
class AnmeldeCodeQrCodeTest {

    private static final String CODE = "3f2b9c1e-8a4d-4e7f-9b6a-1c2d3e4f5a6b";

    @Mock
    AnmeldeCodes codes;

    @Test
    void codeStehtImFragmentNichtInDerQuery() throws Exception {
        given(codes.anzeigbarerCode(7L)).willReturn(Optional.of(CODE));

        byte[] png = new AnmeldeCodeQrCode(codes, "https://erp.example.test").png(7L, 300, 300).orElseThrow();

        var bild = ImageIO.read(new ByteArrayInputStream(png));
        String inhalt = new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(bild))))
                .getText();
        assertThat(inhalt).isEqualTo("https://erp.example.test/zeiterfassung/#token=" + CODE).doesNotContain("?token=");
    }

    @Test
    void ohneAnzeigbarenCodeGibtEsKeinBild() {
        given(codes.anzeigbarerCode(7L)).willReturn(Optional.empty());

        assertThat(new AnmeldeCodeQrCode(codes, "https://erp.example.test").png(7L, 300, 300)).isEmpty();
    }

    @Test
    void begrenztDieBildgroesse() throws Exception {
        given(codes.anzeigbarerCode(7L)).willReturn(Optional.of(CODE));

        byte[] riesig = new AnmeldeCodeQrCode(codes, "https://erp.example.test").png(7L, 100_000, -5).orElseThrow();

        var bild = ImageIO.read(new ByteArrayInputStream(riesig));
        assertThat(bild.getWidth()).isLessThanOrEqualTo(AnmeldeCodeQrCode.MAX_KANTE);
        assertThat(bild.getHeight()).isGreaterThanOrEqualTo(AnmeldeCodeQrCode.MIN_KANTE);
    }
}
