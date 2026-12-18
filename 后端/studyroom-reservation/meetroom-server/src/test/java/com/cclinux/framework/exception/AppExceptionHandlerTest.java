package com.cclinux.framework.exception;

import com.cclinux.framework.constants.AppCode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

class AppExceptionHandlerTest {
    @RestController
    static class TestController {
        @PostMapping("/input")
        public Object input(@RequestBody Map<String, Object> body) { return body; }
    }

    @Test
    void invalidJsonReturnsActionableMessageInsteadOfServerFailure() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new TestController())
                .setControllerAdvice(new AppExceptionHandler()).build();
        mvc.perform(post("/input").contentType(MediaType.APPLICATION_JSON).content("{bad"))
                .andExpect(jsonPath("$.code").value(AppCode.ERROR_DATA))
                .andExpect(jsonPath("$.msg").value("填写内容不完整或格式不正确，请检查日期、时段、人数等信息后重新提交。"));
    }

    @Test
    void oversizedUploadHasSizeLimitAndRecoveryInstruction() {
        assertEquals("图片过大，请压缩至 5 MB 以内后重新上传。",
                new AppExceptionHandler().handleOversizedUpload(new MaxUploadSizeExceededException(1)).get("msg"));
    }
}
