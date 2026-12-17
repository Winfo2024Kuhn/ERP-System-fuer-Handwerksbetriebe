import React from 'react';
import { Lock } from 'lucide-react';
import { HintergrundInfo } from '../../components/ui/info-button';
import { Select } from '../../components/ui/select-custom';
import { KUNDENART_FILTER_OPTIONEN } from './kundenArt';
import { KUNDEN_SEITE, TYP_OPTIONS, type KundenFilter } from './kundenFilter';

interface KundenFilterLeisteProps {
    filter: KundenFilter;
    onAendern: (feld: keyof KundenFilter, wert: string) => void;
    onSenden: () => void;
    onZuruecksetzen: () => void;
    istAdmin: boolean;
}

const FELD = 'filter-input w-full mt-1 px-3 py-2 border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-rose-500';

/** Filter der Kundenübersicht. Gefiltert wird live bei jeder Eingabe, darum gibt es keinen „Filtern“-Knopf. */
export const KundenFilterLeiste: React.FC<KundenFilterLeisteProps> = ({ filter, onAendern, onSenden, onZuruecksetzen, istAdmin }) => (
    <div className="bg-white p-6 rounded-2xl shadow-lg border border-slate-100">
        <form onSubmit={e => { e.preventDefault(); onSenden(); }} className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4">
            <div>
                <label className="block text-sm font-medium text-slate-700">Freitext</label>
                <input type="text" className={FELD} placeholder="Name, Telefon, E-Mail, Nummer, Straße..." value={filter.q} onChange={e => onAendern('q', e.target.value)} />
            </div>
            <div>
                <label className="block text-sm font-medium text-slate-700">Kundennummer</label>
                <input type="text" className={FELD} placeholder="z.B. 1005" value={filter.nummer} onChange={e => onAendern('nummer', e.target.value)} />
            </div>
            <div>
                <label className="block text-sm font-medium text-slate-700">Ort</label>
                <input type="text" className={FELD} placeholder="Ort" value={filter.ort} onChange={e => onAendern('ort', e.target.value)} />
            </div>
            <div>
                <label className="block text-sm font-medium text-slate-700">Typ</label>
                <Select
                    value={filter.typ}
                    onChange={(val) => onAendern('typ', val)}
                    options={TYP_OPTIONS}
                    placeholder="Alle (Kunden & Anfrager)"
                    className="w-full mt-1"
                />
            </div>
            <div>
                <label className="block text-sm font-medium text-slate-700">Kundenart</label>
                <Select
                    value={filter.kundenart}
                    onChange={(val) => onAendern('kundenart', val)}
                    options={KUNDENART_FILTER_OPTIONEN}
                    placeholder="Alle Kundenarten"
                    aria-label="Kundenart"
                    className="w-full mt-1"
                />
            </div>
            <div className="flex items-end">
                <button type="button" className="btn-secondary flex-1 px-4 py-2 border rounded-lg hover:bg-slate-50" onClick={onZuruecksetzen}>Filter zurücksetzen</button>
            </div>
        </form>
        <div className="flex flex-wrap items-center justify-between gap-3 mt-3">
            <p className="text-xs text-slate-500">Für Performance werden immer nur {KUNDEN_SEITE} Einträge auf einmal geladen.</p>
            <div className="flex flex-wrap items-center gap-x-6 gap-y-2">
                <div className="flex items-center gap-1">
                    <label className="flex items-center gap-2 text-sm text-slate-700 cursor-pointer select-none">
                        <input
                            type="checkbox"
                            checked={filter.angabenFehlen === 'true'}
                            onChange={e => onAendern('angabenFehlen', e.target.checked ? 'true' : '')}
                            className="accent-rose-600 w-4 h-4"
                        />
                        Angaben für E-Rechnung fehlen
                    </label>
                    <HintergrundInfo
                        titel="Angaben für E-Rechnung fehlen"
                        hintergrund="Zeigt Firmen ohne USt-IdNr. und öffentliche Auftraggeber ohne Leitweg-ID."
                        wirkung="So kannst du fehlende Angaben gezielt nachtragen. Die Kundenart der bisherigen Kunden hat das Programm beim Update anhand des Namens geschätzt, zum Beispiel GmbH als Firma und Stadt oder Gemeinde als öffentlicher Auftraggeber. Bitte kurz drüberschauen."
                    />
                </div>
                {/* Gesperrte Kunden (Datenschutz) erscheinen sonst nirgends -- nur Admins dürfen sie gezielt aufrufen. */}
                {istAdmin && (
                    <label className="flex items-center gap-2 text-sm text-slate-700 cursor-pointer select-none">
                        <input
                            type="checkbox"
                            checked={filter.gesperrte === 'true'}
                            onChange={e => onAendern('gesperrte', e.target.checked ? 'true' : '')}
                            className="accent-rose-600 w-4 h-4"
                        />
                        <Lock className="w-4 h-4 text-slate-400" aria-hidden="true" />
                        Nur gesperrte Kunden
                    </label>
                )}
            </div>
        </div>
    </div>
);
