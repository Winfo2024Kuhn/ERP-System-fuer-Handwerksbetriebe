import { InfoAbschnitt, InfoButton } from '../../../components/ui/info-button';

/** Kennzeichen für Belege, die auf der Seite Bestellungen als erledigt ausgeblendet sind. */
export function AusgeblendetBadge() {
    return (
        <span className="inline-flex shrink-0 items-center rounded-full bg-slate-100 px-2 py-0.5 text-[11px] font-medium text-slate-600">
            Ausgeblendet
        </span>
    );
}

/** Erklärt das Kennzeichen „Ausgeblendet“. */
export function AusgeblendetInfo() {
    return (
        <InfoButton titel="Ausgeblendet">
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>Auf der Seite Bestellungen wurde dieser Beleg als erledigt ausgeblendet.</p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>Der Beleg bleibt vollständig erhalten und zählt weiter. Er erscheint nur nicht mehr in der offenen Liste der Bestellungen.</p>
            </InfoAbschnitt>
        </InfoButton>
    );
}
