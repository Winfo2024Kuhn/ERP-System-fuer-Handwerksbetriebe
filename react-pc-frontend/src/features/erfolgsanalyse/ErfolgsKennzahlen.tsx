import { useId, type ReactNode } from 'react';
import { AlertTriangle, ChevronRight, HandCoins, Home, Package, Percent, Receipt, TrendingUp, Users, Wallet, type LucideIcon } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { HintergrundInfo } from '../../components/ui/info-button';
import { formatEur } from '../../lib/dezimalZahl';
import { cn } from '../../lib/utils';
import { FesteKostenInfo, KassenbonsInfo, KundenabzuegeInfo } from './erfolgsInfos';
import type { ErfolgsSumme } from './erfolgsRechnung';

interface KarteProps {
    titel: string;
    icon: LucideIcon;
    /** Betrag; `null` = für diesen Nutzer nicht sichtbar, `undefined` = keine Daten. */
    wert: number | null | undefined;
    laedt: boolean;
    unterzeile?: string;
    info?: ReactNode;
    /** „Bleibt übrig“: grün bzw. rot je nach Vorzeichen. */
    ergebnis?: boolean;
    /** Text, wenn der Betrag nicht sichtbar ist (`wert === null`). */
    nichtSichtbar?: string;
    /** Macht Betrag und Unterzeile zu einem Knopf; `name` sagt Screenreadern als Beschreibung, was er tut. */
    aktion?: { name: string; onClick: () => void };
    /** ID eines Hinweises außerhalb der Kachel, der zu ihr gehört. */
    beschreibungId?: string;
}

function KennzahlKarte({ titel, icon: Icon, wert, laedt, unterzeile, info, ergebnis, nichtSichtbar, aktion, beschreibungId }: KarteProps) {
    const aktionId = useId();
    const zeigtBetrag = !laedt && typeof wert === 'number';
    const positiv = zeigtBetrag && wert >= 0;
    const ton = ergebnis && zeigtBetrag
        ? (positiv ? 'text-emerald-700' : 'text-red-700')
        : 'text-slate-900';
    const inhalt = (
        <>
            <Wert laedt={laedt} wert={wert} ton={ton} nichtSichtbar={nichtSichtbar} />
            {unterzeile && <p className="text-xs text-slate-500">{unterzeile}</p>}
        </>
    );

    return (
        <Card
            role="group"
            aria-label={titel}
            aria-describedby={beschreibungId}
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
            {aktion ? (
                <button
                    type="button"
                    aria-describedby={aktionId}
                    onClick={aktion.onClick}
                    className="group -mx-2 -my-1 flex items-end justify-between gap-2 rounded-md px-2 py-1 text-left transition-colors hover:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                >
                    <span className="min-w-0">{inhalt}</span>
                    <ChevronRight className="mb-0.5 h-4 w-4 shrink-0 text-slate-400 group-hover:text-rose-600" aria-hidden />
                </button>
            ) : inhalt}
            {aktion && <span id={aktionId} className="sr-only">{aktion.name}</span>}
        </Card>
    );
}

function Wert({ laedt, wert, ton, nichtSichtbar = 'Nur mit Recht auf Löhne sichtbar' }: { laedt: boolean; wert: number | null | undefined; ton: string; nichtSichtbar?: string }) {
    if (laedt) return <div className="h-7 w-28 max-w-full rounded bg-slate-100 motion-safe:animate-pulse" />;
    if (wert === null) return <p className="text-sm leading-snug text-slate-500">{nichtSichtbar}</p>;
    if (wert === undefined) return <p className="text-lg font-bold text-slate-500">–</p>;
    return <p className={cn('text-lg font-bold tabular-nums', ton)}>{formatEur(wert)}</p>;
}

/** Amber Hinweis unter den Kacheln, solange noch keine festen Kosten eingetragen sind (beschreibt die „Bleibt übrig“-Kachel). */
function FesteKostenFehlen({ id, onEintragen }: { id: string; onEintragen?: () => void }) {
    return (
        <div role="status" className="flex flex-wrap items-center gap-3 rounded-lg border border-amber-200 bg-amber-50 px-4 py-2.5 text-sm text-amber-900">
            <AlertTriangle className="h-4 w-4 shrink-0 text-amber-600" aria-hidden />
            <span id={id} className="min-w-0 flex-1">Feste Kosten fehlen noch. „Bleibt übrig“ ist dadurch zu hoch.</span>
            {onEintragen && (
                <Button type="button" variant="outline" size="sm" onClick={onEintragen}>Jetzt eintragen</Button>
            )}
        </div>
    );
}

const BLEIBT_UEBRIG_INFO = (
    <HintergrundInfo
        titel="So wird „Bleibt übrig“ gerechnet"
        hintergrund="Vom Umsatz (netto) aller gebuchten oder verschickten Kundenrechnungen, auch der noch nicht bezahlten, werden die bezahlten Eingangsrechnungen, die geprüften Kassenbons und Barausgaben ohne Lieferantenrechnung, die gezahlten Löhne und die festen Kosten abgezogen. Skonto und Nachlässe deiner Kunden gehen ebenfalls ab. Die Löhne kommen aus den Lohnabrechnungen, mit Arbeitgeberanteil und Beitrag zur Berufsgenossenschaft. Im laufenden Jahr zählen die Monate bis heute."
        wirkung="Die Zahl zeigt, was im Betrieb übrig geblieben ist. Deine eigenen Stunden und die Stundensätze aus der Kalkulation werden hier nicht abgezogen. Noch nicht geprüfte Belege fehlen. Steuern sind noch nicht abgezogen. Die Auswertung deines Steuerberaters ersetzt die Zahl nicht."
    />
);

