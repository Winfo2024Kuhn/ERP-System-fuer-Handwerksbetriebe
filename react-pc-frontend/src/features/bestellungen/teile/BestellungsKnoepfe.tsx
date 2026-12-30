import { Loader2 } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { KartenMenue } from '../karte/KartenMenue';
import { istZurueckholbar, type DokumentenKette } from '../ketteTypen';
import { juengstesBestellDokument, verbundeneIds } from '../kettenLinieLogik';
import { neuestesAngebot, type HauptAktion, type NaechsterSchritt } from '../naechsterSchritt';
import type { EineBestellung } from '../umfeld';
import { useRechnungHochladen } from '../useRechnungHochladen';

const KNOPF: Record<HauptAktion, string> = {
    // Die Nummer der Rechnung steht direkt daneben
    'rechnung-zuordnen': 'Zuordnen',
    'rechnung-suchen': 'Rechnung suchen',
    'projekt-zuordnen': 'Projekten zuordnen',
    'angebot-ansehen': 'Angebot ansehen',
    zurueckholen: 'Zurückholen',
};

/** Bestellt oder geliefert, aber noch keine Rechnung dabei. Eine Gutschrift ersetzt sie nicht. */
function fehltRechnung({ dokumente }: DokumentenKette): boolean {
    return !dokumente.some(d => d.typ === 'RECHNUNG') && dokumente.some(d => d.typ === 'AUFTRAGSBESTAETIGUNG' || d.typ === 'LIEFERSCHEIN');
}

/** Der eine Hauptknopf und „⋯“. Gefüllt ist er nur, wenn die gefundene Rechnung sicher passt. */
export function BestellungsKnoepfe({ kette, ort, aktionen, beschaeftigt, schritt }: Pick<EineBestellung, 'kette' | 'ort' | 'aktionen' | 'beschaeftigt'> & { schritt: NaechsterSchritt }) {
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
    const gefunden = schritt.art === 'rechnung-gefunden' ? kette.rechnungsVorschlag?.rechnung.dokumentNummer : null;

    return (
        <div className="flex h-9 shrink-0 items-center gap-2">
            {upload.eingabe}
            {schritt.aktion && (
                <Button size="sm" variant={schritt.pruefen === false ? 'default' : 'outline'} className="h-9 whitespace-nowrap rounded-lg font-medium" data-karten-hauptknopf=""
                    disabled={gesperrt} onClick={ausfuehren[schritt.aktion]} aria-label={gefunden ? `Rechnung ${gefunden} zuordnen` : undefined}>
                    {gesperrt && <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />}
                    {KNOPF[schritt.aktion]}
                </Button>
            )}
            <KartenMenue
                lieferant={kette.lieferantName || 'Unbekannter Lieferant'}
                gesperrt={gesperrt}
                onSuchen={rechnungOffen && schritt.aktion !== 'rechnung-suchen' ? () => aktionen.rechnungSuchen(kette) : undefined}
                onHochladen={rechnungOffen && zielDokument ? upload.oeffnen : undefined}
                onHinzufuegen={ort !== 'angebote' && !zurueckholbar ? () => aktionen.dokumentHinzufuegen(kette) : undefined}
                onNeueVersion={!zurueckholbar && kette.dokumente.some(d => d.typ === 'AUFTRAGSBESTAETIGUNG') ? () => aktionen.neueVersionFestlegen(kette) : undefined}
                abhaengbar={kette.dokumente.filter(d => verbunden.has(d.id))}
                onAbhaengen={dokument => aktionen.abhaengen(kette, dokument)}
                onAblegen={ort !== 'vergangene' ? () => aktionen.ablegen(kette) : undefined}
            />
        </div>
    );
}
