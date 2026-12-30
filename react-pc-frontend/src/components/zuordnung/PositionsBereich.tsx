import { PositionsAufteilung, type AufteilungsZiel } from './PositionsAufteilung';
import { PositionsZielZeile } from './PositionsZielZeile';
import { zielSchluessel } from './positionen';
import type { Zuordnung } from './useZuordnung';
import { zielFarbe } from './zielFarben';
import { zielAnzeige } from './zuordnungAnteile';

/** Modus „Nach Positionen“: die Ziele als Ablageflächen und die Positionen dazu. */
export function PositionsBereich({ zuordnung, onProjektHinzufuegen }: { zuordnung: Zuordnung; onProjektHinzufuegen: () => void }) {
    const { anteile, positionen, jahr, aendern, entfernen } = zuordnung;
    const ziele = anteile.map((anteil, index) => ({ anteil, schluessel: zielSchluessel(anteil), name: zielAnzeige(anteil), farbe: zielFarbe(anteil.farbIndex ?? index) }));
    const vorschauJeZiel = new Map((positionen.vorschau?.ziele ?? []).map(z => [zielSchluessel(z), z]));
    const anzahlJeZiel = new Map<string, number>();
    for (const ziel of Object.values(positionen.zuweisungen)) anzahlJeZiel.set(ziel, (anzahlJeZiel.get(ziel) ?? 0) + 1);

    return (
        <PositionsAufteilung
            aufteilung={positionen}
            ziele={ziele.map(({ anteil, schluessel, name, farbe }): AufteilungsZiel => ({ schluessel, name, farbe, art: anteil.projektId != null ? 'projekt' : 'kostenstelle' }))}
            zielKarten={ziele.map(({ anteil, schluessel, name, farbe }, index) => (
                <PositionsZielZeile
                    key={schluessel}
                    schluessel={schluessel}
                    name={name}
                    istKostenstelle={anteil.kostenstelleId != null}
                    farbe={farbe}
                    anzahlPositionen={anzahlJeZiel.get(schluessel) ?? 0}
                    vorschau={vorschauJeZiel.get(schluessel)}
                    beschreibung={anteil.beschreibung}
                    streckungJahre={anteil.streckungJahre ?? 1}
                    rechnungsJahr={jahr}
                    onBeschreibung={wert => aendern(index, 'beschreibung', wert)}
                    onStreckung={jahre => aendern(index, 'streckungJahre', jahre)}
                    onEntfernen={() => entfernen(index)}
                />
            ))}
            onProjektHinzufuegen={onProjektHinzufuegen}
        />
    );
}
