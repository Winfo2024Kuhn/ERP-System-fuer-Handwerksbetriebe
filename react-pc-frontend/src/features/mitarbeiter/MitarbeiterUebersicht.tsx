import { AlertCircle, Building2, Calendar, Plus, User, Users } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { SeitenLeiste } from '../../components/ui/seiten-leiste';
import { SuchFeld } from '../../components/ui/such-feld';
import { cn } from '../../lib/utils';
import { MITARBEITER_JE_SEITE } from './mitarbeiterSeite';
import type { Mitarbeiter } from './mitarbeiterTypen';
import type { MitarbeiterSeiteStand } from './useMitarbeiterSeite';

interface Props {
    liste: MitarbeiterSeiteStand;
    onNeu: () => void;
    onOeffnen: (m: Mitarbeiter) => void;
}

const RASTER = 'grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4 gap-6';

/**
 * Übersicht der Mitarbeiter als Karten, seitenweise (24 je Seite) mit Suche beim Server.
 * Laden, Fehler und „nichts gefunden“ sehen verschieden aus; beim Blättern bleibt die alte Seite gedimmt stehen.
 */
export function MitarbeiterUebersicht({ liste, onNeu, onOeffnen }: Props) {
    return (
        <div className="space-y-6">
            <div className="flex flex-col md:flex-row justify-between gap-4 md:items-end mb-8">
                <div>
                    <p className="text-sm font-semibold text-rose-600 uppercase tracking-wide">
                        Stammdaten
                    </p>
                    <h1 className="text-3xl font-bold text-slate-900 uppercase">
                        MITARBEITER
                    </h1>
                    <p className="text-slate-500 mt-1">
                        Verwaltung der Mitarbeiter und Dokumente
                    </p>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                    <SuchFeld wert={liste.suche} onSuche={liste.setzeSuche} beschriftung="Mitarbeiter suchen"
                        platzhalter="Name oder E-Mail" className="w-72" />
                    <Button onClick={onNeu}>
                        <Plus aria-hidden className="w-4 h-4" /> Neu
                    </Button>
                </div>
            </div>
            <UebersichtInhalt liste={liste} onNeu={onNeu} onOeffnen={onOeffnen} />
        </div>
    );
}

function UebersichtInhalt({ liste, onNeu, onOeffnen }: Props) {
    if (liste.eintraege.length === 0) {
        if (liste.laedt) return <PlatzhalterKarten />;
        if (liste.fehler) return <LadeFehler text={liste.fehler} onNochmal={liste.neuLaden} />;
        return <Leer suche={liste.suche} onSucheLeeren={() => liste.setzeSuche('')} onNeu={onNeu} />;
    }
    return (
        <>
            <div className={cn(RASTER, liste.veraltet && 'opacity-60')} aria-busy={liste.laedt}>
                {liste.eintraege.map((m) => <MitarbeiterKarte key={m.id} m={m} onOeffnen={() => onOeffnen(m)} />)}
            </div>
            <SeitenLeiste seite={liste.seite} seitenGroesse={MITARBEITER_JE_SEITE} gesamt={liste.gesamt} einheit="Mitarbeiter"
                laedt={liste.laedt} onSeite={liste.setzeSeite} />
        </>
    );
}

function PlatzhalterKarten() {
    return (
        <div role="status" aria-label="Mitarbeiter werden geladen" className={RASTER}>
            {Array.from({ length: 8 }, (_, i) => (
                <div key={i} className="h-40 rounded-lg border border-slate-200 bg-slate-100 motion-safe:animate-pulse" />
            ))}
        </div>
    );
}

function LadeFehler({ text, onNochmal }: { text: string; onNochmal: () => void }) {
    return (
        <div role="alert" className="flex flex-col items-center gap-3 rounded-lg border border-slate-200 bg-white py-12 text-center">
            <AlertCircle aria-hidden className="h-8 w-8 text-red-600" />
            <p className="text-slate-800">{text}</p>
            <Button variant="outline" size="sm" onClick={onNochmal}>Erneut versuchen</Button>
        </div>
    );
}

function Leer({ suche, onSucheLeeren, onNeu }: { suche: string; onSucheLeeren: () => void; onNeu: () => void }) {
    return (
        <div className="flex flex-col items-center gap-3 rounded-lg border border-dashed border-slate-200 bg-slate-50 py-12 text-center">
            <Users aria-hidden className="h-10 w-10 text-slate-300" />
            <p className="font-medium text-slate-800">{suche ? 'Keine Mitarbeiter gefunden' : 'Noch keine Mitarbeiter'}</p>
            {suche ? (
                <>
                    <p className="text-sm text-slate-600">Zu „{suche}“ passt kein Mitarbeiter.</p>
                    <Button variant="outline" size="sm" onClick={onSucheLeeren}>Suche leeren</Button>
                </>
            ) : (
                <Button variant="outline" size="sm" onClick={onNeu}><Plus aria-hidden className="h-4 w-4" />Mitarbeiter anlegen</Button>
            )}
        </div>
    );
}

function MitarbeiterKarte({ m, onOeffnen }: { m: Mitarbeiter; onOeffnen: () => void }) {
    return (
        <Card
            className="p-6 cursor-pointer hover:border-rose-200 transition-colors group"
            onClick={onOeffnen}
        >
            <div className="flex items-start justify-between mb-4">
                <div className="w-10 h-10 rounded-full bg-rose-100 flex items-center justify-center text-rose-600 border border-rose-200 group-hover:bg-rose-600 group-hover:text-white transition-colors">
                    <User className="w-5 h-5" />
                </div>
            </div>
            {/* Nachname und Vorname als zwei Zeilen; das Leerzeichen dazwischen hält den Namen für Vorleser zusammen. */}
            <h3 className="text-lg font-bold text-slate-900 mb-1 break-words">
                <span className="block">{m.nachname}</span>{' '}
                <span className="block">{m.vorname}</span>
            </h3>
            {m.abteilungNames && (
                <p className="text-sm text-rose-600 font-medium mb-2 flex items-center gap-1">
                    <Building2 className="w-3 h-3 shrink-0" />
                    <span className="min-w-0 break-words">{m.abteilungNames}</span>
                </p>
            )}
            <div className="flex items-center gap-4 text-sm text-slate-600">
                {m.geburtstag && (
                    <span className="flex items-center gap-1">
                        <Calendar className="w-3 h-3" />
                        {new Date(m.geburtstag).toLocaleDateString()}
                    </span>
                )}
                {m.jahresUrlaub && (
                    <span className="flex items-center gap-1 text-rose-600 bg-rose-50 px-2 py-0.5 rounded text-xs font-medium border border-rose-100">
                        <Calendar className="w-3 h-3" />
                        {m.jahresUrlaub} Tage Urlaub
                    </span>
                )}
            </div>
        </Card>
    );
}
