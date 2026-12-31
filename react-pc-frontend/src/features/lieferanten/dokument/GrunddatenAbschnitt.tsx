import { Hash, Link2, Truck } from 'lucide-react';
import type { ComponentProps, ReactNode } from 'react';
import { Input } from '../../../components/ui/input';
import { Select } from '../../../components/ui/select-custom';
import { DatePicker } from '../../../components/ui/datepicker';
import type { LieferantDokumentTyp } from '../../../types';
import type { AbschnittProps } from './abschnittProps';

const DOK_TYP_OPTIONS = [
    { value: 'ANGEBOT', label: 'Angebot' },
    { value: 'AUFTRAGSBESTAETIGUNG', label: 'Auftragsbestätigung' },
    { value: 'LIEFERSCHEIN', label: 'Lieferschein' },
    { value: 'WERKSTOFFZEUGNIS', label: 'Werkstoffzeugnis' },
    { value: 'RECHNUNG', label: 'Rechnung' },
    { value: 'GUTSCHRIFT', label: 'Gutschrift' },
    { value: 'SONSTIG', label: 'Sonstiges' },
];

function Feld({ titel, children }: { titel: ReactNode; children: ReactNode }) {
    return (
        <div className="space-y-1">
            <span className="flex items-center gap-1 text-sm font-medium text-slate-700">{titel}</span>
            {children}
        </div>
    );
}

function TextMitSymbol({ symbol: Symbol, ...props }: { symbol: typeof Hash } & ComponentProps<typeof Input>) {
    return (
        <div className="relative">
            <Symbol className="absolute left-3 top-2.5 max-sm:top-3.5 h-4 w-4 text-slate-400" aria-hidden="true" />
            <Input {...props} className="pl-9" />
        </div>
    );
}

/** Art, Nummer, Datum, Liefertermin, Bestell- und Referenznummer. */
export function GrunddatenAbschnitt({ formular, setFormular, gesperrt }: AbschnittProps) {
    const setze = (feld: 'dokumentNummer' | 'dokumentDatum' | 'liefertermin' | 'bestellnummer' | 'referenzNummer') =>
        (wert: string) => setFormular(f => ({ ...f, [feld]: wert }));
    const zeigtLiefertermin = formular.typ === 'AUFTRAGSBESTAETIGUNG' || formular.typ === 'LIEFERSCHEIN';
    const istRechnung = formular.typ === 'RECHNUNG' || formular.typ === 'GUTSCHRIFT';

    return (
        <section className="space-y-4">
            <div className="grid grid-cols-2 gap-4">
                <Feld titel="Dokumenttyp">
                    <Select value={formular.typ} options={DOK_TYP_OPTIONS} disabled={gesperrt} aria-label="Dokumenttyp"
                        onChange={wert => setFormular(f => ({ ...f, typ: wert as LieferantDokumentTyp }))} />
                </Feld>
                <Feld titel="Dokumentnummer">
                    <TextMitSymbol symbol={Hash} value={formular.dokumentNummer} placeholder="RE-2024-001" disabled={gesperrt}
                        aria-label="Dokumentnummer" onChange={e => setze('dokumentNummer')(e.target.value)} />
                </Feld>
            </div>
            <div className="grid grid-cols-2 gap-4">
                <Feld titel={istRechnung ? 'Rechnungsdatum' : 'Dokumentdatum'}>
                    <DatePicker value={formular.dokumentDatum} onChange={setze('dokumentDatum')} placeholder="Datum wählen"
                        aria-label={istRechnung ? 'Rechnungsdatum' : 'Dokumentdatum'} disabled={gesperrt} />
                </Feld>
                {zeigtLiefertermin && (
                    <Feld titel={<><Truck className="h-3.5 w-3.5" aria-hidden="true" />Liefertermin</>}>
                        <DatePicker value={formular.liefertermin} onChange={setze('liefertermin')} placeholder="Lieferdatum"
                            aria-label="Liefertermin" disabled={gesperrt} />
                    </Feld>
                )}
            </div>
            <div className="grid grid-cols-2 gap-4">
                <Feld titel="Bestellnummer">
                    <TextMitSymbol symbol={Link2} value={formular.bestellnummer} placeholder="z. B. 4500123456" disabled={gesperrt}
                        aria-label="Bestellnummer" onChange={e => setze('bestellnummer')(e.target.value)} />
                </Feld>
                <Feld titel="Referenznummer">
                    <TextMitSymbol symbol={Link2} value={formular.referenzNummer} placeholder="z. B. AB-12345" disabled={gesperrt}
                        aria-label="Referenznummer" onChange={e => setze('referenzNummer')(e.target.value)} />
                </Feld>
            </div>
        </section>
    );
}
