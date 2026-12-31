import type { ReactNode } from 'react';
import { HandCoins, ListChecks, Smartphone } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { formatDatum, heuteIso } from '../../lib/datum';
import { formatEur } from '../../lib/dezimalZahl';
import { EhegattengehaltInfo } from './gehalt/EhegattengehaltInfo';
import type { FaelligesGehalt, KasseUebersicht } from './kasseTypen';

/** „Jetzt dran“: nur sichtbar, wenn wirklich etwas wartet. */
export function KasseHinweise({ uebersicht, onPruefen, onGehalt }: { uebersicht: KasseUebersicht | null; onPruefen: () => void; onGehalt: () => void }) {
    const bons = uebersicht?.barOffen;
    const gehalt = uebersicht?.ehegattengehalt;
    if (!bons?.anzahl && !gehalt) return null;
    return (
        <Card>
            <section aria-label="Jetzt dran" className="divide-y divide-slate-100">
                {bons && bons.anzahl > 0 && (
                    <Zeile symbol={<Smartphone className="h-5 w-5" aria-hidden="true" />} titel={bons.anzahl === 1 ? '1 Bar-Bon wartet auf Prüfung' : `${bons.anzahl} Bar-Bons warten auf Prüfung`}
                        text={`Zusammen ${formatEur(bons.summe)}. Noch nicht vom Bestand abgezogen.`}>
                        <Button type="button" variant="outline" size="sm" className="max-sm:min-h-11 max-sm:w-full" onClick={onPruefen}><ListChecks className="h-4 w-4" aria-hidden="true" />Bons prüfen</Button>
                    </Zeile>
                )}
                {gehalt && (
                    <Zeile symbol={<HandCoins className="h-5 w-5" aria-hidden="true" />} titel={gehaltTitel(gehalt)} info={<EhegattengehaltInfo />} text={gehaltText(gehalt)}>
                        <Button type="button" variant="outline" size="sm" className="max-sm:min-h-11 max-sm:w-full" onClick={onGehalt}><HandCoins className="h-4 w-4" aria-hidden="true" />{gehalt.zahlweg === 'BAR' ? 'Geld übergeben' : 'Überweisung eintragen'}</Button>
                    </Zeile>
                )}
            </section>
        </Card>
    );
}

const gehaltTitel = ({ faelligAm }: FaelligesGehalt) => faelligAm === heuteIso() ? 'Ehegattengehalt ist heute fällig' : `Ehegattengehalt war am ${formatDatum(faelligAm)} fällig`;

function gehaltText({ name, betrag, zahlweg, hindernis, weitereOffen }: FaelligesGehalt): string {
    if (hindernis) return hindernis;
    const wer = [name, betrag === null ? null : formatEur(betrag)].filter(Boolean).join(', ');
    const wann = zahlweg === 'BAR' ? 'Wird erst gebucht, wenn du das Geld übergeben hast.' : 'Wird erst eingetragen, wenn du die Überweisung bestätigst.';
    const mehr = weitereOffen === 0 ? '' : weitereOffen === 1 ? ' Danach ist noch 1 Monat offen.' : ` Danach sind noch ${weitereOffen} Monate offen.`;
    return `${wer}. ${wann}${mehr}`;
}

function Zeile({ symbol, titel, info, text, children }: { symbol: ReactNode; titel: string; info?: ReactNode; text: string; children: ReactNode }) {
    return (
        <div className="flex flex-wrap items-center gap-x-4 gap-y-3 p-4">
            <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-slate-100 text-slate-700">{symbol}</span>
            <div className="min-w-0 flex-1 basis-56">
                <p className="flex items-center gap-1 font-medium text-slate-900">{titel}{info}</p>
                <p className="text-sm text-slate-600">{text}</p>
            </div>
            {children}
        </div>
    );
}
