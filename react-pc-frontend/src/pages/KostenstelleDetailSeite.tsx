import { useParams } from 'react-router-dom';
import { KostenstelleDetail, KostenstelleFehlt } from '../features/kostenstellen/KostenstelleDetail';

/** Seite `/kostenstellen/:id`. Setzt nur zusammen; Teile und Logik liegen in `features/kostenstellen/`. */
export default function KostenstelleDetailSeite() {
    const { id } = useParams();
    const kostenstelleId = id !== undefined && /^\d{1,9}$/.test(id) ? Number(id) : null;
    if (kostenstelleId === null) return <KostenstelleFehlt />;
    // Andere Kostenstelle: frisch einhängen, damit kein Stand der vorherigen stehen bleibt.
    return <KostenstelleDetail key={kostenstelleId} kostenstelleId={kostenstelleId} />;
}
