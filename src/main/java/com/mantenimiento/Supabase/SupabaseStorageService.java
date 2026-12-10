package com.mantenimiento.Supabase;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.util.UriUtils;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.UUID;

@Service
public class SupabaseStorageService {

    @Value("${SUPABASE_URL}")
    private String supabaseUrl;

    @Value("${SUPABASE_SERVICE_KEY}")
    private String supabaseKey;

    @Value("${SUPABASE_BUCKET}")
    private String bucket;

    private final RestClient restClient = RestClient.create();

    private static final Set<String> TIPOS_PERMITIDOS = Set.of(
            "image/jpeg", "image/png", "image/webp", "application/pdf"
    );

    public String subirComprobante(MultipartFile archivo, String carpeta) throws IOException {
        if (archivo == null || archivo.isEmpty()) {
            throw new IllegalArgumentException("El archivo está vacío");
        }

        String contentType = archivo.getContentType();
        if (contentType == null || !TIPOS_PERMITIDOS.contains(contentType)) {
            throw new IllegalArgumentException("Formato no permitido. Solo se aceptan JPG, PNG, WEBP o PDF");
        }

        // Generar nombre único para evitar colisiones (ej: gastos/2026-11_uuid.jpg)
        String extension = obtenerExtension(archivo.getOriginalFilename());
        String nombreUnico = carpeta + "/" + UUID.randomUUID() + extension;

        String uploadUrl = supabaseUrl + "/storage/v1/object/" + bucket + "/" + nombreUnico;

        restClient.post()
                .uri(uploadUrl)
                .header("Authorization", "Bearer " + supabaseKey)
                .header("apikey", supabaseKey)
                .contentType(MediaType.parseMediaType(contentType))
                .body(archivo.getBytes())
                .retrieve()
                .toBodilessEntity();

        return nombreUnico;
    }

    public String generarUrlFirmada(String comprobantePath) {
        String objectPath = obtenerRutaObjeto(comprobantePath);
        String encodedObjectPath = Arrays.stream(objectPath.split("/"))
                .map(segment -> UriUtils.encodePathSegment(segment, StandardCharsets.UTF_8))
                .collect(Collectors.joining("/"));
        String signUrl = supabaseUrl + "/storage/v1/object/sign/" + bucket + "/" + encodedObjectPath;

        Map<String, Object> response = restClient.post()
                .uri(signUrl)
                .header("Authorization", "Bearer " + supabaseKey)
                .header("apikey", supabaseKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("expiresIn", 3600))
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});

        if (response == null || !(response.get("signedURL") instanceof String signedUrl) || signedUrl.isBlank()) {
            throw new IllegalStateException("Supabase no devolvió un enlace firmado válido");
        }

        if (signedUrl.startsWith("http://") || signedUrl.startsWith("https://")) {
            return signedUrl;
        }
        if (signedUrl.startsWith("/storage/v1/")) {
            return supabaseUrl + signedUrl;
        }
        return supabaseUrl + "/storage/v1" + (signedUrl.startsWith("/") ? signedUrl : "/" + signedUrl);
    }

    private String obtenerRutaObjeto(String storedPath) {
        if (storedPath == null || storedPath.isBlank()) {
            throw new IllegalArgumentException("El gasto no tiene un comprobante almacenado");
        }

        String path = storedPath.trim();
        if (path.startsWith("http://") || path.startsWith("https://")) {
            URI storedUri = URI.create(path);
            URI configuredUri = URI.create(supabaseUrl);
            if (storedUri.getHost() == null || configuredUri.getHost() == null ||
                    !storedUri.getHost().equalsIgnoreCase(configuredUri.getHost())) {
                throw new IllegalArgumentException("El comprobante no pertenece al almacenamiento configurado");
            }
            path = storedUri.getRawPath();
        } else {
            int queryIndex = path.indexOf('?');
            if (queryIndex >= 0) path = path.substring(0, queryIndex);
        }

        String objectMarker = "/storage/v1/object/";
        int markerIndex = path.indexOf(objectMarker);
        if (markerIndex >= 0) {
            String[] pathSegments = path.substring(markerIndex + objectMarker.length()).split("/");
            int bucketIndex = Set.of("public", "sign", "authenticated").contains(pathSegments[0]) ? 1 : 0;
            if (pathSegments.length <= bucketIndex + 1) {
                throw new IllegalArgumentException("La ruta del comprobante no es válida");
            }
            path = Arrays.stream(pathSegments)
                    .skip(bucketIndex + 1L)
                    .collect(Collectors.joining("/"));
        } else {
            path = path.replaceFirst("^/+", "");
        }

        if (path.isBlank() || Arrays.stream(path.split("/")).anyMatch(segment ->
                segment.isBlank() || segment.equals(".") || segment.equals(".."))) {
            throw new IllegalArgumentException("La ruta del comprobante no es válida");
        }
        return path;
    }

    private String obtenerExtension(String nombreOriginal) {
        if (nombreOriginal != null && nombreOriginal.contains(".")) {
            return nombreOriginal.substring(nombreOriginal.lastIndexOf("."));
        }
        return "";
    }
}