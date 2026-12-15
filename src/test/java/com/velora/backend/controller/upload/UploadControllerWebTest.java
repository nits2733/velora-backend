package com.velora.backend.controller.upload;

import com.velora.backend.controller.common.WebLayerTest;
import com.velora.backend.entity.user.Role;
import com.velora.backend.service.upload.FileStorageService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import static com.velora.backend.controller.common.WebLayerSupport.as;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UploadController.class)
@WebLayerTest
class UploadControllerWebTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private FileStorageService fileStorageService;
    @MockBean private com.velora.backend.service.media.CloudinaryCleanupService cleanupService;
    @MockBean private com.velora.backend.service.media.CloudinaryAssetResolver assetResolver;
    @MockBean private com.velora.backend.service.media.MediaUploadService mediaUploadService;
    @MockBean private com.velora.backend.service.common.RateLimiterService rateLimiterService;

    private final MockMultipartFile file = new MockMultipartFile("file", "a.jpg", "image/jpeg", "x".getBytes());

    @Test
    void stillWorksForAvatarsAndIsMarkedDeprecated() throws Exception {
        when(fileStorageService.store(any(), anyString())).thenReturn("https://cdn/x.jpg");

        mockMvc.perform(multipart("/api/uploads").file(file).param("purpose", "AVATAR").with(as(5L, Role.CUSTOMER)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.url").value("https://cdn/x.jpg"))
                .andExpect(header().string("Deprecation", "true"));
        verify(fileStorageService).store(any(), anyString());
    }

    @Test
    void customerCannotUploadPortfolioImages() throws Exception {
        mockMvc.perform(multipart("/api/uploads").file(file).param("purpose", "PORTFOLIO_COVER").with(as(5L, Role.CUSTOMER)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(fileStorageService);
    }

    @Test
    void portfolioImagesNeverFallBackToLocalDisk() throws Exception {
        when(fileStorageService.isRemote()).thenReturn(false);

        mockMvc.perform(multipart("/api/uploads").file(file).param("purpose", "PORTFOLIO_IMAGE").with(as(1L, Role.ADMIN)))
                .andExpect(status().isBadRequest());
        verify(fileStorageService, org.mockito.Mockito.never()).store(any(), anyString());
    }

    @Test
    void adminPortfolioUploadGoesToCloudStorage() throws Exception {
        when(fileStorageService.isRemote()).thenReturn(true);
        when(fileStorageService.store(any(), anyString())).thenReturn("https://res.cloudinary.com/x/y.jpg");

        mockMvc.perform(multipart("/api/uploads").file(file).param("purpose", "PORTFOLIO_COVER").with(as(1L, Role.ADMIN)))
                .andExpect(status().isCreated());
    }

    @Test
    void theLegacyRouteAppliesTheSameRateLimitAndContentChecksAsTheMediaRoute() throws Exception {
        when(fileStorageService.store(any(), anyString())).thenReturn("https://cdn/x.jpg");

        mockMvc.perform(multipart("/api/uploads").file(file).param("purpose", "AVATAR").with(as(5L, Role.CUSTOMER)))
                .andExpect(status().isCreated());

        verify(rateLimiterService).checkMediaUploadRateLimit("user:5");
        verify(mediaUploadService).validate(any());
    }

    @Test
    void aFileThatFailsContentValidationIsNeverStored() throws Exception {
        org.mockito.Mockito.doThrow(new IllegalArgumentException("File content is not a supported image"))
                .when(mediaUploadService).validate(any());

        mockMvc.perform(multipart("/api/uploads").file(file).param("purpose", "AVATAR").with(as(5L, Role.CUSTOMER)))
                .andExpect(status().isBadRequest());

        verify(fileStorageService, org.mockito.Mockito.never()).store(any(), anyString());
    }

    @Test
    void theUploadRateLimitAppliesToTheLegacyRoute() throws Exception {
        org.mockito.Mockito.doThrow(new com.velora.backend.exception.RateLimitExceededException("Too many uploads", 60))
                .when(rateLimiterService).checkMediaUploadRateLimit("user:5");

        mockMvc.perform(multipart("/api/uploads").file(file).param("purpose", "AVATAR").with(as(5L, Role.CUSTOMER)))
                .andExpect(status().isTooManyRequests());

        verify(fileStorageService, org.mockito.Mockito.never()).store(any(), anyString());
    }
}
