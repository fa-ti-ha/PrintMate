package com.printmate.document;

import com.printmate.auth.CustomUserDetails;
import com.printmate.common.dto.DocumentDtos.DocumentResponse;
import com.printmate.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ContentDisposition;
import java.nio.charset.StandardCharsets;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/documents")
@Tag(name = "Documents", description = "PDF Document upload, metadata, and secure download")
public class DocumentApiController {

    private final DocumentService documentService;

    public DocumentApiController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload and validate a PDF document")
    public ResponseEntity<ApiResponse<DocumentResponse>> uploadDocument(
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        Document document = documentService.uploadPdf(file, userDetails.getUser());
        return ResponseEntity.status(201).body(ApiResponse.ok("PDF uploaded and validated successfully", DocumentResponse.fromEntity(document)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get document metadata by ID")
    public ResponseEntity<ApiResponse<DocumentResponse>> getDocument(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        Document document = documentService.getAuthorizedDocument(id, userDetails.getUser());
        return ResponseEntity.ok(ApiResponse.ok(DocumentResponse.fromEntity(document)));
    }

    @GetMapping("/{id}/download")
    @Operation(summary = "Download authorized PDF document")
    public ResponseEntity<Resource> downloadDocument(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        Document doc = documentService.getDocumentById(id);
        Resource resource = documentService.loadFileAsResource(id, userDetails.getUser());

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(doc.getOriginalFilename(), StandardCharsets.UTF_8).build().toString())
                .body(resource);
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<DocumentResponse>>> list(@AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(documentService.getUserDocuments(principal.getUser()).stream().map(DocumentResponse::fromEntity).toList()));
    }

    public record RenameRequest(@NotBlank @Size(max = 255) String filename) {}

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<DocumentResponse>> rename(@PathVariable Long id, @Valid @RequestBody RenameRequest request,
            @AuthenticationPrincipal CustomUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(DocumentResponse.fromEntity(documentService.renameDocument(id, request.filename(), principal.getUser()))));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, @AuthenticationPrincipal CustomUserDetails principal) {
        documentService.deleteDocument(id, principal.getUser());
        return ResponseEntity.noContent().build();
    }
}
