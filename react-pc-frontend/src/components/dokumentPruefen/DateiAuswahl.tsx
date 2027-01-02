import { useState } from 'react';
import { useDateiAblage } from '../../hooks/useDateiAblage';
import { PdfAblageFeld } from '../PdfAblageFeld';
import { dateiFehler, type DateiRegel } from './dateiRegel';

interface Props {
    /** Name der unsichtbaren Dateiauswahl, z. B. „Rechnungsdatei“. */
    beschriftung: string;
    regel: DateiRegel;
    /** Was nach der Auswahl passiert. */
    erklaerung: string;
    onDatei: (datei: File) => void;
}

/** Erster Schritt beim Hochladen: Datei auswählen oder irgendwo ins Fenster ziehen. */
export function DateiAuswahl({ beschriftung, regel, erklaerung, onDatei }: Props) {
    const [fehler, setFehler] = useState<string | null>(null);
    const nimm = (datei: File) => {
        const grund = dateiFehler(datei, regel);
        setFehler(grund);
        if (!grund) onDatei(datei);
    };
    const { drueber } = useDateiAblage({ aktiv: true, onDatei: nimm });
    return (
        <div className="flex min-h-0 flex-1 flex-col gap-4 overflow-y-auto p-5">
            <p className="text-sm text-slate-700">{erklaerung}</p>
            <PdfAblageFeld wort="Datei" accept={regel.accept} beschriftung={beschriftung} hinweis={`${regel.arten}${regel.maxMb ? `, bis ${regel.maxMb} MB` : ''}`}
                drueber={drueber} fehler={fehler} onDatei={nimm} className="h-auto flex-1" />
        </div>
    );
}
