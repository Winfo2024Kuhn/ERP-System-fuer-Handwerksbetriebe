import { SchrittListe, type Schritt } from './SchrittListe'

const SCHRITTE: Schritt[] = [
    { titel: 'Öffne die Mitarbeiterverwaltung', text: 'Gehe zu deinem Profil am PC' },
    { titel: 'Klicke auf „QR-Code“', text: 'Der QR-Code wird am Bildschirm angezeigt' },
    { titel: 'Tippe auf „Kamera öffnen“', text: 'Halte dein Handy auf den QR-Code' },
]

/** Wie der Mitarbeiter am PC an seinen QR-Code kommt. */
export function QrCodeSchritte() {
    return (
        <section aria-labelledby="qr-schritte-titel" className="rounded-lg border border-slate-200 bg-white p-5 shadow-sm">
            <h2 id="qr-schritte-titel" className="mb-4 font-semibold text-slate-900">So kommst du an deinen QR-Code</h2>
            <SchrittListe schritte={SCHRITTE} />
        </section>
    )
}
