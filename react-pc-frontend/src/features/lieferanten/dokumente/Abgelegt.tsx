import { HintergrundInfo } from '../../../components/ui/info-button';

/** Kennzeichen für Belege, die auf der Seite Bestellungen abgelegt sind. */
export function AbgelegtBadge() {
    return (
        <span className="inline-flex shrink-0 items-center rounded-full bg-slate-100 px-2 py-0.5 text-[11px] font-medium text-slate-600">
            Abgelegt
        </span>
    );
}

/** Erklärt das Kennzeichen „Abgelegt“. */
export function AbgelegtInfo() {
    return (
        <HintergrundInfo
            titel="Abgelegt"
            hintergrund="Dieser Beleg wurde auf der Seite Bestellungen abgelegt."
            wirkung="Der Beleg bleibt vollständig erhalten und zählt weiter. Ist an der Bestellung nichts mehr zu tun, steht sie unter „Vergangene“."
        />
    );
}
