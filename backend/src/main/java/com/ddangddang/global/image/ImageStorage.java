package com.ddangddang.global.image;

import com.ddangddang.global.exception.BusinessException;
import com.ddangddang.global.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/* ===============================
 *  사진을 서버 디스크에 저장한다.
 *  DB에는 store()가 돌려준 저장 위치만 남긴다. S3 등으로 바꿀 때는 이 클래스와 WebConfig만 고친다.
 *  =============================== */
@Component
@Slf4j
public class ImageStorage {

    public static final String URL_PREFIX = "/images/";

    private final Path directory;

    public ImageStorage(@Value("${app.image.directory}") String directory) {
        this.directory = Path.of(directory).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.directory);
        } catch (IOException e) {
            throw new UncheckedIOException("사진 저장 폴더를 만들 수 없습니다: " + this.directory, e);
        }
    }

    // 저장하고 저장 위치를 돌려준다. 원본 파일 이름은 쓰지 않는다.
    public String store(MultipartFile file) {
        try {
            ImageType type = detectType(file);
            String imagePath = UUID.randomUUID() + "." + type.getExtension();
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, directory.resolve(imagePath));
            }
            return imagePath;
        } catch (IOException e) {
            throw new UncheckedIOException("사진을 저장하지 못했습니다.", e);
        }
    }

    public void delete(String imagePath) {
        try {
            Files.deleteIfExists(directory.resolve(imagePath));
        } catch (IOException e) {
            log.warn("사진을 삭제하지 못했습니다: {}", imagePath, e);
        }
    }

    // 저장 위치를 화면에서 쓸 주소로 바꾼다. 사진이 없으면 null
    public static String toUrl(String imagePath) {
        return imagePath == null ? null : URL_PREFIX + imagePath;
    }

    public String getLocation() {
        return directory.toUri().toString();
    }

    private ImageType detectType(MultipartFile file) throws IOException {
        try (InputStream in = file.getInputStream()) {
            return ImageType.detect(in.readNBytes(ImageType.HEADER_LENGTH))
                    .orElseThrow(() -> new BusinessException(ErrorCode.UNSUPPORTED_IMAGE_TYPE));
        }
    }
}
