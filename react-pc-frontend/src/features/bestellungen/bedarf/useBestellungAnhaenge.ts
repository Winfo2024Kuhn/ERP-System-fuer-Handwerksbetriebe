import { useEffect, useRef, useState } from 'react';
import type { ChangeEvent } from 'react';
import { useToast } from '../../../components/ui/toast';
import { ANHANG_ZU_GROSS, passendeAnhaenge } from '../../email/compose/anhangGrenze';
import type { BestellAnhang } from './bedarfTypen';
import { istBildDatei, istPdfDatei } from './dateiArt';

/**
 * Zusätzliche Anhänge im Bestell-Dialog: Auswahl per Knopf und aus dem
 * Nachrichtenfeld eingefügte oder hineingezogene Dateien. Grenze wie im
 * E-Mail-Formular (`passendeAnhaenge`), Vorschau-Adressen nur für Bilder und
 * PDFs; sie werden beim Entfernen und beim Abbauen freigegeben.
 */
export function useBestellungAnhaenge() {
    const toast = useToast();
    const [dateien, setDateien] = useState<BestellAnhang[]>([]);
    const [vorschau, setVorschau] = useState<BestellAnhang | null>(null);
    const aktuelle = useRef<BestellAnhang[]>([]);
    const naechsteId = useRef(0);

    useEffect(() => { aktuelle.current = dateien; }, [dateien]);
    useEffect(() => () => {
        aktuelle.current.forEach(d => { if (d.previewUrl) URL.revokeObjectURL(d.previewUrl); });
    }, []);

    /** Hängt an, was in die Grenze passt, und liefert die Zahl der angenommenen Dateien. */
    const anhaengen = (neue: File[]): number => {
        const { angenommen, zuGross } = passendeAnhaenge(neue, dateien.reduce((s, d) => s + d.file.size, 0));
        if (zuGross) toast.error(ANHANG_ZU_GROSS);
        const neueAnhaenge: BestellAnhang[] = angenommen.map(file => ({
            id: ++naechsteId.current,
            file,
            previewUrl: (istBildDatei(file.name) || istPdfDatei(file.name)) ? URL.createObjectURL(file) : undefined,
        }));
        setDateien(prev => [...prev, ...neueAnhaenge]);
        return neueAnhaenge.length;
    };

    const ausAuswahl = (e: ChangeEvent<HTMLInputElement>) => {
        if (!e.target.files) return;
        anhaengen(Array.from(e.target.files));
        e.target.value = '';
    };

    const entfernen = (index: number) => {
        setDateien(prev => {
            const rest = [...prev];
            const url = rest[index].previewUrl;
            if (url) URL.revokeObjectURL(url);
            rest.splice(index, 1);
            return rest;
        });
    };

    const zuruecksetzen = () => {
        setDateien([]);
        setVorschau(null);
    };

    return {
        dateien, vorschau, anhaengen, ausAuswahl, entfernen, zuruecksetzen,
        zeigeVorschau: (anhang: BestellAnhang) => setVorschau(anhang),
        schliesseVorschau: () => setVorschau(null),
    };
}

export type BestellungAnhaenge = ReturnType<typeof useBestellungAnhaenge>;