const LOEHNE_INFO = (
    <HintergrundInfo
        titel="Woher kommen die Löhne?"
        hintergrund="Zu jeder Lohnabrechnung des Monats wird der Bruttolohn genommen. Arbeitgeberanteil zur Sozialversicherung und Beitrag zur Berufsgenossenschaft werden nach den hinterlegten Sätzen dazugerechnet, nicht aus der Abrechnung abgelesen. Für Jahre mit eingetragenem BG-Bescheid zählt genau der Beitrag laut Bescheid, verteilt nach den Löhnen der Monate. Für die anderen Jahre gilt der Satz für die Kalkulation (Firma → Unfallversicherung)."
        wirkung="Fehlt für einen Monat die Lohnabrechnung, fehlen diese Löhne in der Rechnung und „Bleibt übrig“ sieht zu hoch aus. Die Seite weist dann darauf hin. Erfasst du Bescheide der Berufsgenossenschaft oder der Krankenkasse zusätzlich als Eingangsrechnung, zählen diese Beträge doppelt."
    />
);

interface Props {
    erfolg: ErfolgsSumme | null;
    laedt: boolean;
    /** Öffnet den Dialog „Was zahlst du regelmäßig ohne Rechnung?“. */
    onFesteKosten?: () => void;
    /** Noch keine festen Kosten eingetragen: „Bleibt übrig“-Kachel warnt. */
    festeKostenFehlen?: boolean;
}

/**
 * Kennzahl-Karten der Erfolgsanalyse in zwei Reihen: oben „Bleibt übrig“, Umsatz (netto), Skonto & Nachlässe (nur wenn
 * Kunden etwas abgezogen haben) und Ausgaben;
 * unten die Ausgaben einzeln (Einkauf, Kassenbons & Barausgaben, Löhne, feste Kosten). `erfolg` = null heißt: keine Zahlen
 * geladen (Fehler wird von der Seite per Toast gemeldet).
 */
export function ErfolgsKennzahlen({ erfolg, laedt, onFesteKosten, festeKostenFehlen }: Props) {
    const hinweisId = useId();
    const mitAbzug = !laedt && !!erfolg?.kundenabzuege;
    const warnt = !laedt && !!festeKostenFehlen;
    return (
        <div className="flex flex-col gap-3">
            <div className={cn('grid gap-3', mitAbzug ? 'grid-cols-4' : 'grid-cols-3')}>
                <KennzahlKarte titel="Bleibt übrig" icon={TrendingUp} wert={erfolg?.bleibtUebrig} laedt={laedt} unterzeile={mitAbzug ? 'Nach allen Abzügen, vor Steuern' : 'Umsatz minus Ausgaben, vor Steuern'} info={BLEIBT_UEBRIG_INFO} ergebnis beschreibungId={warnt ? hinweisId : undefined} />
                <KennzahlKarte titel="Umsatz (netto)" icon={Wallet} wert={erfolg?.netto} laedt={laedt} unterzeile="Gestellte Kundenrechnungen" />
                {mitAbzug && <KennzahlKarte titel="Skonto & Nachlässe" icon={Percent} wert={erfolg?.kundenabzuege} laedt={laedt} unterzeile="Von Kunden abgezogen, netto" info={<KundenabzuegeInfo />} />}
                <KennzahlKarte titel="Ausgaben" icon={HandCoins} wert={erfolg?.ausgaben} laedt={laedt} unterzeile={mitAbzug ? 'Summe der vier Posten darunter' : 'Einkauf, Kassenbons, Löhne und feste Kosten'} />
            </div>
            <div className="grid grid-cols-4 gap-3">
                <KennzahlKarte titel="Einkauf" icon={Package} wert={erfolg?.einkauf} laedt={laedt} unterzeile="Bezahlte Eingangsrechnungen" />
                <KennzahlKarte titel="Kassenbons & Barausgaben" icon={Receipt} wert={erfolg?.belegausgaben} laedt={laedt} unterzeile="Geprüft, ohne Lieferantenrechnung" info={<KassenbonsInfo />} />
                <KennzahlKarte titel="Löhne" icon={Users} wert={erfolg?.loehne} laedt={laedt} unterzeile="Laut Lohnabrechnung" info={LOEHNE_INFO} />
                <KennzahlKarte
                    titel="Feste Kosten" icon={Home} wert={erfolg?.festeKosten} laedt={laedt}
                    unterzeile="Miete, Versicherung & Co." info={<FesteKostenInfo />} nichtSichtbar="Nicht sichtbar"
                    aktion={onFesteKosten ? { name: 'Feste Kosten eintragen', onClick: onFesteKosten } : undefined}
                />
            </div>
            {warnt && <FesteKostenFehlen id={hinweisId} onEintragen={onFesteKosten} />}
        </div>
    );
}
