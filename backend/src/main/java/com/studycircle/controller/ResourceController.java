
package com.studycircle.controller;

import com.studycircle.model.StudyResource;
import com.studycircle.repo.ResourceRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.UrlResource;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.security.core.Authentication;

import java.nio.file.*;
import java.util.*;

@RestController
@RequestMapping("/api/resources")
public class ResourceController {

    private final ResourceRepository repo;
    private final Path dir;

    public ResourceController(
            ResourceRepository r,
            @Value("${app.upload-dir}") String uploadDir) {
        repo = r;
        dir = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    @GetMapping
    public List<StudyResource> all(@RequestParam(required = false) String q) {
        return q == null
                ? repo.findAll()
                : repo.findByTitleContainingIgnoreCaseOrSubjectContainingIgnoreCase(q, q);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public StudyResource upload(
            @RequestParam("title") String title,
            @RequestParam("subject") String subject,
            @RequestParam("file") MultipartFile file,
            Authentication a) throws Exception {

        if (file.isEmpty() || file.getSize() > 10 * 1024 * 1024) {
            throw new IllegalArgumentException("Choose a file up to 10 MB");
        }

        String type = Objects.toString(file.getContentType(), "");

        if (!(type.equals("application/pdf")
                || type.startsWith("text/")
                || type.equals("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                || type.equals("application/msword"))) {
            throw new IllegalArgumentException("Only PDF, text and Word documents are supported");
        }

        Files.createDirectories(dir);

        String stored = UUID.randomUUID() + "_"
                + Path.of(Objects.toString(file.getOriginalFilename(), "file")).getFileName();

        Files.copy(
                file.getInputStream(),
                dir.resolve(stored),
                StandardCopyOption.REPLACE_EXISTING
        );

        StudyResource r = new StudyResource();
        r.title = title;
        r.subject = subject;
        r.fileName = file.getOriginalFilename();
        r.storedName = stored;
        r.ownerEmail = a.getName();

        return repo.save(r);
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<org.springframework.core.io.Resource> download(
            @PathVariable Long id) throws Exception {

        StudyResource r = repo.findById(id).orElseThrow();

        Path p = dir.resolve(r.storedName).normalize();

        if (!p.startsWith(dir) || !Files.exists(p)) {
            throw new IllegalArgumentException("File not found");
        }

        org.springframework.core.io.Resource resource = new UrlResource(p.toUri());

        String safeFileName = r.fileName.replace("\"", "");

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + safeFileName + "\""
                )
                .body(resource);
    }
}