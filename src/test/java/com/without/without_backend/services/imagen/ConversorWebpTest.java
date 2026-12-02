package com.without.without_backend.services.imagen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ConversorWebpTest {

    private final ConversorWebp conversor = new ConversorWebp();

    private static byte[] imagen(int ancho, int alto, String formato, int tipo) throws Exception {
        BufferedImage img = new BufferedImage(ancho, alto, tipo);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(0, 119, 204));
        g.fillRect(0, 0, ancho / 2, alto);
        g.setColor(Color.ORANGE);
        g.fillOval(ancho / 4, alto / 4, ancho / 2, alto / 2);
        g.dispose();
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(img, formato, salida);
        return salida.toByteArray();
    }

    private static boolean esWebp(byte[] datos) {
        return datos.length > 12
            && new String(datos, 0, 4, StandardCharsets.US_ASCII).equals("RIFF")
            && new String(datos, 8, 4, StandardCharsets.US_ASCII).equals("WEBP");
    }

    @Test
    @DisplayName("IMG01 convierte un JPG grande a WebP y lo reduce al lado máximo conservando la proporción")
    void convierteJpgAWebpReducido() throws Exception {
        byte[] jpg = imagen(3000, 2000, "jpg", BufferedImage.TYPE_INT_RGB);
        ConversorWebp.Resultado r = conversor.convertir(new ByteArrayInputStream(jpg), 1200);
        assertTrue(esWebp(r.webp()), "La salida debe ser un archivo WebP (RIFF....WEBP)");
        assertEquals(1200, r.ancho());
        assertEquals(800, r.alto());
    }

    @Test
    @DisplayName("IMG02 convierte un PNG con transparencia sin agrandar imágenes pequeñas")
    void conviertePngConAlfaSinAgrandar() throws Exception {
        byte[] png = imagen(300, 200, "png", BufferedImage.TYPE_INT_ARGB);
        ConversorWebp.Resultado r = conversor.convertir(new ByteArrayInputStream(png), 512);
        assertTrue(esWebp(r.webp()));
        assertEquals(300, r.ancho());
        assertEquals(200, r.alto());
    }

    @Test
    @DisplayName("IMG03 rechaza un archivo que no es una imagen")
    void rechazaArchivoQueNoEsImagen() {
        byte[] texto = "esto no es una imagen".getBytes(StandardCharsets.UTF_8);
        assertThrows(IllegalArgumentException.class, () -> conversor.convertir(new ByteArrayInputStream(texto), 512));
    }
}
