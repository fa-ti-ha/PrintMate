package com.printmate.document;

import com.printmate.common.exception.FileProcessingException;
import com.printmate.common.exception.ResourceNotFoundException;
import com.printmate.common.exception.UnauthorizedAccessException;
import com.printmate.user.Role;
import com.printmate.user.User;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import java.util.List;
import java.util.UUID;
import java.util.Locale;
import com.printmate.order.PrintOrderRepository;
import com.printmate.common.exception.InvalidOperationException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class DocumentServiceImpl implements DocumentService {

    private final DocumentRepository documentRepository;
    private final Path storageDirectory;
    private final MeterRegistry meterRegistry;
    private final PrintOrderRepository orderRepository;
    private final long maxUploadBytes;

    public DocumentServiceImpl(DocumentRepository documentRepository,
                               @Value("${printmate.upload-dir:./uploads}") String uploadDir,
                               MeterRegistry meterRegistry, PrintOrderRepository orderRepository,
                               @Value("${spring.servlet.multipart.max-file-size:25MB}") DataSize maxUploadSize) {
        this.documentRepository = documentRepository;
        this.storageDirectory = Paths.get(uploadDir).toAbsolutePath().normalize();
        this.meterRegistry = meterRegistry;
        this.orderRepository = orderRepository;
        this.maxUploadBytes = maxUploadSize.toBytes();
        initStorage();
    }

    private void initStorage() {
        try {
            if (!Files.exists(storageDirectory)) {
                Files.createDirectories(storageDirectory);
            }
        } catch (IOException e) {
            throw new FileProcessingException("Could not initialize document storage directory", e);
        }
    }

    @Override
    @Transactional
    public Document uploadPdf(MultipartFile file, User user) {
        if (file == null || file.isEmpty()) {
            recordUploadMetric("failure_empty");
            throw new FileProcessingException("Uploaded file cannot be empty.");
        }
        if (file.getSize() > maxUploadBytes) throw new MaxUploadSizeExceededException(maxUploadBytes);

        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null || originalFilename.isBlank()) {
            originalFilename = "document.pdf";
        }
        originalFilename = cleanFilename(originalFilename);

        if (!originalFilename.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            recordUploadMetric("failure_non_pdf");
            throw new FileProcessingException("Only PDF files are supported.");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
            if (bytes.length > maxUploadBytes) throw new MaxUploadSizeExceededException(maxUploadBytes);
        } catch (IOException e) {
            recordUploadMetric("failure_read");
            throw new FileProcessingException("Failed to read uploaded file", e);
        }

        int pageCount;
        try (PDDocument pdDocument = Loader.loadPDF(bytes)) {
            if (pdDocument.isEncrypted()) {
                recordUploadMetric("failure_encrypted");
                throw new FileProcessingException("Password-protected or encrypted PDFs are not supported.");
            }
            pageCount = pdDocument.getNumberOfPages();
            if (pageCount < 1) {
                recordUploadMetric("failure_zero_pages");
                throw new FileProcessingException("PDF file contains no valid pages.");
            }
        } catch (FileProcessingException e) {
            throw e;
        } catch (Exception e) {
            recordUploadMetric("failure_corrupt");
            throw new FileProcessingException("Invalid or corrupted PDF document: " + e.getMessage(), e);
        }

        String storedFilename = UUID.randomUUID() + ".pdf";
        Path targetPath = storageDirectory.resolve(storedFilename).normalize();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) removeStoredFile(targetPath);
                }
            });
        }

        if (!targetPath.getParent().equals(storageDirectory)) {
            recordUploadMetric("failure_path_traversal");
            throw new FileProcessingException("Security violation: Invalid storage path.");
        }

        try {
            Files.write(targetPath, bytes, StandardOpenOption.CREATE_NEW);
        } catch (IOException e) {
            recordUploadMetric("failure_save");
            throw new FileProcessingException("Failed to store uploaded PDF file", e);
        }

        Document document = new Document(
                user,
                originalFilename,
                storedFilename,
                "application/pdf",
                (long) bytes.length,
                pageCount,
                targetPath.toString()
        );

        Document saved = documentRepository.save(document);
        recordUploadMetric("success");
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public Document getDocumentById(Long id) {
        return documentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found with ID: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public Resource loadFileAsResource(Long documentId, User requestingUser) {
        Document document = getAuthorizedDocument(documentId, requestingUser);

        try {
            Path filePath = Paths.get(document.getStoragePath()).toAbsolutePath().normalize();
            if (!filePath.startsWith(storageDirectory)) throw new FileProcessingException("Invalid stored file path.");
            Resource resource = new UrlResource(filePath.toUri());
            if (resource.exists() && resource.isReadable()) {
                return resource;
            } else {
                throw new ResourceNotFoundException("File not found on storage: " + document.getOriginalFilename());
            }
        } catch (MalformedURLException e) {
            throw new FileProcessingException("Malformed file URL", e);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<Document> getUserDocuments(User user) {
        return documentRepository.findByUploadedByOrderByUploadedAtDesc(user);
    }

    @Override
    @Transactional(readOnly = true)
    public Document getAuthorizedDocument(Long id, User user) {
        Document document = getDocumentById(id);
        if (!document.getUploadedBy().getId().equals(user.getId()) && user.getRole() == Role.CUSTOMER) {
            throw new UnauthorizedAccessException("You are not authorized to access this document.");
        }
        return document;
    }

    @Override
    @Transactional
    public Document renameDocument(Long id, String filename, User user) {
        Document document = getAuthorizedDocument(id, user);
        if (!document.getUploadedBy().getId().equals(user.getId())) throw new UnauthorizedAccessException("Only the owner can rename a document.");
        document.setOriginalFilename(cleanFilename(filename));
        return documentRepository.save(document);
    }

    @Override
    @Transactional
    public void deleteDocument(Long id, User user) {
        Document document = getAuthorizedDocument(id, user);
        if (!document.getUploadedBy().getId().equals(user.getId())) throw new UnauthorizedAccessException("Only the owner can delete a document.");
        if (orderRepository.existsByDocumentId(id)) throw new InvalidOperationException("Documents attached to orders must be retained for the order history.");
        Path path = Paths.get(document.getStoragePath()).toAbsolutePath().normalize();
        if (!path.startsWith(storageDirectory)) throw new FileProcessingException("Invalid stored file path.");
        documentRepository.delete(document);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { removeStoredFile(path); }
        });
    }

    private String cleanFilename(String filename) {
        if (filename == null) throw new FileProcessingException("A PDF filename is required.");
        String clean = filename.replace('\\', '/');
        clean = clean.substring(clean.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}]", "").trim();
        if (clean.length() < 5 || clean.length() > 255 || !clean.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw new FileProcessingException("Use a PDF filename of at most 255 characters.");
        }
        return clean;
    }

    private void removeStoredFile(Path path) {
        try { Files.deleteIfExists(path); }
        catch (IOException ex) { org.slf4j.LoggerFactory.getLogger(getClass()).warn("Could not remove stored document {}", path, ex); }
    }

    private void recordUploadMetric(String result) {
        if (meterRegistry != null) {
            meterRegistry.counter("printmate.pdf.uploads", "result", result).increment();
        }
    }
}
