package org.example.kalkulationsprogramm.service.bwa;

import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.BwaHerkunft;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Findet die Datei einer BWA: Mail-Anhang im Anhang-Ordner ({@link BwaHerkunft#EMAIL}) oder
 * hochgeladene PDF in der {@link BwaDateiablage}. Gespeicherte Namen werden nie ungeprüft
 * zusammengesetzt: Der Pfad muss nach {@code normalize()} im jeweiligen Ordner liegen.
 */
@Slf4j
@Component
public class BwaDateiZugriff {

    private final BwaDateiablage ablage;
    private final Path anhangOrdner;

    public BwaDateiZugriff(BwaDateiablage ablage, @Value("${file.mail-attachment-dir}") String mailAttachmentDir) {
        this.ablage = ablage;
        this.anhangOrdner = Path.of(mailAttachmentDir).toAbsolutePath().normalize();
    }

    /** Pfad der Datei, wenn sie da ist; leer bei Hand-BWA, ungültigem Namen oder fehlender Datei. */
    public Optional<Path> pfad(BwaUpload bwa) {
        String name = bwa.getGespeicherterDateiname();
        if (name == null || name.isBlank() || bwa.getHerkunft() == BwaHerkunft.HAND) {
            return Optional.empty();
        }
        try {
            Path pfad = bwa.getHerkunft() == BwaHerkunft.HOCHGELADEN ? ablage.pfad(name) : imAnhangOrdner(name);
            return pfad != null && Files.isRegularFile(pfad) ? Optional.of(pfad) : Optional.empty();
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /** Inhalt der Datei; leer, wenn sie fehlt, zu groß ist oder nicht gelesen werden kann. */
    public Optional<byte[]> lies(BwaUpload bwa) {
        Optional<Path> pfad = pfad(bwa);
        if (pfad.isEmpty()) {
            return Optional.empty();
        }
        try {
            if (Files.size(pfad.get()) > PdfLayoutText.MAX_BYTES) {
                log.warn("[BWA] Datei der BWA {} ist zu groß zum Lesen", bwa.getId());
                return Optional.empty();
            }
            return Optional.of(Files.readAllBytes(pfad.get()));
        } catch (IOException e) {
            log.warn("[BWA] Datei der BWA {} nicht lesbar ({})", bwa.getId(), e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    /** Hochgeladene Dateien gehören der BWA und gehen mit ihr; Mail-Anhänge bleiben bei der Mail. */
    public void loescheHochgeladene(BwaUpload bwa) {
        if (bwa.getHerkunft() == BwaHerkunft.HOCHGELADEN && bwa.getGespeicherterDateiname() != null) {
            ablage.loesche(bwa.getGespeicherterDateiname());
        }
    }

    private Path imAnhangOrdner(String name) {
        Path pfad = anhangOrdner.resolve(name).normalize();
        return pfad.startsWith(anhangOrdner) ? pfad : null;
    }
}
