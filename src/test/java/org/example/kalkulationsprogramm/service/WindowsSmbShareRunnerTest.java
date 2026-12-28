package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.service.SystemSettingsService.TestResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WindowsSmbShareRunnerTest {

    @ParameterizedTest
    @ValueSource(strings = {"Windows 11", "Windows Server 2022"})
    void istWindows_erkenntWindows(String osName) {
        assertThat(WindowsSmbShareRunner.istWindows(osName)).isTrue();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"Linux", "Mac OS X", "Darwin", ""})
    void istWindows_lehntAndereSystemeAb(String osName) {
        assertThat(WindowsSmbShareRunner.istWindows(osName)).isFalse();
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void freigeben_scheitertAusserhalbVonWindowsVorDemStartEinesProzesses() {
        WindowsSmbShareRunner runner = new WindowsSmbShareRunner();
        // Das Anführungszeichen ergäbe beim Bauen des Skripts eine andere Meldung:
        // So ist sicher, dass die Prüfung vor Skript und Prozess greift.
        TestResult result = runner.freigeben(Path.of("/tmp/Muster'Ordner"), "ERP-Dateien");

        assertThat(runner.verfuegbar()).isFalse();
        assertThat(result.success()).isFalse();
        assertThat(result.message()).isEqualTo("Die automatische Freigabe funktioniert nur unter Windows.");
    }

    @Test
    void shareScript_uebergibtPfadUndShareNameNurBase64Kodiert() {
        String pfad = "C:\\Test Ordner\\Zeichnungen";
        String script = WindowsSmbShareRunner.baueShareScript(Path.of(pfad), "ERP-Dateien");
        assertThat(script).contains("New-SmbShare");
        // Werte gelangen NUR Base64-kodiert ins Skript – Klartext-Interpolation
        // in doppelt gequotete PS-Strings wäre eine Injection-Fläche ($(), Backticks)
        assertThat(script).doesNotContain(pfad);
        assertThat(script).contains(java.util.Base64.getEncoder()
                .encodeToString(pfad.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        assertThat(script).contains(java.util.Base64.getEncoder()
                .encodeToString("ERP-Dateien".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        // Authentifizierte Benutzer sprachneutral über SID S-1-5-11
        assertThat(script).contains("S-1-5-11");
    }

    @Test
    void shareScript_interpoliertKeinePowershellMetazeichenAusDemPfad() {
        // $() und Backticks im Ordnernamen dürfen NIE als Klartext im Skript landen
        String boese = "C:\\Zeichnungen$(Start-Process calc)";
        String script = WindowsSmbShareRunner.baueShareScript(Path.of(boese), "ERP-Dateien");
        assertThat(script).doesNotContain("$(Start-Process");
    }

    @Test
    void shareScript_lehntEinfacheAnfuehrungszeichenImPfadAb() {
        // Single-Quote im Pfad könnte aus dem PS-String ausbrechen -> ablehnen
        assertThatThrownBy(() ->
                WindowsSmbShareRunner.baueShareScript(Path.of("C:\\Böse'Injection"), "ERP-Dateien"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
