import { useMemo } from 'react';
import { CheckCheck } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Abschnitt } from './Abschnitt';
import { kategorieFuerEintrag, neuigkeitenIn, type NotificationSummary, type RecentItemDto } from './meldungen';
import { MeldungsZeile } from './MeldungsZeile';
import { RestZeile } from './RestZeile';
import { SammelZeile } from './SammelZeile';
import type { Lesbares } from './useErledigen';
import { neuigkeitenListe } from './zusammenfassen';

interface NeuigkeitenAbschnittProps {
    summary: NotificationSummary;
    /** Ein Thema ist gewählt: Eine einzelne Sammelzeile steht dann gleich offen. */
    gefiltert: boolean;
    onWegklicken: (item: RecentItemDto) => void;
    onGelesen: (item: RecentItemDto) => void;
    onAlleGelesen: (was: Lesbares) => void;
}

/** Ganze Kategorien und dazu die Einträge, deren Art der Server nicht als Kategorie zählt. */
function lesbares(kategorien: string[], items: RecentItemDto[]): Lesbares {
    return { kategorien, ids: items.filter(i => !kategorien.includes(kategorieFuerEintrag(i) ?? '')).map(i => i.id) };
}

/** Neuigkeiten: nur zum Lesen, nach dem Öffnen oder Abhaken weg. */
export function NeuigkeitenAbschnitt({ summary, gefiltert, onWegklicken, onGelesen, onAlleGelesen }: NeuigkeitenAbschnittProps) {
    const zeilen = useMemo(() => neuigkeitenListe(summary), [summary]);

    const alleGelesen = () => onAlleGelesen(lesbares(
        summary.categories.filter(c => neuigkeitenIn(c) > 0).map(c => c.type),
        summary.recentItems.filter(i => i.art === 'NEUIGKEIT'),
    ));

    return (
        <Abschnitt
            titel="Neuigkeiten"
            anzahl={Math.max(summary.neuigkeitenCount, zeilen.length)}
            leerText="Nichts Neues."
            rechts={zeilen.length > 0 && (
                <Button
                    variant="ghost"
                    size="sm"
                    onClick={event => {
                        // Der Knopf verschwindet gleich mit, der Fokus bleibt im Abschnitt.
                        event.currentTarget.closest('section')?.querySelector('h2')?.focus();
                        alleGelesen();
                    }}
                >
                    <CheckCheck aria-hidden="true" className="h-4 w-4" />
                    Alle als gelesen markieren
                </Button>
            )}
        >
            {zeilen.map(zeile => {
                if (zeile.art === 'eintrag') {
                    return <MeldungsZeile key={zeile.schluessel} item={zeile.item} onWegklicken={onWegklicken} onGelesen={onGelesen} />;
                }
                if (zeile.art === 'rest') {
                    const allein = zeile.rest.angezeigt === 0;
                    return (
                        <RestZeile
                            key={zeile.schluessel}
                            rest={zeile.rest}
                            onGelesen={allein ? () => onAlleGelesen({ kategorien: [zeile.rest.kategorie.type], ids: [] }) : undefined}
                        />
                    );
                }
                return (
                    <SammelZeile
                        key={zeile.schluessel}
                        zeile={zeile}
                        gleichOffen={gefiltert && zeilen.length === 1}
                        onWegklicken={onWegklicken}
                        onGelesen={onGelesen}
                        onAlleGelesen={() => onAlleGelesen(lesbares(zeile.kategorien, zeile.items))}
                    />
                );
            })}
        </Abschnitt>
    );
}
