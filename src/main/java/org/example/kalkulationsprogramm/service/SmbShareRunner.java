package org.example.kalkulationsprogramm.service;

import java.nio.file.Path;

import org.example.kalkulationsprogramm.service.SystemSettingsService.TestResult;

/**
 * Legt eine Windows-Netzwerkfreigabe (SMB) für einen Ordner an.
 * Als Interface geschnitten, damit Tests keinen echten Prozess starten.
 */
public interface SmbShareRunner {

    /**
     * Ob die automatische Freigabe hier möglich ist, also das Backend unter Windows läuft
     * (im Docker-Paket nie). Einzige Quelle für diese Frage.
     */
    boolean verfuegbar();

    TestResult freigeben(Path ordner, String shareName);
}
