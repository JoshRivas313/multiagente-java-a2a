package pe.devfest.scam.core.evidence.service.impl;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;

import jakarta.enterprise.context.ApplicationScoped;
import pe.devfest.scam.core.common.model.DomainException;
import pe.devfest.scam.core.evidence.service.PdfContentExtractor;

@ApplicationScoped
public class PdfBoxContentExtractor implements PdfContentExtractor {

    static final int MAX_PAGES = 10;

    @Override
    public PdfContent extract(byte[] pdf, boolean renderFirstPage) {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            if (doc.isEncrypted()) {
                throw DomainException.unsupported("El PDF esta protegido con contrasena.");
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setEndPage(Math.min(MAX_PAGES, doc.getNumberOfPages()));
            String text = stripper.getText(doc).trim();
            byte[] png = null;
            if (renderFirstPage && doc.getNumberOfPages() > 0) {
                BufferedImage img = new PDFRenderer(doc).renderImageWithDPI(0, 110);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                ImageIO.write(img, "png", out);
                png = out.toByteArray();
            }
            return new PdfContent(text, png);
        } catch (IOException e) {
            throw DomainException.invalid("No se pudo leer el PDF: el archivo esta danado o no es un PDF valido.");
        }
    }
}
