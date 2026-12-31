import { useState } from 'react';
import { DatePicker } from '../../../components/ui/datepicker';
import { SegmentAuswahl } from '../../../components/ui/segment-auswahl';
import { Select } from '../../../components/ui/select-custom';
import { formatDatum, heuteIso } from '../../../lib/datum';
import type { Zahlungsart } from '../../../types';
import { ErkannteZeile } from './ErkannteZeile';
import { istRechnung } from './platz';
import { PruefAbschnitt } from './PruefAbschnitt';
import type { PruefFormular } from './pruefFormular';
import { andereZahlungsarten, GRUND_TEXT, zahlwegOptionen, type Zahlweg } from './zahlweg';

interface Props {
    f: PruefFormular;
    setze: (teil: Partial<PruefFormular>) => void;
    zahlungsarten: Zahlungsart[];
    gesperrt: boolean;
    vonKi: boolean;
}

function erkannt(f: PruefFormular): string {
    if (f.weg === 'OFFEN') return 'Noch nicht bezahlt';
    const womit: Record<Exclude<Zahlweg, 'OFFEN'>, string> = {
        BAR: 'Bar bezahlt', KARTE: 'Mit EC-Karte bezahlt', BANK: 'Vom Bankkonto bezahlt', PRIVAT: 'Privat bezahlt', ANDERS: `Bezahlt mit ${f.andereArt || '…'}`,
    };
    const am = formatDatum(f.weg === 'BAR' ? f.belegDatum : f.bezahltAm);
    return f.weg ? `${womit[f.weg]}${am ? ` am ${am}` : ''}` : '';
}

/** „Schon bezahlt?“ bei Rechnungen, „Womit bezahlt?“ bei Kassenbons. Davon hängt ab, wo der Beleg landet. */
export function ZahlwegAbschnitt({ f, setze, zahlungsarten, gesperrt, vonKi }: Props) {
    const [offen, setOffen] = useState(f.weg === null || (f.weg === 'OFFEN' && !gesperrt));
    const rechnung = istRechnung(f.art);
    const titel = rechnung ? 'Schon bezahlt?' : 'Womit bezahlt?';
    const andere = andereZahlungsarten(zahlungsarten, f.andereArt);
    const grund = rechnung && !f.wegGewaehlt && f.weg !== 'OFFEN' && f.zahlstandGrund ? GRUND_TEXT[f.zahlstandGrund] : null;
    const waehle = (weg: Zahlweg) => setze({ weg, wegGewaehlt: true, ...(f.bezahltAm ? {} : { bezahltAm: f.belegDatum || heuteIso() }), ...(weg === 'ANDERS' && !f.andereArt && andere.length === 1 ? { andereArt: andere[0] } : {}) });

    return (
        <PruefAbschnitt titel={titel} info={{
            hintergrund: 'Nur was bar bezahlt ist, kommt ins Kassenbuch. Stellst du einen Bar-Bon auf EC-Karte oder Bank um, verlässt er die Kasse und wartet unter Belege noch einmal auf die Prüfung.',
            wirkung: 'Der Kassenstand ändert sich erst beim Speichern. Der Beleg selbst geht dabei nie verloren.',
        }}>
            {!offen && f.weg !== null ? (
                <>
                    <ErkannteZeile text={erkannt(f)} wechselnText="Zahlweg wechseln" onWechseln={gesperrt ? null : () => setOffen(true)} />
                    {!grund && vonKi && <p className="mt-1 text-xs text-slate-600">Von der KI gelesen</p>}
                </>
            ) : (
                <div className="space-y-3">
                    <SegmentAuswahl beschriftung={titel} wert={f.weg ?? ''} onChange={(weg) => waehle(weg as Zahlweg)}
                        optionen={zahlwegOptionen(f.art, andere.length > 0).map((o) => ({ wert: o.wert, text: o.text }))} />
                    {f.weg === 'ANDERS' && (
                        <Select aria-label="Genaue Zahlungsart" value={f.andereArt} onChange={(andereArt) => setze({ andereArt })} placeholder="Zahlungsart wählen"
                            options={andere.map((name) => ({ value: name, label: name }))} />
                    )}
                    {f.weg !== null && f.weg !== 'OFFEN' && f.weg !== 'BAR' && (
                        <div className="flex flex-wrap items-center gap-3">
                            <span className="text-sm font-medium text-slate-900">Bezahlt am</span>
                            <DatePicker aria-label="Bezahlt am" value={f.bezahltAm} onChange={(bezahltAm) => setze({ bezahltAm })} />
                        </div>
                    )}
                </div>
            )}
            {grund && <p className="mt-1.5 text-sm text-slate-600">{grund}</p>}
        </PruefAbschnitt>
    );
}

/** Eingenommenes Bargeld lässt sich nicht umstellen: sagt, warum hier nichts zu wählen ist und was stattdessen geht. */
export function BareinnahmeHinweis({ fest }: { fest: boolean }) {
    return (
        <PruefAbschnitt titel="Womit bezahlt?">
            <ErkannteZeile text="Bar eingenommen" onWechseln={null} />
            <p className="mt-1.5 text-sm text-slate-600">War es doch kein Bargeld? {fest ? 'Dann schließ das Fenster und storniere die Buchung.' : 'Dann verwirf den Beleg.'}</p>
        </PruefAbschnitt>
    );
}
