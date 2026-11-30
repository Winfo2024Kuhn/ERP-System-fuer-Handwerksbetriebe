package org.example.kalkulationsprogramm.service.bwa;

import org.example.kalkulationsprogramm.service.datei.UuidDateiablage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Hochgeladene BWA-PDFs unter {@code ${file.upload-dir}/bwa}. Der Name ist eine vom ERP erzeugte
 * UUID; der Originalname der Datei landet nie im Dateisystem (Path-Traversal ausgeschlossen).
 */
@Component
public class BwaDateiablage extends UuidDateiablage {

    public BwaDateiablage(@Value("${file.upload-dir}") String uploadDir) {
        super(uploadDir, "bwa", ".pdf");
    }
}
