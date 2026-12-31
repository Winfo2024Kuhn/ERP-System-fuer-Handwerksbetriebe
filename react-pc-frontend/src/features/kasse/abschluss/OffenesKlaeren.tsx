import { AlertCircle, CalendarClock, CircleCheck } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { EhegattengehaltInfo } from '../gehalt/EhegattengehaltInfo';
import type { AbschlussVorschau, FaelligesGehalt } from '../kasseTypen';
import { offenePunkte, type AbschlussStapel, type OffenerPunkt } from './abschluss';

interface Props {
    vorschau: AbschlussVorschau;
    gehalt: FaelligesGehalt | null;
    onPruefen: (stapel: AbschlussStapel) => void;
    onGehalt: () => void;
}

/** Handy: Der Knopf steht unter dem Text, daneben würde er auf schmalen Geräten den Text und den InfoButton überdecken. */
const ZEILEN_TEXT = 'min-w-0 flex-1 max-sm:basis-[calc(100%-2.5rem)]';
const ZEILEN_KNOPF = 'max-sm:min-h-11 max-sm:w-full';

/** Schritt 1: was den Abschluss aufhält, je Zeile mit einem Knopf direkt zur Stelle. */
export function OffenesKlaeren({ vorschau, gehalt, onPruefen, onGehalt }: Props) {
    const punkte = offenePunkte(vorschau);
    // Ohne Bewegung in der Kasse gab es womöglich gar keinen Bon.
    const fertig = vorschau.anzahlUngeprueftBar === 0 && vorschau.anzahlOhneDatumBar === 0 && vorschau.anfangsbestand !== vorschau.endbestand ? 'Alle Bar-Bons sind geprüft'
        : punkte.length === 0 ? 'Nichts mehr offen' : null;
    const wege: Record<OffenerPunkt['art'], { knopf: string; stapel: AbschlussStapel } | null> = {
        BAR: { knopf: 'Bons prüfen', stapel: 'bar' },
        SONSTIGE: { knopf: 'Belege prüfen', stapel: 'belege' },
        OHNE_DATUM: { knopf: 'Datum eintragen', stapel: 'ohnedatum' },
        ANDERES: null,
    };
    return (
        <ul aria-label="Offenes klären" className="space-y-2">
            {punkte.map(({ art, text }) => {
                const weg = wege[art];
                return (
                    <li key={text} className="flex flex-wrap items-center gap-3 rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm">
                        <AlertCircle className="h-5 w-5 shrink-0 text-amber-700" aria-hidden="true" />
                        <span className={`${ZEILEN_TEXT} font-medium text-amber-950`}>{text}</span>
                        {weg && <Button type="button" variant="outline" size="sm" className={ZEILEN_KNOPF} onClick={() => onPruefen(weg.stapel)}>{weg.knopf}</Button>}
                    </li>
                );
            })}
            {fertig && (
                <li className="flex items-center gap-3 rounded-lg border border-slate-200 p-3 text-sm text-slate-700">
                    <CircleCheck className="h-5 w-5 shrink-0 text-emerald-600" aria-hidden="true" />{fertig}
                </li>
            )}
            {gehalt && (
                <li className="flex flex-wrap items-center gap-3 rounded-lg border border-slate-200 p-3 text-sm">
                    <CalendarClock className="h-5 w-5 shrink-0 text-slate-500" aria-hidden="true" />
                    <div className={ZEILEN_TEXT}>
                        <p className="flex items-center gap-1 font-medium text-slate-900">Ehegattengehalt ist noch nicht {gehalt.zahlweg === 'BAR' ? 'übergeben' : 'überwiesen'}<EhegattengehaltInfo /></p>
                        <p className="text-slate-600">Das Gehalt hält den Abschluss nicht auf.</p>
                    </div>
                    <Button type="button" variant="outline" size="sm" className={ZEILEN_KNOPF} onClick={onGehalt}>{gehalt.zahlweg === 'BAR' ? 'Geld übergeben' : 'Überweisung eintragen'}</Button>
                </li>
            )}
        </ul>
    );
}
