import type { SignaturDaten } from './signaturDaten';

/** Graue Figur als Platzhalter fürs Foto (130 × 130 Pixel, wie in der Signatur). */
const BEISPIEL_FOTO = 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAIIAAACCBAMAAAB4LQ3OAAAAGFBMVEXm7PPj6PDi6PDi6O/h6PC9x9WUo7iQn7W12OfRAAADw0lEQVR42u2YzU8TQRjG3xlJwISwO6UxLPSLpVwUjJD0oFEiFRMPnjD6D/hnefNoDAdDNCRNMEVOkkgKnqi1FBJjrOkuqExJ2/FQwf2Y2Z1ZlHDontrt7q/P++zMs/MOMuGMB4YeoUfoEXqEHiHo6Av+2QQAqARegoKy2vz0GQAgNluJqMEsxB8jnVn1wkIlEsEs3B8nABAjwy8DEOIqcPkJ0SwAAKQ1nuWrousuERGglbt6RLufacx4c8NSJaQ+5o9Ov1Aj/r5fkYBLj5y30NEWsdRGVDKfdn0/yJbUNODaLeo+Q0QiBBras5rnjD2xqVRF2veHjByoVIG3HlDvueOxy5a8hva8/2IW31SoIs1TJiiDT3incU7at+UJGOm8KaRnpAk8G4RGYGkbREb8p6St6fwsSckTGJdgSRP4j0L0MHpvvQtOYIKLpROmo/MzlaGqrIYpxCXoa/I+CDTAORL2V7kZVZ+T18AUlHEJnYTNOasVqwppz81JlbTfX/IbgXbmFNZRHY3zzrJ3VebFlN8IbU1pZvnLEBUhWoGw6daAR8Jzpja795fcaCKSIFyJselvGccSAv18wVRXg4cfRkdOEWhoO2OpZlTnzpJ94ibSdrbV17RgT78yjAEKgMivveUroE6Aw6mVEYTIAP2yV5izIvUXOLkan9HZ99X49WrEDqXbogQ3KCEEADOsSQol9N6b/6ZjxRkAgE41KsGEjTIAAJrIROo3caoACwQAoLFRzqaqyuMBt3YXiN4lsMZGLV9RJOD6j0WiN/4EFGs0hG2vgIDrOfPk/i6jIkIIuqR6znS9MmjTMJZnLGkCTiRN5mm0qGG85iK4hOR63p+r1DBWNEmCWXzKC2ZqDO/0SxFw+eEI5VXc5DbfnHmRyAmSnR1kizIacOkeFY0/MuzvWv0aEnlNONKtyWK4BryVp+JpdDz2NVRDYpEFTFc2WQvTwOvZg/t3r4bEvBWYOcznhEcDLs2HhJpPhEdD29RDCCxeDNSQzoYmK+mzAzTg9XQowdYyAYQwH3leuqvQwosAaA7aQg14XZMgIHcZOHznIqQMLLFzEbyL4PJh66YUoTnoHFRYYtfAd8SqgioGpWwAYMM1AUGXs8FjhNOHvRlJgssIhwZsS9ogzIfOuOxNLP6Wu35I9VuyCIIFTkorR0NcJ+1r0gTqyIi/GnBNk9fg2JlyVIEUHoAOZySwvk0OoX3Xkkc4Nhqx6tS+OOtqx9zCUQYUgJXmELaZigaW8RMspTJ0vwbpiBM7yc78LND5Pk2eD5GP33tuG0jven9jAAAAAElFTkSuQmCC';

/**
 * Firmenstandard mit einer erfundenen Person gefüllt, nur für die Vorschau.
 * Die Schalter wirken wie später beim echten Mitarbeiter: Aus heißt Firmennummer
 * bzw. keine Handynummer.
 */
export function mitBeispielPerson(standard: SignaturDaten, schalter: { handy: boolean; festnetz: boolean }): SignaturDaten {
    return {
        ...standard,
        name: 'Max Mustermann',
        position: 'Metallbaumeister',
        abteilung: 'Werkstatt',
        telefon: schalter.festnetz ? '0931 123456-12' : standard.telefon,
        mobil: schalter.handy ? '0171 1234567' : '',
        email: 'max.mustermann@example.com',
        fotoUrl: BEISPIEL_FOTO,
    };
}
