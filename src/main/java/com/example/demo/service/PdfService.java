package com.example.demo.service;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.example.demo.model.Documento;
import com.example.demo.repository.DocumentoRepository;

import net.sourceforge.tess4j.ITesseract;
import net.sourceforge.tess4j.Tesseract;

@Service
public class PdfService {

    private static final Logger log = LoggerFactory.getLogger(PdfService.class);

    private final DocumentoRepository repository;

    public PdfService(DocumentoRepository repository) {
        this.repository = repository;
    }

    public Documento extrairESalvar(MultipartFile file) throws Exception {

        // 🛡️ NOVO: Validação de segurança antes de começar
        validarArquivo(file);

        log.info("📥 Iniciando processamento do arquivo: {}", file.getOriginalFilename());

        String textoExtraido = "";
        String contentType = file.getContentType();

        log.info("📄 Tipo do arquivo: {}", contentType);

        try {

            if (contentType != null && contentType.contains("pdf")) {

                log.info("📑 Arquivo identificado como PDF");

                try (PDDocument document = PDDocument.load(file.getInputStream())) {

                    PDFTextStripper stripper = new PDFTextStripper();
                    textoExtraido = stripper.getText(document).trim();

                    log.info("🧾 Texto extraído diretamente do PDF: {} caracteres", textoExtraido.length());

                    if (textoExtraido.isEmpty()) {

                        log.warn("⚠️ PDF sem texto, iniciando OCR...");

                        PDFRenderer renderer = new PDFRenderer(document);
                        ITesseract tesseract = criarTesseract();

                        StringBuilder sb = new StringBuilder();

                        for (int i = 0; i < document.getNumberOfPages(); i++) {

                            log.info("📸 Processando página {} com OCR", i + 1);

                            BufferedImage image = renderer.renderImageWithDPI(i, 300);
                            image = melhorarImagem(image);

                            sb.append(tesseract.doOCR(image)).append("\n");
                        }

                        textoExtraido = sb.toString();
                    }
                }

            } else {

                log.info("🖼️ Arquivo identificado como imagem");

                ITesseract tesseract = criarTesseract();

                BufferedImage image = ImageIO.read(file.getInputStream());

                if (image == null) {
                    throw new RuntimeException("Erro ao ler imagem");
                }

                image = melhorarImagem(image);

                textoExtraido = tesseract.doOCR(image);
            }

            log.info("📄 OCR finalizado. Tamanho do texto: {}", textoExtraido.length());
            log.debug("🧠 TEXTO OCR:\n{}", textoExtraido);

            String nome = extrairNome(textoExtraido);
            String cpf = extrairCpf(textoExtraido);
            String rg = extrairRg(textoExtraido);
            String dataNascimento = extrairDataNascimento(textoExtraido);

            log.info("👤 Nome extraído: {}", nome);
            log.info("🪪 CPF extraído: {}", cpf);
            log.info("📄 RG extraído: {}", rg);
            log.info("📅 Data de Nascimento extraída: {}", dataNascimento);

            Documento doc = new Documento();
            doc.setTexto(textoExtraido);
            doc.setNomeArquivo(file.getOriginalFilename());
            doc.setNomeCompleto(nome);
            doc.setCpf(cpf);
            doc.setRg(rg);
            doc.setDataNascimento(dataNascimento);

            Documento salvo = repository.save(doc);

            log.info("✅ Documento salvo com ID: {}", salvo.getId());

            return salvo;

        } catch (Exception e) {

            log.error("❌ Erro ao processar arquivo", e);
            throw e;
        }
    }

    // 🆕 NOVO: Método para buscar o histórico no banco
    public List<Documento> listarHistorico() {
        return repository.findAll();
    }

    // 🛡️ NOVO: Método de validação de arquivo
    private void validarArquivo(MultipartFile arquivo) {
        if (arquivo == null || arquivo.isEmpty()) {
            throw new IllegalArgumentException("O arquivo não pode ser vazio.");
        }

        String contentType = arquivo.getContentType();
        String filename = arquivo.getOriginalFilename();

        List<String> mimeTypesPermitidos = Arrays.asList("application/pdf", "image/png", "image/jpeg", "image/jpg");

        if (contentType == null || !mimeTypesPermitidos.contains(contentType)) {
            throw new IllegalArgumentException("❌ Tipo de arquivo não suportado: " + contentType + ". Apenas PDF e imagens (PNG, JPG) são permitidos.");
        }

        if (filename == null) {
            throw new IllegalArgumentException("❌ Nome do arquivo inválido.");
        }

        String lowerFilename = filename.toLowerCase();
        if (!lowerFilename.endsWith(".pdf") && !lowerFilename.endsWith(".png")
                && !lowerFilename.endsWith(".jpg") && !lowerFilename.endsWith(".jpeg")) {
            throw new IllegalArgumentException("❌ Extensão de arquivo inválida. Use apenas .pdf, .png ou .jpg.");
        }
    }

