package com.example.easyspring.user;

import com.example.easyspring.domain.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class UserSearchIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    void setUp() throws Exception {
        register("Alice", "alice@example.com", 25);
        register("Bob",   "bob@example.com",   30);
        register("Carol", "carol@example.com", 17);
    }

    @AfterEach
    void tearDown() {
        userRepository.deleteAll();
    }

    private void register(String name, String email, int age) throws Exception {
        mockMvc.perform(post("/users")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "name", name, "email", email, "age", age))));
    }

    @Test
    void noParamsReturnsAllUsers() throws Exception {
        mockMvc.perform(get("/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void nameParamFiltersPartialMatch() throws Exception {
        mockMvc.perform(get("/users").param("name", "alice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Alice"));
    }

    @Test
    void minAgeParamFiltersAgeGoe() throws Exception {
        // minAge=18 → Alice(25), Bob(30) の 2 件
        mockMvc.perform(get("/users").param("minAge", "18"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void maxAgeParamFiltersAgeLoe() throws Exception {
        // maxAge=20 → Carol(17) の 1 件
        mockMvc.perform(get("/users").param("maxAge", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Carol"));
    }

    @Test
    void nameAndAgeRangeCombinesWithAnd() throws Exception {
        // name=alice & minAge=18 & maxAge=30 → Alice(25) のみ
        mockMvc.perform(get("/users")
                        .param("name", "alice")
                        .param("minAge", "18")
                        .param("maxAge", "30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Alice"));
    }

    @Test
    void noMatchReturnsEmptyList() throws Exception {
        mockMvc.perform(get("/users").param("name", "zzznomatch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }
}
