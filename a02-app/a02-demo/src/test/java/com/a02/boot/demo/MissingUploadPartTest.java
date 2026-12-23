package com.a02.boot.demo;

import com.a02.boot.framework.common.domain.ApiResponse;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 经内嵌容器解析真实 multipart 请求，区分部件缺失、空文件与处理失败。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "server.address=localhost")
@Import(MissingUploadPartTest.UploadController.class)
class MissingUploadPartTest {

    @Autowired
    private TestRestTemplate http;

    @ParameterizedTest
    @CsvSource({"sheet,", "sheet,sheets", "meta,", "meta,metadata"})
    void reportsRequiredPartWhenOmittedOrMisspelled(String required, String wrongName) {
        var form = uploadForm(3);
        var part = form.remove(required);
        if (wrongName != null) {
            form.put(wrongName, part);
        }

        JsonNode body = post("/test/upload", form);
        assertEquals(400, body.path("code").asInt(), body::toString);
        assertEquals("缺少必填上传字段：" + required, body.path("message").asText());
        assertTrue(body.path("data").isNull());
    }

    @ParameterizedTest
    @CsvSource({"3,,sales:3:none", "3,ok,sales:3:ok", "0,,sales:0:none"})
    void acceptsPresentFileWithOrWithoutOptionalPart(int size, String note, String expected) {
        var form = uploadForm(size);
        if (note != null) {
            form.add("note", note);
        }

        JsonNode body = post("/test/upload", form);
        assertEquals(200, body.path("code").asInt());
        assertEquals(expected, body.path("data").asText());
    }

    @Test
    void storageFailureStillUsesGenericError() {
        JsonNode body = post("/test/upload/fail", uploadForm(3));
        assertEquals(500, body.path("code").asInt());
        assertEquals("系统繁忙，请稍后再试", body.path("message").asText());
    }

    private LinkedMultiValueMap<String, Object> uploadForm(int size) {
        var form = new LinkedMultiValueMap<String, Object>();
        form.add("sheet", new ByteArrayResource(new byte[size]) {
            @Override
            public String getFilename() {
                return "sales.csv";
            }
        });
        form.add("meta", Map.of("title", "sales"));
        return form;
    }

    private JsonNode post(String path, LinkedMultiValueMap<String, Object> form) {
        var response = http.postForEntity(path, form, JsonNode.class);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        JsonNode body = response.getBody();
        assertNotNull(body);
        assertTrue(body.path("timestamp").isNumber());
        return body;
    }

    @TestComponent
    @RestController
    static class UploadController {
        @PostMapping("/test/upload")
        ApiResponse<String> upload(@RequestParam("sheet") MultipartFile sheet,
                                   @RequestPart("meta") Map<String, String> meta,
                                   @RequestPart(value = "note", required = false) String note) {
            return ApiResponse.success(meta.get("title") + ":" + sheet.getSize() + ":"
                    + (note == null ? "none" : note));
        }

        @PostMapping("/test/upload/fail")
        void fail(@RequestParam("sheet") MultipartFile sheet) throws IOException {
            throw new IOException("模拟保存文件失败");
        }
    }
}
