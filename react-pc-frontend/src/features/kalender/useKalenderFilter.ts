import { useCallback, useState } from 'react';
import { KALENDER_ARTEN, type KalenderArt } from './kalenderArten';

/** Speicherort der ausgeblendeten Arten. Gilt nur für diesen Browser. */
export const FILTER_SCHLUESSEL = 'kalender.ausgeblendeteArten';

function gemerkteArten(): Set<KalenderArt> {
    try {
        const roh: unknown = JSON.parse(localStorage.getItem(FILTER_SCHLUESSEL) ?? '[]');
        if (!Array.isArray(roh)) return new Set();
        return new Set(roh.filter((art): art is KalenderArt => typeof art === 'string' && art in KALENDER_ARTEN));
    } catch {
        return new Set();
    }
}

function merken(arten: Set<KalenderArt>) {
    try {
        localStorage.setItem(FILTER_SCHLUESSEL, JSON.stringify([...arten]));
    } catch {
        // Speicher voll oder gesperrt: Der Filter wirkt trotzdem bis zum Neuladen.
    }
}

/** Welche Arten die Legende ausgeblendet hat, gemerkt in `localStorage`. */
export function useKalenderFilter() {
    const [ausgeblendet, setAusgeblendet] = useState<Set<KalenderArt>>(gemerkteArten);
    const umschalten = useCallback((art: KalenderArt) => {
        setAusgeblendet(alt => {
            const neu = new Set(alt);
            if (neu.has(art)) neu.delete(art); else neu.add(art);
            merken(neu);
            return neu;
        });
    }, []);
    return { ausgeblendet: ausgeblendet as ReadonlySet<KalenderArt>, umschalten };
}
