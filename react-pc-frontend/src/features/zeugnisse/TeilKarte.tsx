import { Button } from '../../components/ui/button';
import { StatusChip } from '../../components/ui/status-chip';
import { MaterialAktionen } from './MaterialAktionen';
import { MaterialKnopf } from './MaterialKnopf';
import type { MaterialZiel } from './zeugnisApi';
import { seitenText } from './zeugnisTexte';
import type { Teil, Zeile } from './zeugnisTypen';
import { ZeugnisZeile } from './ZeugnisZeile';

interface Props {
    teil: Teil;
    darfBearbeiten: boolean;
    /** Material von Hand eintragen, ändern und löschen. */
    darfMaterial: boolean;
    /** „Material hinzufügen“ steht schon im Hinweis über den Teilen. */
    ohneHinzufuegen: boolean;
    /** Das Programm konnte das Zeugnis nicht lesen. */
    nichtGelesen: boolean;
    onZeile: (zeile: Zeile) => void;
    onMaterial: (ziel: MaterialZiel) => void;
    onNeuLaden: () => void;
    onOeffnen: () => void;
}

/** Ein einzelnes Zeugnis der PDF mit seinen Erzeugnissen. */
export function TeilKarte({ teil, darfBearbeiten, darfMaterial, ohneHinzufuegen, nichtGelesen, onZeile, onMaterial, onNeuLaden, onOeffnen }: Props) {
    return (
        <article aria-label={teil.bezeichnung} className="rounded-lg border border-slate-200">
            <header className="flex items-start justify-between gap-2 rounded-t-lg border-b border-slate-200 bg-slate-50 px-3 py-2">
                <div className="min-w-0">
                    <h4 className="break-words text-sm font-semibold text-slate-900">{teil.bezeichnung}</h4>
                    <p className="text-sm text-slate-600">{[seitenText(teil.seiten), teil.art && `Zeugnis ${teil.art}`].filter(Boolean).join(' · ')}</p>
                    {teil.unsicher && <StatusChip art="achtung">Bitte prüfen</StatusChip>}
                </div>
                <Button type="button" variant="ghost" size="sm" className="shrink-0" onClick={onOeffnen} aria-label={`Zeugnis „${teil.bezeichnung}“ öffnen`}>Öffnen</Button>
            </header>
            {teil.zeilen.length === 0
                ? <p className="px-3 py-3 text-sm text-slate-500">{nichtGelesen ? 'Noch kein Material eingetragen.' : 'Auf diesen Seiten wurde kein Material gefunden.'}</p>
                : (
                    <ul className="divide-y divide-slate-100">
                        {teil.zeilen.map(zeile => (
                            <li key={zeile.id} className="px-3 py-3">
                                <ZeugnisZeile zeile={zeile} darfBearbeiten={darfBearbeiten} onGeaendert={onZeile}
                                    aktionen={darfMaterial && zeile.vonHand && <MaterialAktionen zeile={zeile} onBearbeiten={() => onMaterial({ teil, zeile })} onGeloescht={onNeuLaden} />} />
                            </li>
                        ))}
                    </ul>
                )}
            {darfMaterial && !ohneHinzufuegen && (
                <div className="border-t border-slate-100 px-3 py-2"><MaterialKnopf onClick={() => onMaterial({ teil, zeile: null })} variant="ghost" className="-ml-3" /></div>
            )}
        </article>
    );
}
