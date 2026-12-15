package com.ntt.file_service.external.cloudinary;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.ntt.common_lib.enums.FileOwnerType;
import com.ntt.common_lib.exception.AppException;
import com.ntt.common_web.exception.CommonErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class CloudinaryStorageGateway {

    private static final String KEY_PUBLIC_ID = "public_id";
    private static final String KEY_SECURE_URL = "secure_url";
    private static final String KEY_RESULT = "result";

    private final Cloudinary cloudinary;
    private final CloudinaryProperties properties;

    public StoredMediaResult upload(MultipartFile file, FileOwnerType ownerType) {
        try {
            String targetFolder = resolveFolder(ownerType);

            Map<?, ?> uploadResult = cloudinary.uploader().upload(
                    file.getBytes(),
                    ObjectUtils.asMap(
                            "folder", targetFolder,
                            "resource_type", "auto"
                    )
            );

            String publicId = (String) uploadResult.get(KEY_PUBLIC_ID);
            String secureUrl = (String) uploadResult.get(KEY_SECURE_URL);
            return new StoredMediaResult(publicId, secureUrl);
        } catch (IOException e) {
            log.error("Failed to upload file to Cloudinary for ownerType={}", ownerType, e);
            throw new AppException(CommonErrorCode.UNCATEGORIZED_EXCEPTION);
        }
    }

    public void delete(String publicId) {
        try {
            Map<?, ?> result = cloudinary.uploader().destroy(publicId, ObjectUtils.emptyMap());
            log.info("Deleted file from Cloudinary: {}, result: {}", publicId, result.get(KEY_RESULT));
        } catch (IOException e) {
            log.error("Failed to delete file from Cloudinary with publicId: {}", publicId, e);
        }
    }

    private String resolveFolder(FileOwnerType ownerType) {
        String baseFolder = properties.getFolder();
        String subFolder = ownerType.name().toLowerCase();
        if (baseFolder == null || baseFolder.isBlank()) {
            return subFolder;
        }
        return baseFolder + "/" + subFolder;
    }
}