    // 🔧 OCR CONFIG
    private ITesseract criarTesseract() {

        Tesseract tesseract = new Tesseract();

        String path = new java.io.File("tessdata").getAbsolutePath();

        log.info("📁 Caminho tessdata: {}", path);
        log.info("📂 Arquivo por.traineddata existe? {}", new java.io.File("tessdata/por.traineddata").exists());

        tesseract.setDatapath(path);
        tesseract.setLanguage("por");

        return tesseract;
    }

    // 🧠 MELHORA IMAGEM (ESSENCIAL)
    private BufferedImage melhorarImagem(BufferedImage original) {

        BufferedImage nova = new BufferedImage(
                original.getWidth(),
                original.getHeight(),
                BufferedImage.TYPE_BYTE_GRAY
        );

        Graphics2D g = nova.createGraphics();
        g.drawImage(original, 0, 0, null);
        g.dispose();

        return nova;
    }

    // 🔍 CPF INTELIGENTE
    private String extrairCpf(String texto) {
        Pattern p = Pattern.compile("(?i)CPF[\\s:.]*([0-9\\.\\-]{11,14})");
        Matcher m = p.matcher(texto);

        if (m.find()) {
            String cpfSujo = m.group(1);
            return cpfSujo.replaceAll("[^0-9]", ""); // Trata e salva apenas números
        }

        // Fallback: busca por formato de CPF mesmo sem a palavra CPF
        p = Pattern.compile("\\b\\d{3}\\.\\d{3}\\.\\d{3}-\\d{2}\\b");
        m = p.matcher(texto);
        if (m.find()) {
            return m.group().replaceAll("[^0-9]", "");
        }

        return "CPF não encontrado";
    }

    // 🔍 NOME INTELIGENTE
    private String extrairNome(String texto) {
        Pattern pattern = Pattern.compile("(?i)NOME[\\s:.]+([A-ZÁÉÍÓÚÃÕÇ ]{5,})");
        Matcher matcher = pattern.matcher(texto.toUpperCase());

        if (matcher.find()) {
            return matcher.group(1)
                    .replaceAll("[^A-ZÁÉÍÓÚÃÕÇ ]", "")
                    .trim();
        }

        return "Nome não encontrado";
    }

    // 🔍 DATA DE NASCIMENTO INTELIGENTE
    private String extrairDataNascimento(String texto) {
        Pattern pattern = Pattern.compile("\\b(\\d{2}/\\d{2}/\\d{4})\\b");
        Matcher matcher = pattern.matcher(texto);

        if (matcher.find()) {
            return matcher.group(1);
        }

        return "Data não encontrada";
    }

    // 🔍 RG INTELIGENTE
    private String extrairRg(String texto) {
        Pattern pattern = Pattern.compile("(?i)(?:RG|REGISTRO GERAL)[\\s:.]*([0-9\\.\\-Xx]{8,14})");
        Matcher matcher = pattern.matcher(texto);

        if (matcher.find()) {
            String rgSujo = matcher.group(1);
            return rgSujo.replaceAll("[^0-9Xx]", "").toUpperCase(); // Trata mantendo números e X
        }

        // Fallback: formato comum de RG (ex: 12.345.678-9)
        pattern = Pattern.compile("\\b\\d{1,2}\\.\\d{3}\\.\\d{3}-[0-9Xx]\\b");
        matcher = pattern.matcher(texto);
        if (matcher.find()) {
            return matcher.group().replaceAll("[^0-9Xx]", "").toUpperCase();
        }

        return "RG não encontrado";
    }

    // 🧹 LIMPA TEXTO (remover lixo do OCR)
    private String limparTexto(String texto) {

        return texto
                .replaceAll("[^\\p{L}\\p{N}\\s:./-]", "") // remove lixo mantendo letras/números úteis
                .replaceAll("(REPÚBLICA FEDERATIVA DO BRASIL)", "") // remove cabeçalho
                .replaceAll("(CARTEIRA DE IDENTIDADE)", "")
                .replaceAll("\\s{2,}", "\n") // quebra linhas corretamente
                .trim();
    }

    // 🆕 NOVO: Método assíncrono que roda em background
    @Async
    public CompletableFuture<Documento> processarEmBackground(MultipartFile file) {
        try {
            // Chama o método existente que já faz todo o trabalho
            Documento doc = extrairESalvar(file);
            return CompletableFuture.completedFuture(doc);
        } catch (Exception e) {
            log.error("❌ Erro no processamento assíncrono", e);
            return CompletableFuture.failedFuture(e);
        }
    }
}
