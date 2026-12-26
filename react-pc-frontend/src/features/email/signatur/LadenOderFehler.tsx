import { Card } from '../../../components/ui/card';
import { LadeAnzeige, VerbindungsHinweis } from '../../../components/ui/lade-anzeige';

/** Platz eines Bereichs, solange seine Daten fehlen: lädt oder Fehler mit „Erneut versuchen“. */
export function LadenOderFehler({ text, fehler, onErneut }: { text: string; fehler: string | null; onErneut: () => void }) {
    return (
        <Card>
            {fehler
                ? <div className="flex justify-center py-16"><VerbindungsHinweis text={fehler} onErneut={onErneut} /></div>
                : <LadeAnzeige text={text} onErneut={onErneut} />}
        </Card>
    );
}
