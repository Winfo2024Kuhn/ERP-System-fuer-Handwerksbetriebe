import EmailSettings from '../components/EmailSettings';
import { PageLayout } from '../components/layout/PageLayout';

/**
 * Eigene Seite für die E-Mail-Einstellungen (Signaturen und Abwesenheitsnotizen),
 * erreichbar über Kommunikation › E-Mail › E-Mail-Einstellungen. Für jeden
 * angemeldeten Benutzer – welche Postfächer jemand für eine Abwesenheitsnotiz
 * wählen darf, entscheidet das Backend.
 */
export default function EmailEinstellungenPage() {
    return (
        <PageLayout
            ribbonCategory="Kommunikation"
            title="E-Mail-Einstellungen"
            kompakt
            subtitle="Signaturen und Abwesenheitsnotizen verwalten."
        >
            <EmailSettings />
        </PageLayout>
    );
}
