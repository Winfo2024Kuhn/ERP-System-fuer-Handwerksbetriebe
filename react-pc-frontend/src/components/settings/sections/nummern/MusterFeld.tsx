import { useId, useLayoutEffect, useRef } from 'react';
import { Input } from '../../../ui/input';
import { Label } from '../../../ui/label';
import { HintergrundInfo } from '../../../ui/info-button';
import { aktuellesJahr } from '../../../../lib/datum';
import { fuegeBausteinEin, loescheBausteinVorMarke, musterBausteine, type MusterBaustein } from './bausteine';
import { NUMMERN_INFOS } from './nummernInfos';

interface MusterFeldProps {
    muster: string;
    onChange: (muster: string) => void;
}

/** Muster der Nummer: frei tippen oder Bausteine anklicken, die an der Schreibmarke landen. */
export function MusterFeld({ muster, onChange }: MusterFeldProps) {
    const id = useId();
    const feldRef = useRef<HTMLInputElement>(null);
    /** Schreibmarke im Feld. null: noch nie im Feld gewesen, dann kommt der Baustein ans Ende. */
    const markeRef = useRef<{ start: number; ende: number } | null>(null);
    const neueMarkeRef = useRef<number | null>(null);

    // React setzt die Schreibmarke beim Ändern des Werts ans Ende, darum danach zurückstellen.
    useLayoutEffect(() => {
        if (neueMarkeRef.current === null) return;
        feldRef.current?.setSelectionRange(neueMarkeRef.current, neueMarkeRef.current);
        neueMarkeRef.current = null;
    }, [muster]);

    const setzen = (neu: { muster: string; marke: number }) => {
        neueMarkeRef.current = neu.marke;
        markeRef.current = { start: neu.marke, ende: neu.marke };
        onChange(neu.muster);
    };

    const merken = () => {
        const feld = feldRef.current;
        if (feld) markeRef.current = { start: feld.selectionStart ?? muster.length, ende: feld.selectionEnd ?? muster.length };
    };

    const bausteine = musterBausteine(aktuellesJahr());
    const knopf = (b: MusterBaustein) => (
        <button
            key={b.wert}
            type="button"
            aria-label={`${b.text} einfügen`}
            title={`${b.text} einfügen`}
            // Der Klick nimmt dem Feld nicht den Fokus, die Schreibmarke bleibt sichtbar.
            onMouseDown={(e) => e.preventDefault()}
            onClick={() => setzen(fuegeBausteinEin(muster, b.wert, markeRef.current?.start ?? muster.length, markeRef.current?.ende ?? muster.length))}
            className="min-w-8 rounded-lg border border-slate-200 bg-white px-2 py-1 text-sm text-slate-700 transition-colors hover:border-rose-300 hover:bg-rose-50 hover:text-rose-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
        >
            {b.text}
        </button>
    );

    return (
        <div>
            <Label htmlFor={id}>Muster</Label>
            <Input
                id={id}
                ref={feldRef}
                value={muster}
                maxLength={40}
                autoComplete="off"
                spellCheck={false}
                aria-describedby={`${id}-hilfe`}
                className="font-mono"
                onChange={(e) => { onChange(e.target.value); merken(); }}
                onSelect={merken}
                onKeyDown={(e) => {
                    const feld = e.currentTarget;
                    if (e.key !== 'Backspace' || e.altKey || e.metaKey || e.ctrlKey || feld.selectionStart !== feld.selectionEnd) return;
                    const neu = loescheBausteinVorMarke(muster, feld.selectionStart ?? 0);
                    if (!neu) return;
                    e.preventDefault();
                    setzen(neu);
                }}
            />
            <p id={`${id}-hilfe`} className="mt-1 text-xs text-slate-500">
                Klick einen Baustein an, um ihn einzufügen. Dazwischen gehen Buchstaben, Ziffern und - / . _
            </p>
            <div className="mt-2 flex flex-wrap items-center gap-1.5">
                {bausteine.filter((b) => b.wert.startsWith('{')).map((b) => (
                    <span key={b.wert} className="inline-flex items-center">
                        {knopf(b)}
                        {b.wert.startsWith('{KJ') && <HintergrundInfo {...NUMMERN_INFOS.kundeImJahr} />}
                    </span>
                ))}
                {/* Trennzeichen bleiben beim Umbrechen zusammen. */}
                <span className="inline-flex gap-1.5">{bausteine.filter((b) => !b.wert.startsWith('{')).map(knopf)}</span>
            </div>
        </div>
    );
}
