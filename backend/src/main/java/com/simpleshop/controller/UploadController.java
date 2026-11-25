package com.simpleshop.controller;

import com.simpleshop.common.BizException;
import com.simpleshop.common.Result;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@RestController
public class UploadController {

    private static final long MAX_SIZE = 5L * 1024 * 1024;

    private static final List<String> ALLOWED_EXT = List.of("jpg", "jpeg", "png", "webp");

    private final String uploadDir;

    public UploadController(@Value("${upload.dir:./uploads}") String uploadDir) {
        this.uploadDir = uploadDir;
    }

    @PostMapping("/api/upload")
    public Result<Map<String, Object>> upload(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择要上传的文件");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BizException("文件大小不能超过 5MB");
        }
        String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        int dot = original.lastIndexOf('.');
        String ext = dot < 0 ? "" : original.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXT.contains(ext)) {
            throw new BizException("仅支持 jpg、png、webp 格式的图片");
        }
        String contentType = file.getContentType();
        if (contentType != null && !contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            throw new BizException("仅支持上传图片文件");
        }

        String month = DateTimeFormatter.ofPattern("yyyyMM").format(LocalDate.now());
        String filename = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        Path dir = Paths.get(uploadDir, month).toAbsolutePath().normalize();
        try {
            Files.createDirectories(dir);
            file.transferTo(dir.resolve(filename));
        } catch (IOException e) {
            throw new BizException("文件保存失败，请重试");
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("url", "/uploads/" + month + "/" + filename);
        return Result.ok(data);
    }
}
