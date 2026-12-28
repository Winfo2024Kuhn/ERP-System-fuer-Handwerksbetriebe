import type { ReactNode } from 'react';
import { Calculator, ChevronLeft, ChevronRight, Loader2, RefreshCw } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Select } from '../../components/ui/select-custom';
import type { Mitarbeiter } from './kalenderTypen';
import { MonatWahl } from './MonatWahl';
import type { KalenderAuswahl, MitarbeiterFilter } from './useKalenderAuswahl';

const FILTER_OPTIONEN = [
    { value: 'AKTIV', label: 'Aktive Mitarbeiter' },
    { value: 'INAKTIV', label: 'Nicht aktive Mitarbeiter' },
    { value: 'ALLE', label: 'Alle Mitarbeiter' },
];

const mitarbeiterLabel = (m: Mitarbeiter) =>
    `${m.vorname} ${m.nachname}${m.aktiv === false ? ' (inaktiv)' : ''}${m.istGeschaeftsfuehrer ? ' (Geschäftsführung)' : ''}`;

const Beschriftung = ({ children }: { children: ReactNode }) => (
    <label className="block text-xs font-semibold text-slate-500 uppercase tracking-wider mb-1">{children}</label>
);

interface Props {
    auswahl: KalenderAuswahl;
    laedt: boolean;
    /** Ohne Admin-Recht sind Korrekturen nur zum Ansehen. */
    istAdmin: boolean;
    onNeuLaden: () => void;
    /** Öffnet die Zeitkonto-Korrekturen; fehlt bei der Geschäftsführung (kein Zeitkonto). */
    onKorrekturen?: () => void;
}

/** Leiste über dem Kalender: Mitarbeiter, Monat und Jahr wählen, neu laden, Korrekturen öffnen. */
export function ZeitkalenderSteuerung({ auswahl, laedt, istAdmin, onNeuLaden, onKorrekturen }: Props) {
    const { jahr, monat, mitarbeiterId } = auswahl;
    return (
        <div className="flex flex-wrap items-center gap-4 bg-white p-4 rounded-lg border border-slate-200 shadow-sm">
            <div className="w-48">
                <Beschriftung>Mitarbeiter-Filter</Beschriftung>
                <Select
                    aria-label="Mitarbeiter-Filter"
                    value={auswahl.filter}
                    onChange={wert => auswahl.waehleFilter(wert as MitarbeiterFilter)}
                    options={FILTER_OPTIONEN}
                />
            </div>

            <div className="min-w-64">
                <Beschriftung>Mitarbeiter</Beschriftung>
                <Select
                    aria-label="Mitarbeiter"
                    value={mitarbeiterId?.toString() || ''}
                    onChange={wert => auswahl.waehleMitarbeiter(Number(wert))}
                    options={auswahl.gefilterteMitarbeiter.map(m => ({ value: m.id.toString(), label: mitarbeiterLabel(m) }))}
                    placeholder="Mitarbeiter wählen"
                />
            </div>

            <div className="flex items-center gap-4 ml-auto">
                <MonatWahl monat={monat} onWaehle={auswahl.waehleMonat} />

                <div>
                    <Beschriftung>Jahr</Beschriftung>
                    <div className="flex items-center bg-white border border-slate-300 rounded-md">
                        <button aria-label="Voriges Jahr" className="p-2 hover:bg-slate-50 text-slate-600" onClick={() => auswahl.waehleJahr(jahr - 1)}>
                            <ChevronLeft className="w-4 h-4" />
                        </button>
                        <span className="w-16 text-center font-bold text-slate-800">{jahr}</span>
                        <button aria-label="Nächstes Jahr" className="p-2 hover:bg-slate-50 text-slate-600" onClick={() => auswahl.waehleJahr(jahr + 1)}>
                            <ChevronRight className="w-4 h-4" />
                        </button>
                    </div>
                </div>

                <div>
                    <Beschriftung>&nbsp;</Beschriftung>
                    <Button onClick={onNeuLaden} variant="outline" size="sm" className="border-rose-200 text-rose-700 hover:bg-rose-50" disabled={laedt}>
                        {laedt ? <Loader2 className="w-4 h-4 animate-spin mr-1" /> : <RefreshCw className="w-4 h-4 mr-1" />}
                        Neu laden
                    </Button>
                </div>

                {onKorrekturen && (
                    <div>
                        <Beschriftung>&nbsp;</Beschriftung>
                        <Button onClick={onKorrekturen} variant="outline" size="sm" className="border-rose-200 text-rose-700 hover:bg-rose-50" disabled={!mitarbeiterId}>
                            <Calculator className="w-4 h-4 mr-1" />
                            {istAdmin ? 'Korrekturen' : 'Korrekturen ansehen'}
                        </Button>
                    </div>
                )}
            </div>
        </div>
    );
}
