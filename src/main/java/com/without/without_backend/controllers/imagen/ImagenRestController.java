package com.without.without_backend.controllers.imagen;

import java.time.Duration;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.without.without_backend.dto.pedido.producto.ProductoResponse;
import com.without.without_backend.dto.usuario.UsuarioResponse;
import com.without.without_backend.services.imagen.ImagenService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
@Tag(name = "Imágenes", description = "Fotos de productos y de perfil. Toda imagen subida se convierte a WebP "
    + "(reducida a 1200 px los productos y 512 px el perfil, sin metadatos EXIF) y se guarda en la base de datos.")
public class ImagenRestController {

    private final ImagenService service;

    @Operation(summary = "Obtener una imagen (WebP)",
        description = "Público: lo usan las etiquetas <img>, que no pueden enviar el JWT. El id es un UUID aleatorio que no se "
            + "puede adivinar. Se guarda en caché un año: cada foto nueva recibe un id nuevo.")
    @SecurityRequirements
    @ApiResponse(responseCode = "200", description = "Imagen WebP", content = @Content(mediaType = "image/webp"))
    @ApiResponse(responseCode = "404", description = "No existe", content = @Content)
    @GetMapping("/imagenes/{id:[0-9a-f\\-]{36}}")
    public ResponseEntity<byte[]> obtener(@PathVariable String id) {
        ImagenService.Archivo archivo = service.obtener(id);
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(archivo.tipoContenido()))
            .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
            .header("X-Content-Type-Options", "nosniff")
            .body(archivo.contenido());
    }

    @Operation(summary = "Subir o reemplazar la foto de un producto",
        description = "Rol: ADMIN. multipart/form-data con el campo 'archivo' (JPG, PNG, GIF, BMP o WebP, máx. 5 MB). "
            + "Se convierte a WebP y reemplaza la foto anterior.")
    @ApiResponse(responseCode = "400", description = "Archivo vacío, formato no permitido, imagen dañada o demasiado grande", content = @Content)
    @PostMapping(value = "/productos/{id}/imagen", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ProductoResponse> subirImagenProducto(@PathVariable Integer id,
            @Parameter(description = "Imagen del producto") @RequestParam("archivo") MultipartFile archivo) {
        return ResponseEntity.ok(service.cambiarImagenProducto(id, archivo));
    }

    @Operation(summary = "Quitar la foto de un producto", description = "Rol: ADMIN.")
    @DeleteMapping("/productos/{id}/imagen")
    public ResponseEntity<ProductoResponse> quitarImagenProducto(@PathVariable Integer id) {
        return ResponseEntity.ok(service.quitarImagenProducto(id));
    }

    @Operation(summary = "Subir o reemplazar mi foto de perfil",
        description = "Cualquier usuario autenticado. multipart/form-data con el campo 'archivo' (máx. 5 MB). Se convierte a WebP de 512 px.")
    @ApiResponse(responseCode = "400", description = "Archivo vacío, formato no permitido o imagen dañada", content = @Content)
    @PutMapping(value = "/usuarios/me/foto", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UsuarioResponse> subirMiFoto(@Parameter(hidden = true) Authentication authentication,
            @Parameter(description = "Foto de perfil") @RequestParam("archivo") MultipartFile archivo) {
        return ResponseEntity.ok(service.cambiarFoto(authentication.getName(), archivo));
    }

    @Operation(summary = "Quitar mi foto de perfil", description = "Cualquier usuario autenticado.")
    @DeleteMapping("/usuarios/me/foto")
    public ResponseEntity<UsuarioResponse> quitarMiFoto(@Parameter(hidden = true) Authentication authentication) {
        return ResponseEntity.ok(service.quitarFoto(authentication.getName()));
    }
}
