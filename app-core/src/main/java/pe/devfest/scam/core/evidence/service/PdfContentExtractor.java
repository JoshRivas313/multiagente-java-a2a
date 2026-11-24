package pe.devfest.scam.core.evidence.service;

/** Puerto para leer PDFs: texto embebido y, si no hay texto, la primera pagina renderizada. */
public interface PdfContentExtractor {

    /** @param firstPagePng PNG de la primera pagina; solo se calcula si se pide */
    record PdfContent(String text, byte[] firstPagePng) {
    }

    PdfContent extract(byte[] pdf, boolean renderFirstPage);
}
