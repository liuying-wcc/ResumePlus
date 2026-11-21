package com.wcc.server.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wcc.common.exception.BaseException;
import com.wcc.server.config.properties.ResumePlusProperties;
import com.wcc.server.service.impl.ResumeExportServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class ResumeExportServiceImplTest {

    @TempDir
    Path tempDir;

    @Test
    void missingPrintPageConfigurationPreventsServiceCreation() {
        assertThrows(IllegalArgumentException.class, () -> new ResumeExportServiceImpl(
                null, null, null, new ObjectMapper(), new ResumePlusProperties()));
    }

    @Test
    void missingBrowserFailsWithoutDownloadingEvenWhenEnvironmentAllowsDownloads() throws Exception {
        Path browserCache = Files.createDirectory(tempDir.resolve("empty-browser-cache"));
        Path outputFile = tempDir.resolve("probe.log");
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        // 独立 JVM 保证验证的是首次驱动初始化，避免已初始化的静态驱动掩盖自动下载。
        ProcessBuilder builder = new ProcessBuilder(java, "-Dfile.encoding=UTF-8", "-cp", classpath, Probe.class.getName());
        builder.environment().put("PLAYWRIGHT_BROWSERS_PATH", browserCache.toString());
        builder.environment().put("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "0");
        builder.environment().remove("SELENIUM_REMOTE_URL");
        builder.redirectErrorStream(true).redirectOutput(outputFile.toFile());
        Process process = builder.start();
        try {
            assertTrue(process.waitFor(45, TimeUnit.SECONDS), "缺少浏览器应直接失败，不能等待下载");
            String output = new String(Files.readAllBytes(outputFile), StandardCharsets.UTF_8);
            assertEquals(0, process.exitValue(), output);
            assertTrue(output.contains("MISSING_BROWSER_REJECTED"), output);
            assertTrue(output.contains("Executable doesn't exist"), output);
            assertFalse(output.contains("Downloading "), output);
            try (var entries = Files.list(browserCache)) {
                assertEquals(0, entries.count(), "失败请求不能创建浏览器安装文件");
            }
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }

    public static class Probe {
        public static void main(String[] args) {
            ResumePlusProperties properties = new ResumePlusProperties();
            properties.getExport().setPrintPageUrl(
                    System.getProperty("resume.printPageUrl", "http://localhost:5173/print/resume"));
            ResumeExportServiceImpl service = new ResumeExportServiceImpl(
                    null, null, null, new ObjectMapper(), properties);
            Map<String, Object> payload = Map.of("modules", Map.of("1", Map.of("name", "PDF check")));
            if (args.length > 0 && "installed".equals(args[0])) {
                byte[] pdf = ReflectionTestUtils.invokeMethod(service, "renderPdf", payload);
                assertNotNull(pdf);
                assertTrue(pdf.length > 4);
                assertEquals("%PDF", new String(pdf, 0, 4, StandardCharsets.US_ASCII));
                System.out.println("INSTALLED_BROWSER_PDF_OK bytes=" + pdf.length);
                return;
            }
            BaseException error = assertThrows(BaseException.class,
                    () -> ReflectionTestUtils.invokeMethod(service, "renderPdf", payload));
            assertEquals(503, error.getCode());
            assertTrue(error.getMessage().contains("Chromium 浏览器未安装或无法启动"));
            System.out.println("MISSING_BROWSER_REJECTED");
        }
    }
}
