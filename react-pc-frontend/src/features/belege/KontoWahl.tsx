import { useMemo } from 'react';
import { SearchableSelect } from '../../components/ui/searchable-select';
import { useGemerkterWert } from '../../hooks/useGemerkterWert';
import { cn } from '../../lib/utils';
import type { Sachkonto } from '../../types';

const SACHKONTO_TYP_LABEL: Record<Sachkonto['kontoTyp'], string> = {
    AUFWAND: 'Aufwand', ERTRAG: 'Ertrag', PRIVAT: 'Privat', NEUTRAL: 'Neutral',
};

const KEINE: number[] = [];
const REIHE: Sachkonto['kontoTyp'][] = ['AUFWAND', 'ERTRAG', 'PRIVAT', 'NEUTRAL'];
const istListe = (wert: unknown): wert is number[] => Array.isArray(wert) && wert.every((w) => typeof w === 'number');

interface Props {
    sachkonten: Sachkonto[];
    wert: number | null;
    onChange: (id: number | null) => void;
    disabled?: boolean;
    beschriftung?: string;
}

/** „Wofür war das?“: zuletzt benutzte Konten als Knöpfe, alle anderen über die Suche nach Name oder Nummer. */
export function KontoWahl({ sachkonten, wert, onChange, disabled, beschriftung = 'Wofür war das?' }: Props) {
    const [zuletzt, merke] = useGemerkterWert('kasse-zuletzt-konten', KEINE, istListe);
    const optionen = useMemo(() => [...sachkonten]
        .sort((a, b) => REIHE.indexOf(a.kontoTyp) - REIHE.indexOf(b.kontoTyp) || a.sortierung - b.sortierung)
        .map((k) => ({ value: String(k.id), label: k.bezeichnung, sublabel: [k.nummer && `Konto ${k.nummer}`, SACHKONTO_TYP_LABEL[k.kontoTyp]].filter(Boolean).join(' · ') })), [sachkonten]);
    const schnell = zuletzt.flatMap((id) => sachkonten.find((k) => k.id === id) ?? []).slice(0, 4);
    const waehle = (id: number | null) => {
        onChange(id);
        if (id !== null) merke([id, ...zuletzt.filter((alt) => alt !== id)].slice(0, 4));
    };

    return (
        <div className="space-y-2">
            {schnell.length > 0 && !disabled && (
                <div role="group" aria-label="Zuletzt gewählt" className="flex flex-wrap gap-2">
                    {schnell.map((k) => (
                        <button key={k.id} type="button" aria-pressed={k.id === wert} onClick={() => waehle(k.id)}
                            className={cn('min-h-11 rounded-lg border px-3 text-sm transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 lg:min-h-9',
                                k.id === wert ? 'border-rose-300 bg-rose-50 font-semibold text-rose-700' : 'border-slate-200 bg-white text-slate-700 hover:border-rose-300 hover:text-rose-700')}>
                            {k.bezeichnung}
                        </button>
                    ))}
                </div>
            )}
            <SearchableSelect ariaLabel={beschriftung} disabled={disabled} options={optionen}
                value={wert === null ? '' : String(wert)} onChange={(neu) => waehle(neu ? Number(neu) : null)}
                placeholder="z. B. Material, Tanken, Porto" searchPlaceholder="Name oder Kontonummer" keineTrefferText="Kein Konto gefunden." leerenText="Konto entfernen" />
        </div>
    );
}
