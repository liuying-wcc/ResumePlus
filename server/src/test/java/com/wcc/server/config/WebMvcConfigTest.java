package com.wcc.server.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.UrlResource;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class WebMvcConfigTest {
    @TempDir
    Path tempDir;

    @Test
    void firstUploadRemainsAccessibleWhenDirectoryDidNotExistAtStartup() throws Exception {
        Path uploads = tempDir.resolve("新建上传目录");
        assertFalse(Files.exists(uploads));
        String location = WebMvcConfig.uploadResourceLocation(uploads.toString());

        Path avatar = uploads.resolve("avatar/user.png");
        Files.createDirectories(avatar.getParent());
        Files.write(avatar, new byte[]{1, 2, 3});

        var resource = new UrlResource(location).createRelative("avatar/user.png");
        assertTrue(resource.exists());
        assertEquals(avatar.toRealPath(), resource.getFile().toPath().toRealPath());
        try (var stream = resource.getInputStream()) {
            assertArrayEquals(new byte[]{1, 2, 3}, stream.readAllBytes());
        }
    }

    @Test
    void existingDirectoryUsesTheSameLocationWithoutDuplicatingSlash() throws Exception {
        Path uploads = tempDir.resolve("uploads");
        String beforeCreation = WebMvcConfig.uploadResourceLocation(uploads.toString());
        Files.createDirectories(uploads);
        assertEquals(beforeCreation, WebMvcConfig.uploadResourceLocation(uploads.toString()));
        assertEquals(beforeCreation, WebMvcConfig.uploadResourceLocation(uploads.resolve(".").toString()));
    }
}
