/**
 * Einfache Form einer E-Mail-Adresse: ein „@“, keine Leerzeichen und keine
 * Zeichen, mit denen ein mailto-Link weitere Kopfzeilen bekäme (`?`, `&`, `#`).
 */
const EINFACHE_ADRESSE = /^[^\s@?&#]+@[^\s@?&#]+$/

/**
 * `mailto:`-Link für eine Adresse aus Kunden- oder Lieferantendaten, oder `null`,
 * wenn die Adresse nicht die einfache Form hat. Solche Adressen zeigt die App
 * nur als Text, damit kein Link mit fremden Empfängern (`?bcc=…`) entsteht.
 */
export function mailtoAdresse(email: string | null | undefined): string | null {
    const adresse = email?.trim()
    if (!adresse || !EINFACHE_ADRESSE.test(adresse)) return null
    try {
        return `mailto:${encodeURI(adresse)}`
    } catch {
        // encodeURI wirft bei kaputten Zeichen (einzelne Surrogate).
        return null
    }
}

/**
 * Teilt eine Adresse an den Stellen, an denen sie umbrechen darf: nach dem „@“
 * und vor jedem Punkt. Bewusst ohne Lookbehind im Regex, den Safari vor iOS 16.4
 * nicht kennt (das ganze Bundle würde dort nicht laden).
 */
export function emailUmbruchTeile(adresse: string): string[] {
    const teile: string[] = []
    for (const stueck of adresse.split(/([@.])/)) {
        if (stueck === '') continue
        if (stueck === '@' && teile.length > 0) teile[teile.length - 1] += '@'
        else if (stueck === '.') teile.push('.')
        else if (teile.length > 0 && teile[teile.length - 1] === '.') teile[teile.length - 1] += stueck
        else teile.push(stueck)
    }
    return teile
}
