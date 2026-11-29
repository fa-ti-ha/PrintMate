package com.printmate.common.dto;

import com.printmate.document.Document;
import java.time.LocalDateTime;

public class DocumentDtos {

    public record DocumentResponse(
            Long id,
            String originalFilename,
            String contentType,
            Long fileSize,
            Integer pageCount,
            LocalDateTime uploadedAt
    ) {
        public static DocumentResponse fromEntity(Document doc) {
            return new DocumentResponse(
                    doc.getId(),
                    doc.getOriginalFilename(),
                    doc.getContentType(),
                    doc.getFileSize(),
                    doc.getPageCount(),
                    doc.getUploadedAt()
            );
        }
    }
}

