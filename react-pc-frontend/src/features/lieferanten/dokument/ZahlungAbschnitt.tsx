import { DecimalInput } from '../../../components/ui/decimal-input';
import { formatEur } from '../../../lib/dezimalZahl';
import { formatDatum } from '../../../lib/datum';
import { berechne, skontoHinweis, type FormularFeld } from './dokumentFormular';
import type { AbschnittProps } from './abschnittProps';

/** Kleines Zahlenfeld mitten im Satz („Zahlbar in [30] Tagen“). */
function SatzFeld({ feld, label, props, integer }: { feld: FormularFeld; label: string; props: AbschnittProps; integer?: boolean }) {
    const { formular, setFormular, gesperrt, fehler } = props;
    return (
        <span className="inline-block w-16 align-middle">
            <DecimalInput
                value={String(formular[feld])}
                onChange={wert => setFormular(f => ({ ...f, [feld]: wert }))}
                aria-label={label}
                integer={integer}
                disabled={gesperrt}
                aria-invalid={fehler[feld] ? true : undefined}
                className="h-8 text-center tabular-nums"
            />
        </span>
    );
}

/** Zahlungsziel und Skonto als zwei Sätze; Datum und Skonto-Betrag rechnet das Programm. */
export function ZahlungAbschnitt(props: AbschnittProps) {
    const { formular, fehler } = props;
    const b = berechne(formular);
    const ohneDatum = !formular.dokumentDatum;
    const meldungen = (['zahlbarTage', 'skontoProzent', 'skontoTage'] as const).map(f => fehler[f]).filter(Boolean);

    return (
        <section className="space-y-2" aria-labelledby="zahlung-titel">
            <h3 id="zahlung-titel" className="text-sm font-semibold text-slate-900">Zahlung</h3>
            <p className="flex flex-wrap items-center gap-1.5 text-sm text-slate-700">
                Zahlbar in <SatzFeld feld="zahlbarTage" label="Zahlbar in Tagen" props={props} integer /> Tagen
                {b.zahlungsziel && <span className="tabular-nums text-slate-600">→ <span>bis {formatDatum(b.zahlungsziel)}</span></span>}
                {ohneDatum && formular.zahlbarTage.trim() && <span className="text-amber-700">→ <span>Rechnungsdatum fehlt</span></span>}
            </p>
            <p className="flex flex-wrap items-center gap-1.5 text-sm text-slate-700">
                Skonto <SatzFeld feld="skontoProzent" label="Skonto in Prozent" props={props} /> % bei Zahlung in
                <SatzFeld feld="skontoTage" label="Skonto-Frist in Tagen" props={props} integer /> Tagen
                {b.skonto && (
                    <span className="tabular-nums text-slate-600">
                        → <span>{formatEur(b.skonto.betrag)}{b.skonto.bis ? ` bis ${formatDatum(b.skonto.bis)}` : ''}</span>
                    </span>
                )}
            </p>
            {meldungen.length === 0 && skontoHinweis(formular) && <p className="text-sm text-amber-700">{skontoHinweis(formular)}</p>}
            {meldungen.map(m => <p key={m} role="alert" className="text-sm text-rose-700">{m}</p>)}
        </section>
    );
}
