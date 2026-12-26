import { useSearchParams } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { PageLayout } from '../components/layout/PageLayout';
import { SegmentAuswahl } from '../components/ui/segment-auswahl';
import { GenehmigenAnsicht } from '../features/urlaub/GenehmigenAnsicht';
import { MeineUrlaubsansicht } from '../features/urlaub/MeineUrlaubsansicht';

const ANSICHTEN = [{ wert: 'genehmigen', text: 'Genehmigen' }, { wert: 'meine', text: 'Meine Anträge' }];

/**
 * Urlaubsanträge für alle: Jeder beantragt hier seine eigenen Abwesenheiten, Admins entscheiden
 * zusätzlich über die der anderen. Was jemand darf, prüft der Server; hier geht es nur um die Ansicht.
 */
export default function Urlaubsantraege() {
    const { isAdmin, loading } = useAuth();
    const [params, setParams] = useSearchParams();
    const meine = params.get('ansicht') === 'meine';
    const umschalter = (
        <SegmentAuswahl beschriftung="Ansicht" optionen={ANSICHTEN} wert={meine ? 'meine' : 'genehmigen'}
            onChange={(wert) => setParams(wert === 'meine' ? { ansicht: wert } : {}, { replace: true })} />
    );
    return (
        <PageLayout className="max-w-6xl" ribbonCategory="Zeiterfassung" title="Urlaubsanträge" kompakt
            subtitle={isAdmin ? 'Anträge genehmigen und eigenen Urlaub beantragen.' : 'Resturlaub sehen und Urlaub beantragen.'}>
            {loading ? null : !isAdmin ? <MeineUrlaubsansicht />
                : meine ? <div className="space-y-6"><div className="flex">{umschalter}</div><MeineUrlaubsansicht /></div> : <GenehmigenAnsicht umschalter={umschalter} />}
        </PageLayout>
    );
}
