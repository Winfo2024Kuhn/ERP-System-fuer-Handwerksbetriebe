import type { NavigateFunction } from 'react-router-dom'

/**
 * Ein Schritt zurück im Verlauf. Wurde die Seite direkt geöffnet (Link, App neu geladen), gibt es
 * keinen: dann geht es zur Ersatzseite, statt die App zu verlassen.
 */
export function zurueck(navigate: NavigateFunction, ersatz: string): void {
    const schritt = (window.history.state as { idx?: number } | null)?.idx
    if (schritt) navigate(-1)
    else navigate(ersatz, { replace: true })
}
