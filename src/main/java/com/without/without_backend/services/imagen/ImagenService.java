package com.without.without_backend.services.imagen;

import java.io.IOException;
import java.io.InputStream;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.without.without_backend.dto.pedido.producto.ProductoResponse;
import com.without.without_backend.dto.usuario.UsuarioResponse;
import com.without.without_backend.entities.imagen.Imagen;
import com.without.without_backend.entities.pedido.Producto;
import com.without.without_backend.entities.usuario.Usuario;
import com.without.without_backend.mappers.pedido.ProductoMapper;
import com.without.without_backend.mappers.usuario.UsuarioMapper;
import com.without.without_backend.repositories.imagen.ImagenRepository;
import com.without.without_backend.repositories.pedido.ProductoRepository;
import com.without.without_backend.repositories.usuario.UsuarioRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Fotos de productos y de perfil.
 * Flujo al subir: validar tipo y tamaño → convertir a WebP reducido (ConversorWebp) → guardar en la tabla imagen
 * → asociar al producto/usuario → borrar la foto anterior. Cada foto nueva tiene un id nuevo, por eso el navegador
 * puede guardarla en caché "para siempre" sin mostrar nunca una versión vieja.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ImagenService {

    /** Tamaño máximo del archivo ORIGINAL (debe coincidir con spring.servlet.multipart.max-file-size). */
    public static final long MAX_BYTES = 5L * 1024 * 1024;
    /** Lado mayor máximo tras la conversión: suficiente para las tarjetas del catálogo y el avatar en pantallas HiDPI. */
    static final int LADO_PRODUCTO = 1200;
    static final int LADO_PERFIL = 512;
    private static final Set<String> TIPOS_PERMITIDOS = Set.of("image/jpeg", "image/png", "image/gif", "image/bmp", "image/webp");

    private final ImagenRepository imagenes;
    private final ProductoRepository productos;
    private final UsuarioRepository usuarios;
    private final ConversorWebp conversor;
    private final ProductoMapper productoMapper;
    private final UsuarioMapper usuarioMapper;

    @Transactional
    public ProductoResponse cambiarImagenProducto(Integer idProducto, MultipartFile archivo) {
        Producto producto = buscarProducto(idProducto);
        String anterior = producto.getIdImagen();
        producto.setIdImagen(guardar(archivo, LADO_PRODUCTO).getIdImagen());
        borrar(anterior);
        return productoMapper.toResponse(producto);
    }

    @Transactional
    public ProductoResponse quitarImagenProducto(Integer idProducto) {
        Producto producto = buscarProducto(idProducto);
        borrar(producto.getIdImagen());
        producto.setIdImagen(null);
        return productoMapper.toResponse(producto);
    }

    /** Foto de perfil del usuario autenticado (el correo sale del JWT, nunca del request). */
    @Transactional
    public UsuarioResponse cambiarFoto(String correo, MultipartFile archivo) {
        Usuario usuario = buscarUsuario(correo);
        String anterior = usuario.getIdFoto();
        usuario.setIdFoto(guardar(archivo, LADO_PERFIL).getIdImagen());
        borrar(anterior);
        return usuarioMapper.toResponse(usuario);
    }

    @Transactional
    public UsuarioResponse quitarFoto(String correo) {
        Usuario usuario = buscarUsuario(correo);
        borrar(usuario.getIdFoto());
        usuario.setIdFoto(null);
        return usuarioMapper.toResponse(usuario);
    }

    /** Bytes y tipo de una imagen, leídos dentro de la transacción (el contenido es LAZY). */
    public record Archivo(byte[] contenido, String tipoContenido) {}

    @Transactional(readOnly = true)
    public Archivo obtener(String idImagen) {
        Imagen imagen = imagenes.findById(idImagen)
            .orElseThrow(() -> new NoSuchElementException("Imagen no encontrada"));
        return new Archivo(imagen.getContenido(), imagen.getTipoContenido());
    }

    private Imagen guardar(MultipartFile archivo, int ladoMaximo) {
        validar(archivo);
        ConversorWebp.Resultado webp;
        try (InputStream entrada = archivo.getInputStream()) {
            webp = conversor.convertir(entrada, ladoMaximo);
        } catch (IOException e) {
            throw new IllegalArgumentException("No se pudo procesar la imagen. Prueba con otro archivo JPG, PNG o WebP.");
        }
        Imagen imagen = imagenes.save(Imagen.builder()
            .idImagen(UUID.randomUUID().toString())
            .contenido(webp.webp())
            .tipoContenido("image/webp")
            .ancho(webp.ancho())
            .alto(webp.alto())
            .bytesOriginal(archivo.getSize())
            .bytesWebp((long) webp.webp().length)
            .build());
        log.info("Imagen {} guardada en WebP: {}x{}, {} KB -> {} KB", imagen.getIdImagen(), webp.ancho(), webp.alto(),
            archivo.getSize() / 1024, webp.webp().length / 1024);
        return imagen;
    }

    private static void validar(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) throw new IllegalArgumentException("Selecciona una imagen.");
        if (archivo.getSize() > MAX_BYTES) throw new IllegalArgumentException("La imagen supera los 5 MB permitidos.");
        String tipo = archivo.getContentType() == null ? "" : archivo.getContentType().toLowerCase();
        // El tipo declarado es solo un primer filtro; el contenido real lo verifica ImageIO al decodificar.
        if (!TIPOS_PERMITIDOS.contains(tipo)) {
            throw new IllegalArgumentException("Formato no permitido. Usa JPG, PNG, GIF, BMP o WebP.");
        }
    }

    private void borrar(String idImagen) {
        if (idImagen != null) imagenes.deleteById(idImagen);
    }

    private Producto buscarProducto(Integer id) {
        return productos.findById(id).orElseThrow(() -> new NoSuchElementException("Producto no encontrado"));
    }

    private Usuario buscarUsuario(String correo) {
        return usuarios.findByCorreo(correo).orElseThrow(() -> new NoSuchElementException("Usuario no encontrado"));
    }
}
