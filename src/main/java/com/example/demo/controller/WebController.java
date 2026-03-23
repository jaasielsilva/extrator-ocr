package com.example.demo.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

import com.example.demo.service.PdfService;

@Controller
public class WebController {

    private final PdfService service;

    public WebController(PdfService service) {
        this.service = service;
    }

    // 🔹 Abre a página (SEM dados ainda)
    @GetMapping("/")
    public String index() {
        return "index";
    }

    // 🔹 Upload + processamento
    @PostMapping("/upload")
    public String upload(@RequestParam("file") MultipartFile file, Model model) {
        try {

            var doc = service.extrairESalvar(file);

            // 🔥 ENVIA TODOS OS DADOS PRA TELA
            model.addAttribute("texto", doc.getTexto());
            model.addAttribute("nome", doc.getNomeCompleto());
            model.addAttribute("cpf", doc.getCpf());
            model.addAttribute("rg", doc.getRg());
            model.addAttribute("dataNascimento", doc.getDataNascimento());

        } catch (Exception e) {

            model.addAttribute("erro", "Erro ao processar: " + e.getMessage());
        }

        return "index";
    }
}