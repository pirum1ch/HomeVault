package com.homevault.webdav;

import com.homevault.entity.FileMetadataEntity;
import com.homevault.entity.FileStatus;
import com.homevault.repository.FileMetadataRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Optional;

/**
 * Exposes HomeVault-buffered files as a WebDAV server at /webdav/**
 * Handles PROPFIND (directory listing), GET (download), and DELETE.
 * Mount at http://host:8080/webdav/ with any WebDAV client.
 */
@RestController
public class HomeVaultWebDavController {

    private static final Logger log = LoggerFactory.getLogger(HomeVaultWebDavController.class);

    private final FileMetadataRepository fileMetadataRepository;

    public HomeVaultWebDavController(FileMetadataRepository fileMetadataRepository) {
        this.fileMetadataRepository = fileMetadataRepository;
    }

    // No method restriction — catches GET, DELETE, OPTIONS, PROPFIND, HEAD
    @RequestMapping({"/webdav", "/webdav/"})
    public void handleRoot(HttpServletRequest request, HttpServletResponse response) throws IOException {
        switch (request.getMethod().toUpperCase()) {
            case "PROPFIND" -> propfindRoot(response);
            case "OPTIONS" -> options(response);
            default -> response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
        }
    }

    @RequestMapping("/webdav/{name}")
    public void handleFile(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String uri = request.getRequestURI();
        String name = uri.substring(uri.lastIndexOf('/') + 1);

        switch (request.getMethod().toUpperCase()) {
            case "PROPFIND" -> propfindFile(name, response);
            case "GET", "HEAD" -> getFile(name, response);
            case "DELETE" -> deleteFile(name, response);
            case "OPTIONS" -> options(response);
            default -> response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
        }
    }

    private void propfindRoot(HttpServletResponse response) throws IOException {
        List<FileMetadataEntity> files = fileMetadataRepository.findByStatusIn(
                List.of(FileStatus.PENDING, FileStatus.STORED_ON_NAS, FileStatus.RETRYING));

        response.setStatus(207);
        response.setContentType("application/xml; charset=utf-8");
        response.setHeader("DAV", "1");

        try (PrintWriter writer = response.getWriter()) {
            writer.println("<?xml version=\"1.0\" encoding=\"utf-8\"?>");
            writer.println("<D:multistatus xmlns:D=\"DAV:\">");
            writer.println("  <D:response>");
            writer.println("    <D:href>/webdav/</D:href>");
            writer.println("    <D:propstat><D:prop>");
            writer.println("      <D:resourcetype><D:collection/></D:resourcetype>");
            writer.println("      <D:displayname>HomeVault</D:displayname>");
            writer.println("    </D:prop><D:status>HTTP/1.1 200 OK</D:status></D:propstat>");
            writer.println("  </D:response>");

            for (FileMetadataEntity file : files) {
                if (!Files.exists(Paths.get(file.getBufferPath()))) continue;
                String href = "/webdav/" + file.getId() + "_" + sanitize(file.getOriginalName());
                writer.println("  <D:response>");
                writer.println("    <D:href>" + href + "</D:href>");
                writer.println("    <D:propstat><D:prop>");
                writer.println("      <D:resourcetype/>");
                writer.println("      <D:displayname>" + escapeXml(file.getOriginalName()) + "</D:displayname>");
                writer.println("      <D:getcontentlength>" + file.getSize() + "</D:getcontentlength>");
                if (file.getMimeType() != null) {
                    writer.println("      <D:getcontenttype>" + file.getMimeType() + "</D:getcontenttype>");
                }
                writer.println("    </D:prop><D:status>HTTP/1.1 200 OK</D:status></D:propstat>");
                writer.println("  </D:response>");
            }
            writer.println("</D:multistatus>");
        }
    }

    private void propfindFile(String name, HttpServletResponse response) throws IOException {
        Optional<FileMetadataEntity> opt = resolveFile(name);
        if (opt.isEmpty()) { response.sendError(404); return; }
        FileMetadataEntity file = opt.get();

        response.setStatus(207);
        response.setContentType("application/xml; charset=utf-8");
        response.setHeader("DAV", "1");

        try (PrintWriter writer = response.getWriter()) {
            writer.println("<?xml version=\"1.0\" encoding=\"utf-8\"?>");
            writer.println("<D:multistatus xmlns:D=\"DAV:\">");
            writer.println("  <D:response>");
            writer.println("    <D:href>/webdav/" + name + "</D:href>");
            writer.println("    <D:propstat><D:prop>");
            writer.println("      <D:resourcetype/>");
            writer.println("      <D:displayname>" + escapeXml(file.getOriginalName()) + "</D:displayname>");
            writer.println("      <D:getcontentlength>" + file.getSize() + "</D:getcontentlength>");
            if (file.getMimeType() != null) {
                writer.println("      <D:getcontenttype>" + file.getMimeType() + "</D:getcontenttype>");
            }
            writer.println("    </D:prop><D:status>HTTP/1.1 200 OK</D:status></D:propstat>");
            writer.println("  </D:response>");
            writer.println("</D:multistatus>");
        }
    }

    private void getFile(String name, HttpServletResponse response) throws IOException {
        Optional<FileMetadataEntity> opt = resolveFile(name);
        if (opt.isEmpty()) { response.sendError(404); return; }
        FileMetadataEntity file = opt.get();
        Path bufferPath = Paths.get(file.getBufferPath());
        if (!Files.exists(bufferPath)) { response.sendError(404, "Not in buffer"); return; }

        response.setContentType(file.getMimeType() != null ? file.getMimeType() : MediaType.APPLICATION_OCTET_STREAM_VALUE);
        response.setContentLengthLong(file.getSize());
        response.setHeader("Content-Disposition", "attachment; filename=\"" + file.getOriginalName() + "\"");
        Files.copy(bufferPath, response.getOutputStream());
        log.debug("WebDAV GET: {}", file.getOriginalName());
    }

    private void deleteFile(String name, HttpServletResponse response) throws IOException {
        Optional<FileMetadataEntity> opt = resolveFile(name);
        if (opt.isEmpty()) { response.sendError(404); return; }
        FileMetadataEntity file = opt.get();
        try { Files.deleteIfExists(Paths.get(file.getBufferPath())); } catch (IOException ignored) {}
        fileMetadataRepository.deleteById(file.getId());
        response.setStatus(HttpServletResponse.SC_NO_CONTENT);
        log.info("WebDAV DELETE: {}", file.getOriginalName());
    }

    private void options(HttpServletResponse response) {
        response.setHeader("Allow", "OPTIONS, GET, DELETE, PROPFIND");
        response.setHeader("DAV", "1");
        response.setStatus(HttpServletResponse.SC_OK);
    }

    private Optional<FileMetadataEntity> resolveFile(String segment) {
        if (segment == null || segment.length() < 36) return Optional.empty();
        return fileMetadataRepository.findById(segment.substring(0, 36));
    }

    private String sanitize(String name) {
        return name == null ? "" : name.replaceAll("[\\\\/:*?\"<>|\\s]", "_");
    }

    private String escapeXml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
