import type { ReactNode } from 'react';
import { BarChart3, HandCoins, Package, Receipt, TrendingUp, Users, Wallet, type LucideIcon } from 'lucide-react';
import { Card } from '../../components/ui/card';
import { HintergrundInfo } from '../../components/ui/info-button';
import { formatEur } from '../../lib/dezimalZahl';
import { cn } from '../../lib/utils';
import type { ErfolgsSumme } from './erfolgsRechnung';

interface KarteProps {
    titel: string;
    icon: LucideIcon;
    /** Betrag; `null` = für diesen Nutzer nicht sichtbar, `undefined` = keine Daten. */
    wert: number | null | undefined;
    laedt: boolean;
    unterzeile?: string;
    info?: ReactNode;
    /** Gewinn: grün bzw. rot je nach Vorzeichen. */
    ergebnis?: boolean;
}

function KennzahlKarte({ titel, icon: Icon, wert, laedt, unterzeile, info, ergebnis }: KarteProps) {
    const zeigtBetrag = !laedt && typeof wert === 'number';
    const positiv = zeigtBetrag && wert >= 0;
    const ton = ergebnis && zeigtBetrag
        ? (positiv ? 'text-emerald-700' : 'text-red-700')
        : 'text-slate-900';

    return (
        <Card
            role="group"
            aria-label={titel}
            aria-busy={laedt || undefined}
            className={cn(
                'p-4 flex flex-col gap-1 min-w-0',
                ergebnis && zeigtBetrag && (positiv ? 'bg-emerald-50 border-emerald-200' : 'bg-red-50 border-red-200'),
            )}
        >
            <div className="flex h-6 items-center gap-1.5">
                <Icon className={cn('w-4 h-4 shrink-0', ergebnis && zeigtBetrag ? ton : 'text-slate-500')} aria-hidden />
                <p className="text-xs font-semibold uppercase text-slate-600">{titel}</p>
                {info}
            </div>
            <Wert laedt={laedt} wert={wert} ton={ton} />
            {unterzeile && <p className="text-xs text-slate-500">{unterzeile}</p>}
        </Card>
    );
}

function Wert({ laedt, wert, ton }: { laedt: boolean; wert: number | null | undefined; ton: string }) {
    if (laedt) return <div className="h-7 w-28 max-w-full rounded bg-slate-100 motion-safe:animate-pulse" />;
    if (wert === null) return <p className="text-sm leading-snug text-slate-500">Nur für Admins und Geschäftsführer sichtbar</p>;
    if (wert === undefined) return <p className="text-lg font-bold text-slate-500">–</p>;
    return <p className={cn('text-lg font-bold tabular-nums', ton)}>{formatEur(wert)}</p>;
}

const GEWINN_INFO = (
    <HintergrundInfo
        titel="So wird der Gewinn gerechnet"
        hintergrund="Von den bezahlten Kundenrechnungen (netto) werden die bezahlten Eingangsrechnungen und die gezahlten Löhne abgezogen. Die Löhne kommen aus den Lohnabrechnungen, mit Arbeitgeberanteil und Beitrag zur Berufsgenossenschaft."
        wirkung="Die Zahl zeigt, was im Betrieb übrig geblieben ist. Ihre eigenen Stunden und die Stundensätze aus der Kalkulation werden hier nicht abgezogen. Ausgaben, die nur im Kassenbuch stehen, sind noch nicht enthalten."
    />
);

const LOEHNE_INFO = (
    <HintergrundInfo
        titel="Woher kommen die Löhne?"
        hintergrund="Zu jeder Lohnabrechnung des Monats wird der Bruttolohn genommen. Arbeitgeberanteil zur Sozialversicherung und Beitrag zur Berufsgenossenschaft werden nach den hinterlegten Sätzen dazugerechnet, nicht aus der Abrechnung abgelesen. Für Jahre mit eingetragenem BG-Bescheid zählt genau der Beitrag laut Bescheid, verteilt nach den Löhnen der Monate. Für die anderen Jahre gilt der Satz für die Kalkulation (Firma → Unfallversicherung)."
        wirkung="Fehlt für einen Monat die Lohnabrechnung, fehlen diese Löhne in der Rechnung und der Gewinn sieht zu hoch aus. Die Seite weist dann darauf hin. Erfassen Sie Bescheide der Berufsgenossenschaft oder der Krankenkasse zusätzlich als Eingangsrechnung, zählen diese Beträge doppelt."
    />
);

/**
 * Kennzahl-Karten der Erfolgsanalyse. `erfolg` = null heißt: keine Zahlen
 * geladen (Fehler wird von der Seite per Toast gemeldet).
 */
export function ErfolgsKennzahlen({ erfolg, laedt }: { erfolg: ErfolgsSumme | null; laedt: boolean }) {
    return (
        <div className="grid grid-cols-2 sm:grid-cols-4 lg:grid-cols-7 gap-3">
            <KennzahlKarte titel="Gewinn" icon={TrendingUp} wert={erfolg?.gewinn} laedt={laedt} info={GEWINN_INFO} ergebnis />
            <KennzahlKarte titel="Brutto" icon={Wallet} wert={erfolg?.brutto} laedt={laedt} />
            <KennzahlKarte titel="Netto" icon={BarChart3} wert={erfolg?.netto} laedt={laedt} />
            <KennzahlKarte titel="MwSt" icon={Receipt} wert={erfolg?.mwst} laedt={laedt} />
            <KennzahlKarte titel="Einkauf" icon={Package} wert={erfolg?.einkauf} laedt={laedt} unterzeile="Bezahlte Eingangsrechnungen" />
            <KennzahlKarte titel="Löhne" icon={Users} wert={erfolg?.loehne} laedt={laedt} unterzeile="Laut Lohnabrechnung" info={LOEHNE_INFO} />
            <KennzahlKarte titel="Ausgaben" icon={HandCoins} wert={erfolg?.ausgaben} laedt={laedt} unterzeile="Einkauf und Löhne" />
        </div>
    );
}
