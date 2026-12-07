import { Fragment } from 'react'
import { Mail } from 'lucide-react'
import { emailUmbruchTeile, mailtoAdresse } from '../lib/email'
import { KONTAKT_KNOPF, KONTAKT_LEER } from './kontaktKnopf'

/**
 * „E-Mail schreiben“ in Kontaktkarten der Handy-App: öffnet das Mailprogramm
 * mit der Adresse; ohne Adresse steht ein Hinweis. Gleiche Optik wie `AnrufKnopf`.
 * Adressen ohne einfache Form (z. B. mit `?bcc=`) erscheinen nur als Text.
 */
export function MailKnopf({ email }: { email?: string | null }) {
    const adresse = email?.trim()
    if (!adresse) return <p className={KONTAKT_LEER}>Keine E-Mail hinterlegt</p>
    const href = mailtoAdresse(adresse)
    if (!href) return <p className="text-slate-900 [overflow-wrap:anywhere]">{adresse}</p>
    return (
        <a href={href} className={KONTAKT_KNOPF}>
            <span className="w-10 h-10 flex-shrink-0 bg-rose-50 rounded-lg flex items-center justify-center">
                <Mail aria-hidden="true" className="w-5 h-5 text-rose-600" />
            </span>
            <span className="min-w-0 flex-1 text-left">
                <span className="block text-xs text-slate-500">E-Mail</span>
                {/* Lange Adressen brechen um statt abgeschnitten zu werden, bevorzugt nach „@“ und vor Punkten. */}
                <span className="block text-slate-900 font-medium [overflow-wrap:anywhere]">
                    {emailUmbruchTeile(adresse).map((teil, i) => <Fragment key={i}>{i > 0 && <wbr />}{teil}</Fragment>)}
                </span>
            </span>
            <span className="text-rose-600 text-sm font-medium">Schreiben</span>
        </a>
    )
}
