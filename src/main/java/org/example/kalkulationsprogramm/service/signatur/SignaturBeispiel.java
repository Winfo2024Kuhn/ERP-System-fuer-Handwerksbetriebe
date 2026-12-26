package org.example.kalkulationsprogramm.service.signatur;

import java.util.List;

import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.example.kalkulationsprogramm.dto.signatur.SignaturHtmlDto;

/** Die fünf fertigen Aufbauten mit Beispieldaten, für die Auswahlkacheln. Feste Menge, einmal erzeugt. */
public final class SignaturBeispiel {

    private static final String BILD = "data:image/png;base64,";

    /** Grauer Personen-Umriss, 96 × 96. */
    private static final String FOTO = BILD + "iVBORw0KGgoAAAANSUhEUgAAAGAAAABgCAMAAADVRocKAAAACVBMVEXi6PCUo7jL1eF85gnTAAAAlUlEQVR42u3XQQ6DMBDAwPj/"
            + "n+6xB1QJQR1IZD9g5wS7GaOqqqpqdnyTxxsEx+z5/xT41SoAuALIgg2ALNgAyEJAQMAOwPo/uw0Wjr+TNzhb/Mtuwm3qX9cT3gdV"
            + "b/8O1n4EPruSbxPgCqAKnM2ef1EAVwBZsAFwBZAFGwBXAFmwAZAFGwBZWB4AWQhQ558RAgJeB3wAPCcKZQBn54UAAAAASUVORK5C"
            + "YII=";

    /** Neutrales Logo, 120 × 48. */
    private static final String LOGO = BILD + "iVBORw0KGgoAAAANSUhEUgAAAHgAAAAwCAMAAADtsU7hAAAACVBMVEXi6PCUo7jL1eF85gnTAAAAcElEQVR42u3VsQ3AIAwFUW7/"
            + "pTNAFKEgmxPiX0nBazAeI6V0SWC5WC6Wi+ViuVgu75O1/rq7YSQYCUaCkWAkGAlenb+qf2M3jAQjwUgwEjwbg55t9HlvO4wEI8FI"
            + "MBJc8zqr5qgfRoKRYK6DU0rH9gANLwU061u/EgAAAABJRU5ErkJggg==";

    /** Neutrales Werbebanner, 280 × 60. */
    private static final String BANNER = BILD + "iVBORw0KGgoAAAANSUhEUgAAARgAAAA8CAMAAACKGlUqAAAACVBMVEXi6PCUo7jL1eF85gnTAAAA7ElEQVR42u3Zuw6EQAxDUTb/"
            + "/9F0WyyJxGrGEjZ3OlJQHPFQ7ONIOVX1c/k9K/MEGFx6GFxuvVa44IILLrjgEuNSuAxzXIY5LsMcl2GOyzDHZZhHwuzwSoTZ8hxd"
            + "7v95xFmB2fN+5cFs+u7Ewcj2JnMY3T7pDSPcs61hlPmDM4w0lzGG0eZVvjDiHM8WhnwTF1xwwQWX2BwPF3qlxV6ppMcnD0+C0fZK"
            + "vjDiXskWRt0rJcBIeqUAGE2v5P+rFvVK9jCqXskdhr2ph8Glh8Glh8Glh8Glh8Glh8GFfBMXXHDBBZd3udAr0Sv9OT8B7aEb7X+F"
            + "sXkAAAAASUVORK5CYII=";

    private static final SignaturDaten DATEN = SignaturDaten.builder()
            .name("Max Mustermann").position("Metallbaumeister").abteilung("Werkstatt").firma("Mustermann Metallbau GmbH")
            .telefon("01234 567890").mobil("0170 1234567").email("max@mustermann-metallbau.example")
            .website("www.mustermann-metallbau.example").adresse("Musterstraße 1, 12345 Musterstadt")
            .fotoUrl(FOTO).logoUrl(LOGO).bannerUrl(BANNER).build();

    private static final List<SignaturHtmlDto.Aufbau> AUFBAUTEN = SignaturAufbau.fertige().stream()
            .map(a -> new SignaturHtmlDto.Aufbau(a.id(), SignaturHtmlErzeuger.fertig(DATEN.toBuilder().vorlage(a.id()).build())))
            .toList();

    private SignaturBeispiel() {
    }

    public static List<SignaturHtmlDto.Aufbau> aufbauten() {
        return AUFBAUTEN;
    }
}
