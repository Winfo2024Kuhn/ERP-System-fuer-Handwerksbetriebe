import { useState } from 'react';
import { apiJson, fehlerText } from '../../../lib/apiFehler';
import { formatProzent } from '../../../lib/dezimalZahl';
import { istSteuerfrei, steuerAusDokument } from '../../../lib/umsatzsteuer';
import type { AusgangsGeschaeftsDokument } from '../../../types';
import { useToast } from '../../ui/toast';
import type { Sichern } from '../schliessen/useOffeneAenderungen';

const FEHLER = 'Die Umsatzsteuer konnte nicht umgestellt werden.';

interface Optionen {
    dokument: AusgangsGeschaeftsDokument | null;
    /** Speichert offene Änderungen; bei `ok: false` ist der Grund schon gemeldet. */
    sichern: Sichern;
    onUmgestellt: (dokument: AusgangsGeschaeftsDokument) => void;
}

/** Stellt ein Dokument auf die Umsatzsteuer um, die der Server vorschlägt (`steuerartVorschlag`). */
export function useSteuerartUmstellen({ dokument, sichern, onUmgestellt }: Optionen) {
    const toast = useToast();
    const [stelltUm, setStelltUm] = useState(false);

    const umstellen = async () => {
        const steuerart = dokument?.steuerartVorschlag;
        if (!dokument || !steuerart || stelltUm) return;
        setStelltUm(true);
        try {
            // Erst speichern: Der Server antwortet mit seinem Stand, offene Änderungen gingen sonst unter.
            if (!(await sichern()).ok) return;
            const neu = await apiJson<AusgangsGeschaeftsDokument>(
                `/api/ausgangs-dokumente/${encodeURIComponent(dokument.id)}/steuerart`,
                { method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ steuerart }) },
                FEHLER,
            );
            onUmgestellt(neu);
            const steuer = steuerAusDokument(neu);
            const jetzt = !steuer ? '' : istSteuerfrei(steuer)
                ? ' Das Dokument rechnet jetzt ohne Umsatzsteuer.'
                : ` Das Dokument rechnet jetzt mit ${formatProzent(steuer.satz * 100)} Umsatzsteuer.`;
            toast.success(`Umsatzsteuer umgestellt.${jetzt}`);
        } catch (err) {
            toast.error(fehlerText(err, FEHLER));
        } finally {
            setStelltUm(false);
        }
    };

    return { stelltUm, umstellen };
}
