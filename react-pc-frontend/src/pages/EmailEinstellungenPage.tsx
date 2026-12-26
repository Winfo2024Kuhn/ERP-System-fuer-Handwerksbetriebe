import EmailSettings from '../components/EmailSettings';
import { PageLayout } from '../components/layout/PageLayout';

/**
 * Eigene Seite für die E-Mail-Einstellungen (Signaturen und Abwesenheit),
 * erreichbar über Kommunikation › E-Mail › E-Mail-Einstellungen. Für jeden
 * angemeldeten Benutzer. Was jemand außer der eigenen Abwesenheit einstellen
 * darf, entscheidet das Backend.
 */
export default function EmailEinstellungenPage() {
    return (
        <PageLayout
            ribbonCategory="Kommunikation"
            title="E-Mail-Einstellungen"
            kompakt
            subtitle="Signaturen und automatische Antworten bei Abwesenheit."
        >
            <EmailSettings />
        </PageLayout>
    );
}
