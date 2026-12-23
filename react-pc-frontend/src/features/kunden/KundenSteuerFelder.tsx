import React, { useId, useState } from 'react';
import { HintergrundInfo } from '../../components/ui/info-button';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { pruefeSteuerAngaben, type KundenArt } from '../../lib/kundenSteuerAngaben';
import { cn } from '../../lib/utils';

export type SteuerFeld = 'ustIdNr' | 'leitwegId';

interface KundenSteuerFelderProps {
    kundenart: KundenArt;
    ustIdNr: string;
    leitwegId: string;
    onAendern: (feld: SteuerFeld, wert: string) => void;
    /** Nach einem Speicherversuch: alle Meldungen zeigen, auch an noch nicht verlassenen Feldern. */
    fehlerZeigen: boolean;
}

interface FeldProps {
    beschriftung: string;
    platzhalter: string;
    wert: string;
    fehler: string | null;
    onAendern: (wert: string) => void;
    onVerlassen: () => void;
    info: React.ReactNode;
}

const SteuerEingabe: React.FC<FeldProps> = ({ beschriftung, platzhalter, wert, fehler, onAendern, onVerlassen, info }) => {
    const id = useId();
    const fehlerId = `${id}-fehler`;
    return (
        <div>
            <div className="flex items-center gap-1">
                <Label htmlFor={id} className="mb-0">{beschriftung}</Label>
                {info}
            </div>
            <Input
                id={id}
                value={wert}
                onChange={e => onAendern(e.target.value)}
                onBlur={onVerlassen}
                placeholder={platzhalter}
                autoComplete="off"
                spellCheck={false}
                aria-invalid={fehler ? 'true' : 'false'}
                aria-describedby={fehler ? fehlerId : undefined}
                className={cn('mt-1', fehler && 'border-red-600 focus:ring-red-600')}
            />
            {fehler && <p id={fehlerId} className="mt-1 text-xs text-red-700">{fehler}</p>}
        </div>
    );
};

/**
 * USt-IdNr. und Leitweg-ID je nach Kundenart: Privat zeigt nichts, Firma die USt-IdNr.,
 * öffentliche Auftraggeber beide. Geprüft wird am Feld mit den Regeln aus
 * `lib/kundenSteuerAngaben.ts` (dieselben wie beim Server), sobald das Feld verlassen wird.
 */
export const KundenSteuerFelder: React.FC<KundenSteuerFelderProps> = ({ kundenart, ustIdNr, leitwegId, onAendern, fehlerZeigen }) => {
    const [verlassen, setVerlassen] = useState<Record<SteuerFeld, boolean>>({ ustIdNr: false, leitwegId: false });
    if (kundenart === 'PRIVAT') return null;

    const meldungen = pruefeSteuerAngaben(kundenart, { ustIdNr, leitwegId });
    const fehler = (feld: SteuerFeld) => (fehlerZeigen || verlassen[feld] ? meldungen[feld] : null);
    const markiere = (feld: SteuerFeld) => setVerlassen(prev => ({ ...prev, [feld]: true }));

    const ustFeld = (
        <SteuerEingabe
            beschriftung="USt-IdNr."
            platzhalter="z. B. DE123456789"
            wert={ustIdNr}
            fehler={fehler('ustIdNr')}
            onAendern={wert => onAendern('ustIdNr', wert)}
            onVerlassen={() => markiere('ustIdNr')}
            info={(
                <HintergrundInfo
                    titel="USt-IdNr."
                    hintergrund="Die Nummer kommt in die E-Rechnung als Umsatzsteuer-ID des Kunden."
                    wirkung="Sie ist freiwillig. Du brauchst sie bei Kunden im EU-Ausland und bei Bauleistungen an Baubetriebe (§ 13b). Ohne sie lässt sich § 13b im Dokument nicht einschalten. Steht auf Briefkopf oder Rechnung des Kunden."
                />
            )}
        />
    );

    if (kundenart === 'FIRMA') {
        return <div className="grid grid-cols-1 md:grid-cols-2 gap-4">{ustFeld}</div>;
    }

    return (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            <SteuerEingabe
                beschriftung="Leitweg-ID"
                platzhalter="z. B. 04011000-1234512345-06"
                wert={leitwegId}
                fehler={fehler('leitwegId')}
                onAendern={wert => onAendern('leitwegId', wert)}
                onVerlassen={() => markiere('leitwegId')}
                info={(
                    <HintergrundInfo
                        titel="Leitweg-ID"
                        hintergrund="Die Leitweg-ID kommt in die E-Rechnung als Käuferreferenz. Daran erkennt das Rechnungsportal der Behörde, wohin die Rechnung gehört."
                        wirkung="Ohne sie lehnen die meisten Behörden die Rechnung ab. Du findest sie im Auftrag oder in der Bestellung der Behörde. Das Programm prüft die Prüfziffer am Ende."
                    />
                )}
            />
            {ustFeld}
        </div>
    );
};
