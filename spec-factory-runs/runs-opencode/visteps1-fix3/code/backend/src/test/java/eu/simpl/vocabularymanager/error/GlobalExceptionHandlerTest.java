package eu.simpl.vocabularymanager.error;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import eu.simpl.vocabularymanager.TestSupport;
import eu.simpl.vocabularymanager.store.StoreException;
import eu.simpl.vocabularymanager.store.StoreUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import tools.jackson.databind.ObjectMapper;

class GlobalExceptionHandlerTest {

    private final ObjectMapper mapper = TestSupport.mapper();

    @RestController
    static class ThrowingController {
        @GetMapping("/boom/problem")
        void problem() {
            throw Problems.vocabularyNotFound("Alpha");
        }

        @GetMapping("/boom/storedown")
        void storedown() {
            throw new StoreUnavailableException("down");
        }

        @GetMapping("/boom/storeerror")
        void storeerror() {
            throw new StoreException(500, "boom");
        }

        @GetMapping("/boom/multipart")
        void multipart() {
            throw new MultipartException("too big");
        }

        @GetMapping("/boom/maxupload")
        void maxupload() {
            throw new MaxUploadSizeExceededException(10);
        }

        @GetMapping("/boom/any")
        void any() {
            throw new IllegalStateException("boom");
        }
    }

    private MockMvc mvc() {
        return MockMvcBuilders.standaloneSetup(new ThrowingController())
                .setControllerAdvice(new GlobalExceptionHandler(mapper))
                .build();
    }

    @Test
    void problemExceptionsKeepTheirStatus() throws Exception {
        mvc().perform(get("/boom/problem"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType("application/problem+json"))
                .andExpect(jsonPath("$.type").value("urn:problem-type:belgif:resourceNotFound"));
    }

    @Test
    void storeUnavailableIs503WithRetryAfter() throws Exception {
        mvc().perform(get("/boom/storedown"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "5"))
                .andExpect(jsonPath("$.type").value("urn:problem-type:belgif:serviceUnavailable"));
    }

    @Test
    void storeErrorsAre500() throws Exception {
        mvc().perform(get("/boom/storeerror"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.type").value("urn:problem-type:belgif:internalServerError"));
    }

    @Test
    void multipartExceptionsAre413() throws Exception {
        mvc().perform(get("/boom/multipart"))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.type").value("urn:problem-type:simpl:payloadTooLarge"))
                .andExpect(jsonPath("$.detail").value("The multipart request is larger than 6 MB."));
        mvc().perform(get("/boom/maxupload")).andExpect(status().isPayloadTooLarge());
    }

    @Test
    void anyOtherExceptionIs500() throws Exception {
        mvc().perform(get("/boom/any"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.type").value("urn:problem-type:belgif:internalServerError"));
    }

    @Test
    void theGenericHandlerDoesNotWriteWhenCommitted() throws Exception {
        GlobalExceptionHandler handler = new GlobalExceptionHandler(mapper);
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setCommitted(true);
        handler.any(new IllegalStateException("boom"), new MockHttpServletRequest(), response);
        assertEquals(0, response.getContentAsByteArray().length);
    }

    @Test
    void statusOfMapsCodes() {
        assertEquals(HttpStatus.NOT_FOUND, GlobalExceptionHandler.statusOf(404));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, GlobalExceptionHandler.statusOf(503));
    }
}
