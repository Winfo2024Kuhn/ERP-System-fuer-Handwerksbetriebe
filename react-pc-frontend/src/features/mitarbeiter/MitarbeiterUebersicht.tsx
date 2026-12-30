import { Network, Plus } from 'lucide-react';
import { Button, LinkKnopf } from '../../components/ui/button';
import { SeitenLeiste } from '../../components/ui/seiten-leiste';
import { cn } from '../../lib/utils';
import { MitarbeiterFilter } from './MitarbeiterFilter';
import { MitarbeiterKarte } from './MitarbeiterKarte';
import { LadeFehler, Leer } from './MitarbeiterUebersichtZustaende';
import { MITARBEITER_JE_SEITE } from './mitarbeiterSeite';
import type { Abteilung, Mitarbeiter } from './mitarbeiterTypen';
import type { MitarbeiterSeiteStand } from './useMitarbeiterSeite';

interface Props {
    liste: MitarbeiterSeiteStand;
    abteilungen: Abteilung[];
    /** Mitarbeiter anlegen nur Admins. */
    darfAendern: boolean;
    onNeu: () => void;
    onOeffnen: (m: Mitarbeiter) => void;
}

const RASTER = 'grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4 gap-6';

/**
 * Übersicht der Mitarbeiter als Karten, seitenweise (24 je Seite) mit Suche, Abteilung und Status beim Server.
 * Laden, Fehler und „nichts gefunden“ sehen verschieden aus; beim Blättern bleibt die alte Seite gedimmt stehen.
 */
export function MitarbeiterUebersicht({ liste, abteilungen, darfAendern, onNeu, onOeffnen }: Props) {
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
                <div className="flex flex-wrap items-end gap-2">
                    <MitarbeiterFilter suche={liste.suche} abteilungId={liste.abteilungId} status={liste.status} abteilungen={abteilungen}
                        onSuche={liste.setzeSuche} onFilter={liste.setzeFilter} />
                    <LinkKnopf to="/organigramm-editor" target="_blank" rel="noopener" variant="outline">
                        <Network aria-hidden className="w-4 h-4" /> Organigramm
                    </LinkKnopf>
                    {darfAendern && (
                        <Button onClick={onNeu}>
                            <Plus aria-hidden className="w-4 h-4" /> Neuer Mitarbeiter
                        </Button>
                    )}
                </div>
            </div>
            <UebersichtInhalt liste={liste} abteilungen={abteilungen} darfAendern={darfAendern} onNeu={onNeu} onOeffnen={onOeffnen} />
        </div>
    );
}

function UebersichtInhalt({ liste, abteilungen, darfAendern, onNeu, onOeffnen }: Props) {
    if (liste.eintraege.length === 0) {
        if (liste.laedt || liste.prueftNichtAktive) return <PlatzhalterKarten />;
        if (liste.fehler) {
            return <LadeFehler text={liste.fehler} onNochmal={liste.neuLaden}
                onFilterZuruecksetzen={liste.filterGesetzt ? liste.filterZuruecksetzen : undefined} />;
        }
        return <Leer liste={liste} abteilungen={abteilungen} darfAendern={darfAendern} onNeu={onNeu} />;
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
