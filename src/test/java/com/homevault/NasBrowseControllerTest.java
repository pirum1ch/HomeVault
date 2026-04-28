package com.homevault;

import com.homevault.controller.NasBrowseController;
import com.homevault.dto.NasItemDto;
import com.homevault.service.NasConnectionManager;
import com.homevault.service.NasStorageProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class NasBrowseControllerTest {

    @Mock
    private NasConnectionManager connectionManager;

    @InjectMocks
    private NasBrowseController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void browse_NoActiveProvider_Returns503() throws Exception {
        when(connectionManager.getActiveProvider()).thenReturn(null);

        mockMvc.perform(get("/api/nas/browse"))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void browse_ActiveProvider_ReturnsItems() throws Exception {
        NasStorageProvider provider = mock(NasStorageProvider.class);
        when(connectionManager.getActiveProvider()).thenReturn(provider);

        List<NasItemDto> items = List.of(
                new NasItemDto("docs", "/docs", true, 0, Instant.now()),
                new NasItemDto("photo.jpg", "/photo.jpg", false, 1024, Instant.now())
        );
        when(provider.listDirectory("/")).thenReturn(items);

        mockMvc.perform(get("/api/nas/browse"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("docs"))
                .andExpect(jsonPath("$[0].isDirectory").value(true))
                .andExpect(jsonPath("$[1].name").value("photo.jpg"))
                .andExpect(jsonPath("$[1].isDirectory").value(false));
    }

    @Test
    void browse_ProviderThrows_Returns502() throws Exception {
        NasStorageProvider provider = mock(NasStorageProvider.class);
        when(connectionManager.getActiveProvider()).thenReturn(provider);
        when(provider.listDirectory(any())).thenThrow(new RuntimeException("SMB timeout"));

        mockMvc.perform(get("/api/nas/browse"))
                .andExpect(status().isBadGateway());
    }

    @Test
    void browse_CustomPath_PassedToProvider() throws Exception {
        NasStorageProvider provider = mock(NasStorageProvider.class);
        when(connectionManager.getActiveProvider()).thenReturn(provider);
        when(provider.listDirectory("/photos/2024")).thenReturn(List.of());

        mockMvc.perform(get("/api/nas/browse").param("path", "/photos/2024"))
                .andExpect(status().isOk());

        verify(provider).listDirectory("/photos/2024");
    }
}
