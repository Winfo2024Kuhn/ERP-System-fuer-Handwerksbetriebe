import { useMemo } from 'react';
import { ChevronsDownUp, ChevronsUpDown } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { SuchFeld } from '../../components/ui/such-feld';
import { hatUnterordner, pfadText } from '../../lib/ordnerBaum';
import { AufschlagZeile } from './AufschlagZeile';
import { ALLE_ARTIKEL, type AufschlagBaum, type Auswertung, type ZeilenId, type ZeilenStand } from './aufschlagRechnung';
import type { useAufschlagBaum } from './useAufschlagBaum';

interface Props {
    baum: AufschlagBaum;
    auswertung: Auswertung;
    ansicht: ReturnType<typeof useAufschlagBaum>;
    gesperrt: boolean;
    onEingabe: (id: ZeilenId, text: string) => void;
}

/** Suche, Auf-/Zuklappen und die eine Liste: „Alle Artikel“, darunter die Ordner eingerückt. */
export function AufschlagListe({ baum, auswertung, ansicht, gesperrt, onEingabe }: Props) {
    const pfade = useMemo(() => new Map([...baum.byId.keys()].map((id) => [id, pfadText(baum, id)])), [baum]);
    const klappbar = useMemo(() => [...baum.byId.keys()].some((id) => hatUnterordner(baum, id)), [baum]);
    const gemeinsam = (id: ZeilenId) => {
        const { eigeneDarunter, ...stand } = auswertung.zeilen.get(id) as ZeilenStand;
        return { props: { id, ...stand, gesperrt, onEingabe, onUmschalten: ansicht.umschalten }, eigeneDarunter };
    };
    const leer = baum.byId.size === 0;

    return (
        <>
            {!leer && (
                <div className="flex shrink-0 flex-wrap items-center gap-2">
                    <SuchFeld key={ansicht.suchFeldNr} wert={ansicht.suche} onSuche={ansicht.sucheSetzen} beschriftung="Ordner suchen" platzhalter="Ordner suchen" className="w-72" />
                    {klappbar && (
                        <div className="ml-auto flex gap-1">
                            <Button type="button" variant="ghost" size="sm" onClick={() => ansicht.setzeAlle(true)}><ChevronsUpDown className="h-4 w-4" aria-hidden="true" />Alle aufklappen</Button>
                            <Button type="button" variant="ghost" size="sm" onClick={() => ansicht.setzeAlle(false)}><ChevronsDownUp className="h-4 w-4" aria-hidden="true" />Alle zuklappen</Button>
                        </div>
                    )}
                </div>
            )}
            <div className="min-h-0 flex-1 overflow-y-auto rounded-lg border border-slate-200" data-testid="aufschlag-liste">
                <table className="w-full table-fixed text-sm">
                    <thead className="sticky top-0 z-10 bg-slate-100 text-left text-slate-600">
                        <tr>
                            <th scope="col" className="py-2 pl-4 pr-2 font-medium">Gilt für</th>
                            <th scope="col" className="w-32 px-2 py-2 font-medium">Aufschlag</th>
                            <th scope="col" className="w-80 px-2 py-2 pr-3 font-medium">Aus 100 € Einkauf werden</th>
                        </tr>
                    </thead>
                    <tbody>
                        <AufschlagZeile {...gemeinsam(ALLE_ARTIKEL).props} name="Alle Artikel" pfad="alle Artikel" ebene={0} hatKinder={false} aufgeklappt={false} eigeneVerdeckt={0} />
                        {ansicht.zeilen.map(({ ordner, ebene, hatKinder, aufgeklappt }) => {
                            const { props, eigeneDarunter } = gemeinsam(ordner.id);
                            return (
                                <AufschlagZeile
                                    key={ordner.id}
                                    {...props}
                                    name={ordner.name}
                                    pfad={pfade.get(ordner.id) ?? ordner.name}
                                    ebene={ebene}
                                    hatKinder={hatKinder}
                                    aufgeklappt={aufgeklappt}
                                    // In der Suche fehlen auch unter aufgeklappten Ordnern Zeilen.
                                    eigeneVerdeckt={aufgeklappt && !ansicht.sucht ? 0 : eigeneDarunter}
                                />
                            );
                        })}
                    </tbody>
                </table>
                {leer && <p className="p-4 text-sm text-slate-600">Es gibt noch keine Ordner. Du legst sie in der Artikelübersicht unter „Kategorien bearbeiten“ an.</p>}
                {ansicht.sucht && ansicht.zeilen.length === 0 && (
                    <div className="flex items-center gap-3 p-4 text-sm text-slate-600">
                        <p>Kein Ordner heißt „{ansicht.suche.trim()}“.</p>
                        <Button type="button" variant="outline" size="sm" onClick={() => ansicht.sucheSetzen('')}>Suche leeren</Button>
                    </div>
                )}
            </div>
        </>
    );
}
