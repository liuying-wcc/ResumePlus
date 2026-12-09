package com.wcc.server.controller;

import com.wcc.common.context.UserContext;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.common.result.Result;
import com.wcc.server.repository.ResumeRepository;
import com.wcc.server.config.properties.ResumePlusProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.nio.file.*;
import java.util.*;

@RestController
@RequestMapping("/applicant/resumes")
@RequiredArgsConstructor
public class ResumePhotoController {
    private final ResumeRepository resumes;
    private final ResumePlusProperties properties;

    @PostMapping("/{id}/photo")
    public Result<Map<String,String>> upload(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        var resume = resumes.getById(id);
        if (resume == null || !Objects.equals(resume.getUserId(), UserContext.getUserId()) || resume.getIsDeleted() != 0)
            throw new BaseException(ErrorCode.NOT_FOUND, "简历不存在");
        if (file.isEmpty() || file.getSize() > 2 * 1024 * 1024) throw new BaseException(ErrorCode.INVALID_ARGUMENT, "图片大小须在 2MB 以内");
        try (var input = ImageIO.createImageInputStream(file.getInputStream())) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new BaseException(ErrorCode.INVALID_ARGUMENT, "请选择 JPG、PNG 或 WebP 图片");
            ImageReader reader = readers.next();
            try {
                reader.setInput(input);
                if (!Set.of("jpeg", "jpg", "png", "webp").contains(reader.getFormatName().toLowerCase(Locale.ROOT))) throw new BaseException(ErrorCode.INVALID_ARGUMENT, "图片格式不支持");
                if ((long)reader.getWidth(0) * reader.getHeight(0) > 16000000) throw new BaseException(ErrorCode.INVALID_ARGUMENT, "图片尺寸过大");
                var image = reader.read(0);
                Path dir = Paths.get(properties.getUploadDir(), "resume-photos");
                Files.createDirectories(dir);
                String name = UUID.randomUUID() + ".png";
                if (!ImageIO.write(image, "png", dir.resolve(name).toFile())) throw new java.io.IOException("图片保存失败");
                // Immutable names preserve photos referenced by application snapshots.
                return Result.ok(Map.of("url", "/uploads/resume-photos/" + name));
            } finally { reader.dispose(); }
        } catch (BaseException e) { throw e; }
        catch (Exception e) { throw new BaseException(ErrorCode.INVALID_ARGUMENT, "照片上传失败，请选择有效图片"); }
    }
}
