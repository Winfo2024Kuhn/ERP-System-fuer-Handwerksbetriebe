import { useMemo, useState } from 'react';
import { RefreshCw } from 'lucide-react';
import { useSearchParams } from 'react-router-dom';
import { PageLayout } from '../components/layout/PageLayout';
import { Button } from '../components/ui/button';
import { useToast } from '../components/ui/toast';
import { NeuigkeitenAbschnitt } from '../features/benachrichtigungen/NeuigkeitenAbschnitt';
import { ThemenFilter } from '../features/benachrichtigungen/ThemenFilter';
import { ZuTunAbschnitt } from '../features/benachrichtigungen/ZuTunAbschnitt';
import { Fehlerzustand, Ladezustand, LeeresThema, Leerzustand } from '../features/benachrichtigungen/Zustaende';
import { zahl } from '../features/benachrichtigungen/eintragArten';
import { themaAusAdresse, themenMitAnzahl } from '../features/benachrichtigungen/gruppen';
import type { NotificationSummary, RecentItemDto } from '../features/benachrichtigungen/meldungen';
import { useBenachrichtigungen } from '../features/benachrichtigungen/useBenachrichtigungen';
import { useErledigen } from '../features/benachrichtigungen/useErledigen';
import { neuigkeitenText, nurThema } from '../features/benachrichtigungen/zusammenfassen';
import { cn } from '../lib/utils';

const istLeer = (stand: NotificationSummary) => stand.totalCount === 0 && stand.recentItems.length === 0;

/**
 * Seite „Benachrichtigungen“: oben, was zu tun ist, darunter, was es Neues
 * gibt. Was weggeklickt ist, merkt sich der Server pro Benutzer.
 */
export default function BenachrichtigungenPage() {
    const toast = useToast();
    const [searchParams, setSearchParams] = useSearchParams();
    const { data, status, laden, neuVersuchen, aendern } = useBenachrichtigungen(true);
    const { klickeWeg, markiereGelesen } = useErledigen(aendern);
    const [neuLaden, setNeuLaden] = useState(false);
    // Erst nach dem Abhaken fängt ein Leerzustand den Fokus auf, nicht schon beim Öffnen der Seite.
    const [hatAbgehakt, setHatAbgehakt] = useState(false);

    const thema = themaAusAdresse(searchParams.get('thema'));
    const themen = useMemo(() => (data ? themenMitAnzahl(data) : []), [data]);
    const sichtbar = useMemo(() => (data ? nurThema(data, thema) : null), [data, thema]);

    /** Das Thema steht in der Adresse (`?thema=betrieb`), damit Links direkt darauf zeigen. */
    const waehleThema = (id: string | null) => setSearchParams(vorher => {
        const neu = new URLSearchParams(vorher);
        if (id) neu.set('thema', id);
        else neu.delete('thema');
        return neu;
    }, { replace: true });

    const hakeAb = (item: RecentItemDto, still = false) => {
        setHatAbgehakt(true);
        void klickeWeg(item, still);
    };

    const ladenVomNutzer = async () => {
        setNeuLaden(true);
        if (!(await laden())) toast.error('Benachrichtigungen konnten nicht geladen werden.');
        setNeuLaden(false);
    };

    const beschaeftigt = neuLaden || status === 'laden';
    const bereit = status === 'bereit' && data && sichtbar;

    return (
        <PageLayout
            className="max-w-6xl"
            ribbonCategory="Übersicht"
            title="Benachrichtigungen"
            subtitle={bereit && !istLeer(data)
                ? `${zahl(data.zuTunCount)} zu tun, ${neuigkeitenText(data.neuigkeitenCount)}`
                : 'Was zu tun ist und was es Neues gibt.'}
            actions={(
                <Button
                    variant="outline"
                    size="sm"
                    onClick={() => { void ladenVomNutzer(); }}
                    disabled={beschaeftigt}
                    title={beschaeftigt ? 'Wird gerade geladen …' : 'Stand vom Server neu laden'}
                >
                    <RefreshCw aria-hidden="true" className={cn('h-4 w-4', neuLaden && 'motion-safe:animate-spin')} />
                    Neu laden
                </Button>
            )}
        >
            {status === 'laden' && <Ladezustand />}
            {status === 'fehler' && <Fehlerzustand onNeuLaden={() => { void neuVersuchen(); }} />}
            {bereit && istLeer(data) && <Leerzustand holtFokus={hatAbgehakt} />}
            {bereit && !istLeer(data) && (
                <div className="space-y-6">
                    <ThemenFilter themen={themen} gesamt={data.totalCount} aktiv={thema} onWechsel={waehleThema} />
                    {istLeer(sichtbar) ? <LeeresThema holtFokus={hatAbgehakt} onAlleZeigen={() => waehleThema(null)} /> : (
                        <>
                            <ZuTunAbschnitt summary={sichtbar} onWegklicken={item => hakeAb(item)} />
                            <NeuigkeitenAbschnitt
                                // Je Thema neu, damit Aufgeklapptes nicht ins nächste mitwandert.
                                key={thema ?? 'alle'}
                                summary={sichtbar}
                                gefiltert={thema !== null}
                                onWegklicken={item => hakeAb(item)}
                                onGelesen={item => hakeAb(item, true)}
                                onAlleGelesen={was => { setHatAbgehakt(true); void markiereGelesen(was); }}
                            />
                        </>
                    )}
                </div>
            )}
        </PageLayout>
    );
}
