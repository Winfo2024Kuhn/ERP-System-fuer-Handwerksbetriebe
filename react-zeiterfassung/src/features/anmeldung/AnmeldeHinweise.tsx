import { AlertCircle, LogOut } from 'lucide-react'

interface Props {
    /** Der Server hat den gespeicherten Code abgelehnt. */
    abgemeldet: boolean
    /** Anmeldefehler. Den sagt schon der Toast aus App.tsx an, hier deshalb ohne `role="alert"`. */
    anmeldeFehler?: string | null
    /** Kamera ließ sich nicht öffnen. Dafür gibt es keinen Toast. */
    kameraFehler?: string | null
}

/** Meldungen über der Anmeldekarte: abgemeldetes Handy (Warnung) und Fehler. */
export function AnmeldeHinweise({ abgemeldet, anmeldeFehler, kameraFehler }: Props) {
    const fehler = anmeldeFehler || kameraFehler
    return (
        <>
            {abgemeldet && (
                <div role="status" className="flex items-start gap-3 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-amber-900">
                    <LogOut className="mt-0.5 h-5 w-5 shrink-0 text-amber-600" aria-hidden="true" />
                    <p className="text-sm font-medium">
                        Dieses Handy ist abgemeldet. Bitte im Büro einen neuen QR-Code holen und scannen.
                    </p>
                </div>
            )}
            {fehler && (
                <div role={anmeldeFehler ? undefined : 'alert'} className="flex items-start gap-3 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-red-800">
                    <AlertCircle className="mt-0.5 h-5 w-5 shrink-0 text-red-600" aria-hidden="true" />
                    <p className="min-w-0 break-words text-sm font-medium">{fehler}</p>
                </div>
            )}
        </>
    )
}
