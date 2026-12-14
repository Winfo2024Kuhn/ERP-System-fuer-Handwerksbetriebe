import { Building2, CalendarDays, CheckCircle2, ChevronRight, Clock, Hammer, Inbox, User } from 'lucide-react'
import { formatDatumKurz } from './kalenderDaten'
import { InfoZeile } from './InfoZeile'
import type { KalenderTermin } from './typen'

const KARTE = 'rounded-2xl border border-slate-200 bg-white p-5 shadow-sm'

/**
 * Antwortfrist einer Website-Anfrage: Kunde, Bauvorhaben, Eingang, Stand und Sprung zur Anfrage.
 * Ist die Anfrage schon ins Projekt übernommen, liefert der Server keine anfrageId: dann kein Link.
 */
export function AnfrageFristKarte({ termin, onAnfrage }: { termin: KalenderTermin; onAnfrage: (anfrageId: number) => void }) {
    const anfrageId = termin.anfrageId ?? null
    const erledigtAm = formatDatumKurz(termin.erledigtAm)
    const eingangAm = formatDatumKurz(termin.frist?.eingangAm)
    return (
        <section className={KARTE}>
            <h3 className="text-xs font-semibold uppercase tracking-wide text-slate-500">Antwort an den Kunden</h3>
            <dl className="mt-3 divide-y divide-slate-100">
                {termin.frist?.kunde && <InfoZeile icon={User} label="Kunde" wert={termin.frist.kunde} />}
                {termin.frist?.bauvorhaben && <InfoZeile icon={Hammer} label="Bauvorhaben" wert={termin.frist.bauvorhaben} />}
                {eingangAm && <InfoZeile icon={CalendarDays} label="Eingegangen am" wert={eingangAm} />}
                {termin.erledigt
                    ? <InfoZeile icon={CheckCircle2} label="Stand" wert={erledigtAm ? `Erledigt am ${erledigtAm}` : 'Erledigt'} />
                    : <InfoZeile icon={Clock} label="Stand" wert="Noch offen" />}
            </dl>
            {anfrageId !== null && (
                <button
                    type="button"
                    onClick={() => onAnfrage(anfrageId)}
                    className="mt-3 flex min-h-11 w-full items-center gap-3 rounded-xl border border-slate-200 px-3 py-2.5 text-left hover:bg-slate-50 focus:outline-none focus:ring-2 focus:ring-rose-500"
                >
                    <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-slate-100">
                        <Inbox aria-hidden="true" className="h-4 w-4 text-slate-600" />
                    </span>
                    <span className="min-w-0 flex-1 text-sm font-semibold text-slate-900">Anfrage öffnen</span>
                    <ChevronRight aria-hidden="true" className="h-4 w-4 shrink-0 text-slate-300" />
                </button>
            )}
        </section>
    )
}

/** Wer Geburtstag hat: Name und Firma, bewusst ohne Alter. */
export function GeburtstagKarte({ termin }: { termin: KalenderTermin }) {
    if (!termin.person) return null
    return (
        <section className={KARTE}>
            <dl className="divide-y divide-slate-100">
                <InfoZeile icon={User} label="Name" wert={termin.person.name} />
                {termin.person.firma && <InfoZeile icon={Building2} label="Firma" wert={termin.person.firma} />}
            </dl>
        </section>
    )
}
