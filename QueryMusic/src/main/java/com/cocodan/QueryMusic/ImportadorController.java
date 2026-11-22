package com.cocodan.QueryMusic;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ImportadorController {

    @Autowired
    private ImportadorMusicaService importadorService;

    @GetMapping("/api/importar")
    public String importar(
            @RequestParam String artista,
            @RequestParam(defaultValue = "200") int limite) {
        return importadorService.importarPorArtista(artista, limite);
    }
}