package com.calinfo.naoaudit.assignment;

import com.calinfo.naoaudit.common.DynamicListDto;
import org.springframework.web.multipart.MultipartFile;

/** Contrat des opérations du bureau NAO et du portail des organismes audités. */
public interface AssignmentService {
    DynamicListDto<AssignmentResource> list(int start, int limit, String q, String status);
    AssignmentResource read(String id);
    AssignmentResource create(String organisationId, String period, MultipartFile file, String submissionKey);
    AssignmentResource create(String organisationId, String period, MultipartFile file, String submissionKey, ReceiptInputDto fields);
    AssignmentResource act(String id, ActionDto command);
    AssignmentResource upload(String id, String kind, String requestId, String documentId, MultipartFile file);
    AuditFile download(String id, String documentId);
}
