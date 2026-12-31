import { HintergrundInfo } from '../../../components/ui/info-button';
import { Schalter } from '../../../components/ui/schalter';

const NAME = 'Kleinunternehmer (§ 19 UStG)';

/** Schalter in „Steuerliche Angaben“; gespeichert wird mit dem Knopf der Seite. */
export function KleinunternehmerSchalter({ an, onChange }: { an: boolean; onChange: (an: boolean) => void }) {
    return (
        <div className="flex items-center gap-1">
            <Schalter an={an} onChange={onChange} beschriftung={NAME} className="-ml-1" />
            <HintergrundInfo
                titel={NAME}
                hintergrund="Neue Angebote, Auftragsbestätigungen und Rechnungen entstehen ohne Umsatzsteuer. Darauf steht der Satz „Steuerfrei als Kleinunternehmer nach § 19 UStG.“ Storno und Gutschrift behalten die Umsatzsteuer der Rechnung, zu der sie gehören. Ausnahmen: Gibt es im Auftrag schon eine Rechnung mit Umsatzsteuer, bekommt die nächste sie auch. Eine neue Rechnung aus Storno übernimmt sie zuerst, du kannst sie aber umstellen. Nimmt ein Kunde ein altes Angebot online an, geht die Auftragsbestätigung mit Umsatzsteuer raus."
                wirkung="Bestehende Dokumente bleiben, wie sie sind. Entwürfe kannst du im Dokument selbst umstellen. In der Erfolgsanalyse zählen deine Eingangsrechnungen, Kassenbons und Barausgaben mit Umsatzsteuer, weil du sie nicht vom Finanzamt zurückbekommst. Das gilt dort für alle Jahre. Schalt das nur ein, wenn du beim Finanzamt als Kleinunternehmer geführt wirst."
            />
        </div>
    );
}
