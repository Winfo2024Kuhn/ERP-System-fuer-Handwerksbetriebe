import { Check, Eye, FileSearch, FolderOpen, Loader2, Undo2, type LucideIcon } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { Card } from '../../../components/ui/card';
import { istZurueckholbar, type DokumentenKette, type KartenOrt, type KetteDokument } from '../ketteTypen';
import { juengstesBestellDokument, verbundeneIds } from '../kettenLinieLogik';
import { naechsterSchritt, neuestesAngebot, type HauptAktion } from '../naechsterSchritt';
import { anzahlOffeneRechnungen } from '../rechnungsLeisteLogik';
import { useRechnungHochladen } from '../useRechnungHochladen';
import { KartenBelege } from './KartenBelege';
import { KartenFortschritt, KartenKopf } from './KartenKopf';
import { KartenMenue } from './KartenMenue';
import { KartenSchritt } from './KartenSchritt';

/** Alles, was eine Karte auslösen kann. Die Seite gibt allen Karten dasselbe Bündel. */
export interface KartenAktionen {
    oeffnePdf: (dokument: KetteDokument) => void;
    /** Die gefundene Rechnung zur Bestellung zuordnen. */
    rechnungZuordnen: (kette: DokumentenKette) => void;
    rechnungSuchen: (kette: DokumentenKette) => void;
    dokumentHinzufuegen: (kette: DokumentenKette) => void;
    projektZuordnen: (kette: DokumentenKette) => void;
    abhaengen: (kette: DokumentenKette, dokument: KetteDokument) => void;
    ablegen: (kette: DokumentenKette) => void;
    zurueckholen: (kette: DokumentenKette) => void;
    /** Nach dem Hochladen einer Rechnung: neu laden. */
    hochgeladen: () => void;
}

export interface BestellungsKarteProps {
    kette: DokumentenKette;
    ort: KartenOrt;
    heute: Date;
    aktionen: KartenAktionen;
    /** Gerade läuft etwas für diese Bestellung. */
    beschaeftigt: boolean;
    /** In der Suche: in welchem Tab die Karte liegt. */
    fundort?: string;
}

const KNOPF: Record<HauptAktion, { text: string; Icon: LucideIcon }> = {
    'rechnung-zuordnen': { text: 'Rechnung zuordnen', Icon: Check },
    'rechnung-suchen': { text: 'Rechnung suchen', Icon: FileSearch },
    'projekt-zuordnen': { text: 'Projekten zuordnen', Icon: FolderOpen },
    'angebot-ansehen': { text: 'Angebot ansehen', Icon: Eye },
    zurueckholen: { text: 'Zurückholen', Icon: Undo2 },
};

/** Bestellt oder geliefert, aber noch keine Rechnung dabei. Eine Gutschrift ersetzt sie nicht. */
function fehltRechnung({ dokumente }: DokumentenKette): boolean {
    return !dokumente.some(d => d.typ === 'RECHNUNG') && dokumente.some(d => d.typ === 'AUFTRAGSBESTAETIGUNG' || d.typ === 'LIEFERSCHEIN');
}

/**
 * Eine Bestellung mit allen Belegen. Feste Zonen (Kopf, Fortschritt, Belege, nächster Schritt,
 * Fußzeile) mit festen Höhen: Geschlossen sind alle Karten gleich hoch, egal wie viel drinsteht.
 */
export function BestellungsKarte({ kette, ort, heute, aktionen, beschaeftigt, fundort }: BestellungsKarteProps) {
    const schritt = naechsterSchritt(kette, ort, heute);
    const lieferant = kette.lieferantName || 'Unbekannter Lieferant';
    const zurueckholbar = ort === 'vergangene' && istZurueckholbar(kette);
    const rechnungOffen = ort !== 'angebote' && !zurueckholbar && fehltRechnung(kette);
    const zielDokument = juengstesBestellDokument(kette.dokumente);
    const upload = useRechnungHochladen(zielDokument?.id ?? null, aktionen.hochgeladen);
    const verbunden = verbundeneIds(kette.dokumente, kette.verbindungen);
    const gesperrt = beschaeftigt || upload.laedt;

    const ausfuehren: Record<HauptAktion, () => void> = {
        'rechnung-zuordnen': () => aktionen.rechnungZuordnen(kette),
        'rechnung-suchen': () => aktionen.rechnungSuchen(kette),
        'projekt-zuordnen': () => aktionen.projektZuordnen(kette),
        'angebot-ansehen': () => { const dok = neuestesAngebot(kette); if (dok) aktionen.oeffnePdf(dok); },
        zurueckholen: () => aktionen.zurueckholen(kette),
    };
    const offen = anzahlOffeneRechnungen(kette.dokumente);
    const nummer = kette.rechnungsVorschlag?.rechnung.dokumentNummer;
    const knopf = schritt.aktion && KNOPF[schritt.aktion];
    const KnopfIcon = gesperrt ? Loader2 : knopf?.Icon;

    return (
        <Card data-kette-id={kette.id} className="flex min-w-0 flex-col gap-3 p-4">
            <KartenKopf kette={kette} heute={heute} fundort={fundort} />
            <KartenFortschritt kette={kette} />
            <KartenBelege dokumente={kette.dokumente} onOeffnen={aktionen.oeffnePdf} />
            <KartenSchritt schritt={schritt} rechnung={kette.rechnungsVorschlag?.rechnung} onOeffnen={aktionen.oeffnePdf} />
            <div className="flex h-8 items-center gap-2">
                {upload.eingabe}
                {schritt.aktion && knopf && KnopfIcon && (
                    <Button size="sm" variant="outline" data-karten-hauptknopf="" disabled={gesperrt} onClick={ausfuehren[schritt.aktion]}
                        aria-label={schritt.aktion === 'rechnung-zuordnen' && nummer ? `Rechnung ${nummer} zuordnen` : undefined}>
                        <KnopfIcon className={gesperrt ? 'h-4 w-4 motion-safe:animate-spin' : 'h-4 w-4'} aria-hidden="true" />
                        {schritt.aktion === 'projekt-zuordnen' && offen > 1 ? `${knopf.text} (${offen} offen)` : knopf.text}
                    </Button>
                )}
                <KartenMenue
                    lieferant={lieferant}
                    gesperrt={gesperrt}
                    onSuchen={rechnungOffen && schritt.aktion !== 'rechnung-suchen' ? () => aktionen.rechnungSuchen(kette) : undefined}
                    onHochladen={rechnungOffen && zielDokument ? upload.oeffnen : undefined}
                    onHinzufuegen={ort !== 'angebote' && !zurueckholbar ? () => aktionen.dokumentHinzufuegen(kette) : undefined}
                    abhaengbar={kette.dokumente.filter(d => verbunden.has(d.id))}
                    onAbhaengen={dokument => aktionen.abhaengen(kette, dokument)}
                    onAblegen={ort !== 'vergangene' ? () => aktionen.ablegen(kette) : undefined}
                />
            </div>
        </Card>
    );
}
