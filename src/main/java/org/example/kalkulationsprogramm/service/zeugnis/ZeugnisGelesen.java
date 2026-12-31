package org.example.kalkulationsprogramm.service.zeugnis;

/** Die Zeilen eines Werkstoffzeugnisses wurden (neu) ausgelesen. Verarbeitet wird das erst nach dem Commit. */
public record ZeugnisGelesen(Long dokumentId) {
}
