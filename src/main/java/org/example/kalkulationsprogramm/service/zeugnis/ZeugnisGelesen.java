package org.example.kalkulationsprogramm.service.zeugnis;

/** Die Zeilen eines Werkstoffzeugnisses wurden (neu) ausgelesen. Gilt noch in derselben Transaktion. */
public record ZeugnisGelesen(Long dokumentId) {
}
