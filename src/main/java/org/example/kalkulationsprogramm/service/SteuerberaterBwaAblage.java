package org.example.kalkulationsprogramm.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.BwaHerkunft;
import org.example.kalkulationsprogramm.domain.BwaTyp;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.example.kalkulationsprogramm.repository.BwaUploadRepository;
import org.example.kalkulationsprogramm.service.bwa.BwaDateiZugriff;
import org.example.kalkulationsprogramm.service.bwa.BwaLeseService;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Legt eine BWA aus einer Steuerberater-Mail ab. Gelesen wird über {@link BwaLeseService}: erst
 * lokal auf dem eigenen Server, eine KI nur mit ausdrücklicher Zustimmung
 * ({@code KiFunktion.BWA_AUSLESEN}). Die PDF bleibt der Mail-Anhang selbst. Ins Log kommen nur
 * IDs, keine Beträge.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SteuerberaterBwaAblage {

    private final BwaUploadRepository bwaUploadRepository;
    private final BwaDateiZugriff dateien;
    private final BwaLeseService leseService;

    /**
     * Liest die BWA und legt sie an. Dieselbe Mail mit derselben Datei wird nur einmal angelegt
     * (Backfill). Monat und Jahr: aus dem Text der PDF, sonst aus dem Dateinamen, sonst Vormonat.
     * Scheitert das Lesen, entsteht die BWA trotzdem – ohne Zeilen.
     *
     * @param kiErlaubt {@code true} nur für frisch eingetroffene Mails; ein Nachlauf über alte Mails
     *                  (rückwirkender Scan) liest nur lokal und ruft nie eine KI auf
     */
    public void legeAb(SteuerberaterAnhang quelle, boolean kiErlaubt) {
        Long emailId = quelle.email().getId();
        if (bwaUploadRepository.existsBySourceEmailIdAndOriginalDateiname(emailId, quelle.originalDateiname())) {
            log.info("[Steuerberater] BWA-Anhang aus Mail {} bereits importiert (übersprungen)", emailId);
            return;
        }
        BwaUpload bwa = neueBwa(quelle);
        Optional<byte[]> inhalt = dateien.lies(bwa);
        if (inhalt.isEmpty()) {
            log.error("[Steuerberater] Datei des BWA-Anhangs aus Mail {} nicht gefunden", emailId);
            return;
        }
        Integer jahr = null;
        Integer monat = null;
        try {
            BwaLeseService.Kopfdaten kopf = leseService.lies(bwa, inhalt.get(), kiErlaubt);
            jahr = kopf.jahr();
            monat = kopf.monat();
        } catch (RuntimeException e) {
            log.error("[Steuerberater] BWA aus Mail {} ließ sich nicht lesen ({})", emailId,
                    e.getClass().getSimpleName());
            bwa.getPositionen().clear();
        }
        if (jahr == null || monat == null) {
            SteuerberaterPeriode periode = SteuerberaterPeriode.ausDateiname(quelle.originalDateiname());
            jahr = periode.jahr();
            monat = periode.monat();
        }
        bwa.setJahr(jahr);
        bwa.setMonat(monat);
        bwaUploadRepository.save(bwa);
        log.info("[Steuerberater] BWA {} aus Mail {} angelegt ({} Zeilen)", bwa.getId(), emailId,
                bwa.getPositionen().size());
    }

    private static BwaUpload neueBwa(SteuerberaterAnhang quelle) {
        BwaUpload bwa = new BwaUpload();
        bwa.setTyp(BwaTyp.MONATLICH);
        bwa.setHerkunft(BwaHerkunft.EMAIL);
        bwa.setOriginalDateiname(quelle.originalDateiname());
        bwa.setGespeicherterDateiname(quelle.anhang().getStoredFilename());
        bwa.setUploadDatum(LocalDateTime.now());
        bwa.setSteuerberater(quelle.steuerberater());
        bwa.setSourceEmail(quelle.email());
        return bwa;
    }
}
