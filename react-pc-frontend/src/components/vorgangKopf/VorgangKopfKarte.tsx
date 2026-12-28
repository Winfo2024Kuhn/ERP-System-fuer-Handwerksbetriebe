import type { ReactNode } from 'react';
import { ArrowLeft, type LucideIcon } from 'lucide-react';
import { Button } from '../ui/button';
import { Card } from '../ui/card';

export interface KopfZeile {
    /** Stabiler React-Schlüssel, z. B. „kunde“. */
    schluessel: string;
    symbol: LucideIcon;
    text: ReactNode;
}

interface VorgangKopfKarteProps {
    onBack: () => void;
    /** Großes Symbol im rosa Kreis links (Projekt: Koffer, Anfrage: Blatt). */
    symbol: LucideIcon;
    titel: ReactNode;
    /** Kleine Schilder neben dem Titel (Bezahlt, Anfragenummer …). */
    schilder?: ReactNode;
    /** Zeilen unter dem Titel (Kunde, Adresse …); leere Werte vorher weglassen. */
    zeilen: KopfZeile[];
    /** Reihe aus {@link Kennzahl}-Kacheln. */
    kennzahlen: ReactNode;
    /** Knopfblock rechts (Bearbeiten, Baustellenblatt …). */
    aktionen: ReactNode;
    /** Zeile unter allem über die ganze Breite, nur wenn es etwas zu zeigen gibt. */
    fuss?: ReactNode;
}

/**
 * Kopf-Karte der Detailseiten von Projekt und Anfrage: Zurück, Titel mit Schildern und Zeilen,
 * Kennzahlen, Knopfblock. Layout-Regeln aus dem 14-Zoll-Umbau (docs/superpowers/plans/2026-09-05-layout-14-zoll.md),
 * geprüft in e2e/projekt-detail-layout.spec.ts und e2e/anfrage-layout.spec.ts:
 * - `flex-wrap` statt starrer Zeile: bei wenig Platz rutschen zuerst die Kennzahlen unter den Titel,
 *   nie der Knopfblock aus der Karte; Kennzahlen `shrink-0`, nicht `flex-1`.
 * - Der Titelblock behält 24rem: Kommt ein vierter Knopf dazu, rutscht auf 14 Zoll der Knopfblock in die
 *   nächste Zeile, statt den Titel so schmal zu drücken, dass Wörter mitten durchreißen.
 * - `min-w-0` am Titelblock, an der `<h1>` und an jedem Zeilenwert: `break-words` senkt die
 *   Mindestbreite eines Flex-Items nicht, ohne `min-w-0` sprengt ein langes Wort die Karte.
 * - `shrink-0` an den Zeilen-Symbolen, sonst quetscht langer Text sie platt.
 * - `ml-auto` am Knopfblock: sonst fällt er beim Umbruch an den linken Kartenrand.
 */
export function VorgangKopfKarte({ onBack, symbol: Symbol, titel, schilder, zeilen, kennzahlen, aktionen, fuss }: VorgangKopfKarteProps) {
    return (
        <Card className="p-6">
            <div className="flex flex-wrap items-start gap-4">
                <div className="flex items-start gap-4 flex-1 min-w-[24rem]">
                    <Button variant="ghost" size="sm" onClick={onBack} className="-ml-2 h-auto py-1 self-start" aria-label="Zurück zur Übersicht" title="Zurück zur Übersicht">
                        <ArrowLeft className="w-5 h-5" />
                    </Button>
                    <div className="w-16 h-16 rounded-full bg-rose-100 text-rose-600 flex items-center justify-center text-xl font-bold shrink-0">
                        <Symbol className="w-8 h-8" />
                    </div>
                    <div className="min-w-0">
                        <div className="flex items-center gap-3 flex-wrap">
                            <h1 className="text-2xl font-bold text-slate-900 break-words min-w-0">{titel}</h1>
                            {schilder}
                        </div>
                        <div className="mt-1 text-slate-500 space-y-0.5">
                            {zeilen.map(({ schluessel, symbol: ZeilenSymbol, text }) => (
                                <p key={schluessel} className="flex items-center gap-2">
                                    <ZeilenSymbol className="w-4 h-4 shrink-0" /> <span className="min-w-0 break-words">{text}</span>
                                </p>
                            ))}
                        </div>
                    </div>
                </div>

                <div className="flex flex-wrap gap-x-6 gap-y-2 shrink-0">
                    {kennzahlen}
                </div>

                <div className="shrink-0 ml-auto flex flex-wrap items-start gap-2">
                    {aktionen}
                </div>
            </div>
            {fuss && <div className="mt-4 border-t border-slate-200 pt-4">{fuss}</div>}
        </Card>
    );
}
