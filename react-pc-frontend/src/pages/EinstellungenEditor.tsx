import { PageLayout } from '../components/layout/PageLayout';
import { SystemSetupConfigurator } from '../components/settings/SystemSetupConfigurator';

/**
 * Seite „System-Einstellungen“. Der ganze Inhalt steckt in
 * {@link SystemSetupConfigurator}, der auch die Ersteinrichtung nach der ersten
 * Anmeldung trägt. Diese Seite setzt nur den Rahmen.
 */
export default function EinstellungenEditor() {
    return (
        <PageLayout kompakt ribbonCategory="Administration" title="System-Einstellungen" subtitle="Hier stellst du das Programm für deinen Betrieb ein.">
            <SystemSetupConfigurator />
        </PageLayout>
    );
}
