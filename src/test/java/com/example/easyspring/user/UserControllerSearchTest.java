package com.example.easyspring.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(UserController.class)
class UserControllerSearchTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @Test
    void getWithNoParamsReturnsAll() throws Exception {
        when(userService.search(null, null, null)).thenReturn(List.of(
                new UserResponse(1L, "Alice", "alice@example.com", 25),
                new UserResponse(2L, "Bob",   "bob@example.com",   30)
        ));

        mockMvc.perform(get("/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void getWithNameParamDelegatesToService() throws Exception {
        when(userService.search("alice", null, null))
                .thenReturn(List.of(new UserResponse(1L, "Alice", "alice@example.com", 25)));

        mockMvc.perform(get("/users").param("name", "alice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Alice"));

        verify(userService).search("alice", null, null);
    }

    @Test
    void getWithMinAgeOnlyDelegatesToService() throws Exception {
        when(userService.search(null, 18, null)).thenReturn(List.of());

        mockMvc.perform(get("/users").param("minAge", "18"))
                .andExpect(status().isOk());

        verify(userService).search(null, 18, null);
    }

    @Test
    void getWithMaxAgeOnlyDelegatesToService() throws Exception {
        when(userService.search(null, null, 20)).thenReturn(List.of());

        mockMvc.perform(get("/users").param("maxAge", "20"))
                .andExpect(status().isOk());

        verify(userService).search(null, null, 20);
    }

    @Test
    void getWithAllParamsDelegatesToService() throws Exception {
        when(userService.search("alice", 18, 30)).thenReturn(List.of());

        mockMvc.perform(get("/users")
                        .param("name", "alice")
                        .param("minAge", "18")
                        .param("maxAge", "30"))
                .andExpect(status().isOk());

        verify(userService).search("alice", 18, 30);
    }
}
