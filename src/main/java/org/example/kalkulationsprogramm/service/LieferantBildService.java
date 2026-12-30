package org.example.kalkulationsprogramm.service;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.example.kalkulationsprogramm.config.MobilePrincipal;
import org.example.kalkulationsprogramm.domain.LieferantBild;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Lieferant.LieferantBildDto;
import org.example.kalkulationsprogramm.mapper.LieferantBildMapper;
import org.example.kalkulationsprogramm.repository.LieferantBildRepository;
import org.example.kalkulationsprogramm.repository.WareneingangFotoRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/**
 * Bilder eines Lieferanten (Reklamationsfotos): auflisten, für die Auslieferung finden,
 * hochladen und löschen. Die Dateien selbst legt {@link LieferantDateiablage} ab.
 * Ob der Lieferant existiert, prüft der Controller vorher.
 */
@Service
@RequiredArgsConstructor
public class LieferantBildService {

    private final LieferantBildRepository bildRepository;
    private final LieferantDateiablage dateiablage;
    private final WareneingangFotoRepository wareneingangFotos;

    /** Alle Bilder des Lieferanten, neueste zuerst. */
    public List<LieferantBildDto> liste(Long lieferantId) {
        return bildRepository.findByLieferantIdOrderByErstelltAmDesc(lieferantId).stream()
                .map(LieferantBildMapper::zuDto)
                .toList();
    }

    /**
     * Bild zum gespeicherten Dateinamen, sofern der Aufrufer es sehen darf. Die Handy-App
     * bekommt nur Fotos, die zu einer Reklamation desselben Lieferanten gehören.
     */
    public Optional<LieferantBild> sichtbaresBild(String dateiname) {
        return bildRepository.findByGespeicherterDateiname(dateiname)
                .filter(bild -> MobilePrincipal.current() == null || mobilFreigegeben(bild, dateiname));
    }

    private static boolean mobilFreigegeben(LieferantBild bild, String dateiname) {
        return bild.getReklamation() != null && bild.getLieferant() != null
                && dateiname.equals(bild.getGespeicherterDateiname())
                && bild.getReklamation().getLieferant() != null
                && Objects.equals(bild.getLieferant().getId(), bild.getReklamation().getLieferant().getId());
    }

    /** Datei des Bildes im Bilder-Ordner; leer, wenn sie fehlt oder außerhalb läge. */
    public Optional<Path> datei(LieferantBild bild) {
        return dateiablage.findeBild(bild);
    }

    /** Legt die Datei ab und speichert das Bild mit dem hochladenden Mitarbeiter. */
    @Transactional
    public LieferantBildDto hochladen(Lieferanten lieferant, MultipartFile datei, String beschreibung,
            Mitarbeiter mitarbeiter) throws IOException {
        var gespeichert = dateiablage.speichereBild(lieferant.getId(), datei);

        var bild = new LieferantBild();
        bild.setLieferant(lieferant);
        bild.setOriginalDateiname(gespeichert.originalDateiname());
        bild.setGespeicherterDateiname(gespeichert.gespeicherterDateiname());
        bild.setBeschreibung(beschreibung);
        bild.setErstelltAm(LocalDateTime.now());
        bild.setHochgeladenVon(mitarbeiter);

        return LieferantBildMapper.zuDto(bildRepository.save(bild));
    }

    /**
     * Löscht Bild und Datei.
     *
     * @return {@code false}, wenn das Bild fehlt oder zu einem anderen Lieferanten gehört
     * @throws ResponseStatusException 409, wenn es zum Nachweis einer Wareneingangskontrolle gehört
     */
    @Transactional
    public boolean loesche(Long lieferantId, Long bildId) {
        var bild = bildRepository.findById(bildId).orElse(null);
        if (bild == null || !bild.getLieferant().getId().equals(lieferantId)) {
            return false;
        }
        if (wareneingangFotos.existsByBild_Id(bildId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Dieses Foto gehört zu einer Wareneingangskontrolle und bleibt als Nachweis erhalten.");
        }
        dateiablage.loescheBild(bild);
        bildRepository.delete(bild);
        return true;
    }
}
