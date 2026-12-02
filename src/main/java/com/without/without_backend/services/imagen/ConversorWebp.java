package com.without.without_backend.services.imagen;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Iterator;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

import org.springframework.stereotype.Component;

/**
 * Convierte una imagen subida (JPG, PNG, GIF, BMP o WebP) a WebP con pérdida, reducida a un tamaño máximo.
 * - Lee las dimensiones ANTES de decodificar y rechaza imágenes gigantes (protección contra "bombas" de descompresión).
 * - Reduce en pasos de 1/2 y luego con interpolación bicúbica (mejor calidad que un solo escalado grande).
 * - Conserva la transparencia (WebP admite canal alfa); el resultado no lleva metadatos EXIF (ubicación GPS, cámara, etc.).
 * Usa el codificador nativo de libwebp que aporta la dependencia webp-imageio (registrado en ImageIO).
 */
@Component
public class ConversorWebp {

    /** Límite de píxeles de la imagen original (≈ 40 MP): evita agotar la memoria al decodificar. */
    static final long MAX_PIXELES = 40_000_000L;
    static final float CALIDAD = 0.82f;

    public record Resultado(byte[] webp, int ancho, int alto) {}

    public Resultado convertir(InputStream entrada, int ladoMaximo) throws IOException {
        BufferedImage original = leer(entrada);
        BufferedImage reducida = reducir(original, ladoMaximo);
        return new Resultado(codificar(reducida), reducida.getWidth(), reducida.getHeight());
    }

    private BufferedImage leer(InputStream entrada) throws IOException {
        try (ImageInputStream stream = ImageIO.createImageInputStream(entrada)) {
            if (stream == null) throw new IllegalArgumentException("No se pudo leer el archivo de imagen.");
            Iterator<ImageReader> lectores = ImageIO.getImageReaders(stream);
            if (!lectores.hasNext()) {
                throw new IllegalArgumentException("El archivo no es una imagen válida. Usa JPG, PNG, GIF, BMP o WebP.");
            }
            ImageReader lector = lectores.next();
            try {
                lector.setInput(stream, true, true);
                long pixeles = (long) lector.getWidth(0) * lector.getHeight(0);
                if (pixeles > MAX_PIXELES) {
                    throw new IllegalArgumentException("La imagen es demasiado grande (máximo 40 megapíxeles).");
                }
                return lector.read(0);
            } finally {
                lector.dispose();
            }
        }
    }

    static BufferedImage reducir(BufferedImage origen, int ladoMaximo) {
        boolean alfa = origen.getColorModel().hasAlpha();
        int tipo = alfa ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        double escala = Math.min(1.0, (double) ladoMaximo / Math.max(origen.getWidth(), origen.getHeight()));
        int anchoFinal = Math.max(1, (int) Math.round(origen.getWidth() * escala));
        int altoFinal = Math.max(1, (int) Math.round(origen.getHeight() * escala));

        BufferedImage actual = origen;
        int ancho = origen.getWidth();
        int alto = origen.getHeight();
        // Pasos de 1/2 mientras falte más del doble: evita el aspecto "pixelado" de una reducción grande en un paso.
        while (ancho / 2 >= anchoFinal && alto / 2 >= altoFinal) {
            ancho /= 2;
            alto /= 2;
            actual = dibujar(actual, ancho, alto, tipo);
        }
        // Último paso (o solo normalizar el tipo de píxel, p. ej. imágenes con paleta o escala de grises).
        return dibujar(actual, anchoFinal, altoFinal, tipo);
    }

    private static BufferedImage dibujar(BufferedImage origen, int ancho, int alto, int tipo) {
        BufferedImage destino = new BufferedImage(ancho, alto, tipo);
        Graphics2D g = destino.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.drawImage(origen, 0, 0, ancho, alto, null);
        } finally {
            g.dispose();
        }
        return destino;
    }

    private static byte[] codificar(BufferedImage imagen) throws IOException {
        Iterator<ImageWriter> escritores = ImageIO.getImageWritersByMIMEType("image/webp");
        if (!escritores.hasNext()) throw new IllegalStateException("No hay codificador WebP disponible en el servidor.");
        ImageWriter escritor = escritores.next();
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream stream = new MemoryCacheImageOutputStream(salida)) {
            ImageWriteParam parametros = escritor.getDefaultWriteParam();
            parametros.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            String[] tipos = parametros.getCompressionTypes();
            parametros.setCompressionType(Arrays.stream(tipos)
                .filter(t -> t.toLowerCase().contains("lossy")).findFirst().orElse(tipos[0]));
            parametros.setCompressionQuality(CALIDAD);
            escritor.setOutput(stream);
            escritor.write(null, new IIOImage(imagen, null, null), parametros);
        } finally {
            escritor.dispose();
        }
        return salida.toByteArray();
    }
}
