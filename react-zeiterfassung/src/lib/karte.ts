/**
 * Adresse in einer Karten-App öffnen (Lieferanten, Kunden, Projekte, Anfragen).
 *
 * iPhone: zuerst Google Maps; ist es nicht installiert, bleibt die Seite sichtbar
 * und nach 1,2 s öffnen die Apple Karten. Android: Karten-App über `geo:`.
 * Sonst Google Maps im Browser. Die Adresse geht immer kodiert in die URL.
 */

export type KartenZiel =
    | { art: 'ios'; zuerst: string; ersatz: string }
    | { art: 'app'; url: string }
    | { art: 'web'; url: string }

/** Wartezeit, bis auf dem iPhone die Apple Karten übernehmen. */
const IOS_ERSATZ_NACH_MS = 1200

/** „Musterstraße 1 97070 Würzburg“ – fehlende Teile fallen weg, leer ohne Adresse. */
export function adresseZeile(
    strasse: string | null | undefined,
    plz: string | null | undefined,
    ort: string | null | undefined,
): string {
    return `${strasse || ''} ${plz || ''} ${ort || ''}`.trim()
}

/** Welche Adresse(n) für dieses Gerät geöffnet werden – reine Funktion. */
export function kartenZiel(adresse: string, navigation: boolean, userAgent: string): KartenZiel {
    const kodiert = encodeURIComponent(adresse)
    const istIOS = /iPad|iPhone|iPod/.test(userAgent) && !(window as unknown as { MSStream?: unknown }).MSStream
    if (istIOS) {
        return navigation
            ? { art: 'ios', zuerst: `comgooglemaps://?daddr=${kodiert}`, ersatz: `maps://?daddr=${kodiert}` }
            : { art: 'ios', zuerst: `comgooglemaps://?q=${kodiert}`, ersatz: `maps://?q=${kodiert}` }
    }
    if (/Android/.test(userAgent)) {
        return { art: 'app', url: `geo:0,0?q=${kodiert}` }
    }
    return {
        art: 'web',
        url: navigation
            ? `https://www.google.com/maps/dir/?api=1&destination=${kodiert}`
            : `https://www.google.com/maps/search/?api=1&query=${kodiert}`,
    }
}

function geheZu(url: string) {
    window.location.href = url
}

/**
 * Öffnet die Adresse als Ort (`navigation = false`) oder als Routenziel.
 * Ohne Adresse passiert nichts. `navigiere` ist nur für Tests austauschbar.
 */
export function openExternalMap(adresse: string, navigation: boolean, navigiere: (url: string) => void = geheZu): void {
    const text = adresse.trim()
    if (!text) return
    const ziel = kartenZiel(text, navigation, navigator.userAgent || '')
    if (ziel.art === 'web') {
        window.open(ziel.url, '_blank', 'noopener')
        return
    }
    if (ziel.art === 'app') {
        navigiere(ziel.url)
        return
    }
    let verdeckt = false
    const beiSichtwechsel = () => { if (document.hidden) verdeckt = true }
    document.addEventListener('visibilitychange', beiSichtwechsel)
    navigiere(ziel.zuerst)
    window.setTimeout(() => {
        document.removeEventListener('visibilitychange', beiSichtwechsel)
        if (!verdeckt) navigiere(ziel.ersatz)
    }, IOS_ERSATZ_NACH_MS)
}
