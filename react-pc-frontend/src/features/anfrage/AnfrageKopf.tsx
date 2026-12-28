import { useId } from 'react';
import { Calendar, Edit2, FileText, MapPin, Trash2, User } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { InfoAbschnitt, InfoButton } from '../../components/ui/info-button';
import { BaustellenblattKnopf } from '../../components/BaustellenblattKnopf';
import { PreisKennzahlen } from '../../components/vorgangKopf/PreisKennzahlen';
import { VorgangKopfKarte, type KopfZeile } from '../../components/vorgangKopf/VorgangKopfKarte';
import { anfrageNummern } from '../../lib/anfrageNummern';
import type { AnfrageDetail } from '../../types';
import { useAnfrageZugang, type VerlaufGeaendert } from './zugang/useAnfrageZugang';
import { ZugangAktion } from './zugang/ZugangAktion';
import { zeigtStand } from './zugang/zugangRegeln';
import { ZugangStand } from './zugang/ZugangStand';

export interface AnfrageKopfProps {
    anfrage: Pick<AnfrageDetail,
        'id' | 'bauvorhaben' | 'anfragenummer' | 'anfragesnummer' | 'projektId' | 'kundenName'
        | 'projektStrasse' | 'projektPlz' | 'projektOrt' | 'anlegedatum' | 'betrag' | 'betragNetto' | 'kundenEmails'>;
    onBack: () => void;
    onEdit: () => void;
    onLoeschen: () => void;
    /** Eine Aktion im Kopf hat eine Notiz und evtl. eine Mail an die Anfrage gehängt. */
    onVerlaufGeaendert?: VerlaufGeaendert;
}

const SCHILD = 'px-2.5 py-0.5 rounded-full text-xs font-medium border';

function formatDatumWieBisher(datum: string): string {
    try {
        return new Date(datum).toLocaleDateString('de-DE');
    } catch {
        return datum;
    }
}

/** Erklärt, woher der Betrag einer Anfrage kommt (AusgangsGeschaeftsDokumentService.aktualisiereAnfragePreisAusDokumenten). */
function BetragInfo() {
    return <InfoButton titel="Betrag der Anfrage">
        <InfoAbschnitt titel="Was passiert im Hintergrund?">
            <p>Der Betrag wird nicht von Hand eingetragen. Das Programm nimmt ihn aus dem aktuellen Angebot bzw. der Auftragsbestätigung dieser Anfrage; Nachtragsangebote kommen dazu, stornierte zählen nicht. Auch ein hochgeladenes Angebot als E-Rechnung (ZUGFeRD) liefert den Betrag.</p>
        </InfoAbschnitt>
        <InfoAbschnitt titel="Was bewirkt das?">
            <p>Änderst du das Angebot, stimmt der Betrag hier automatisch wieder. Gibt es kein gültiges Angebot (mehr), bleibt der zuletzt berechnete Betrag stehen.</p>
        </InfoAbschnitt>
    </InfoButton>;
}

/** Kopf der Anfrage-Detailseite: Titel, Anfrage-/Projektnummer, Betrag und Knöpfe. Je Anfrage eine eigene Instanz. */
export function AnfrageKopf(props: AnfrageKopfProps) {
    return <KopfEinerAnfrage key={props.anfrage.id} {...props} />;
}

function KopfEinerAnfrage({ anfrage, onBack, onEdit, onLoeschen, onVerlaufGeaendert }: AnfrageKopfProps) {
    const grundId = useId();
    const { zugang, ...zugangAktionen } = useAnfrageZugang(
        anfrage.id, JSON.stringify([anfrage.bauvorhaben, anfrage.kundenEmails ?? []]), onVerlaufGeaendert);
    const steuerung = zugang && { zugang, ...zugangAktionen };
    const adresse = [anfrage.projektStrasse, anfrage.projektPlz, anfrage.projektOrt].filter(Boolean).join(', ');
    const nummern = anfrageNummern(anfrage);
    const zeilen: KopfZeile[] = [];
    if (anfrage.kundenName) zeilen.push({ schluessel: 'kunde', symbol: User, text: anfrage.kundenName });
    if (adresse) zeilen.push({ schluessel: 'adresse', symbol: MapPin, text: adresse });
    if (anfrage.anlegedatum) zeilen.push({ schluessel: 'angelegt', symbol: Calendar, text: formatDatumWieBisher(anfrage.anlegedatum) });

    return (
        <VorgangKopfKarte
            onBack={onBack}
            symbol={FileText}
            titel={anfrage.bauvorhaben}
            schilder={<>
                {nummern.map(({ bezeichnung, nummer }) => (
                    <span key={bezeichnung} className={`${SCHILD} min-w-0 max-w-full [overflow-wrap:anywhere] bg-rose-50 text-rose-700 border-rose-200`}>
                        {nummern.length > 1 ? bezeichnung : 'Anfrage'} {nummer}
                    </span>
                ))}
                {anfrage.projektId && (
                    <span className={`${SCHILD} bg-green-50 text-green-700 border-green-200`}>Projekt #{anfrage.projektId}</span>
                )}
            </>}
            zeilen={zeilen}
            kennzahlen={<PreisKennzahlen brutto={anfrage.betrag} netto={anfrage.betragNetto} info={<BetragInfo />} />}
            aktionen={<>
                <Button variant="outline" onClick={onEdit}>
                    <Edit2 className="w-4 h-4 mr-2" /> Bearbeiten
                </Button>
                <BaustellenblattKnopf art="anfrage" id={anfrage.id} />
                {steuerung && <ZugangAktion steuerung={steuerung} grundId={grundId} />}
                <Button
                    variant="outline"
                    onClick={onLoeschen}
                    className="text-red-600 hover:bg-red-50 hover:text-red-700 border-red-200"
                    title="Anfrage löschen (nur möglich solange noch keine E-Mails oder Geschäftsdokumente daran hängen)"
                >
                    <Trash2 className="w-4 h-4 mr-2" /> Löschen
                </Button>
            </>}
            fuss={steuerung && zeigtStand(steuerung.zugang) && <ZugangStand steuerung={steuerung} grundId={grundId} />}
        />
    );
}
