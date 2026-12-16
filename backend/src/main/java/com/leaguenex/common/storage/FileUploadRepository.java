package com.leaguenex.common.storage;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FileUploadRepository extends JpaRepository<FileUpload, UUID> {
}
