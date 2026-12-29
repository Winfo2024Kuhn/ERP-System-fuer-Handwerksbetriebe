/** Für welches Handy die Anleitung „Als App aufs Handy legen“ gilt. */
export type AnleitungsGeraet = 'iphone' | 'android'

/**
 * Welche Anleitung vorgewählt ist. Alles außer Android bekommt die iPhone-Schritte,
 * auch ein iPad, das sich als Mac meldet, und unbekannte Geräte.
 */
export function anleitungFuerGeraet(userAgent: string): AnleitungsGeraet {
    return /Android/.test(userAgent) ? 'android' : 'iphone'
}

/** Läuft die Seite schon als abgelegte App statt im Browser? */
export function istInstallierteApp(): boolean {
    const { standalone } = window.navigator as Navigator & { standalone?: boolean }
    return standalone === true || window.matchMedia('(display-mode: standalone)').matches
}
