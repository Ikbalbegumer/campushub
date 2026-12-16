package com.campushub.auth_service;

import com.campushub.auth_service.model.Role;
import com.campushub.auth_service.model.User;
import com.campushub.auth_service.repository.UserRepository;
import com.campushub.auth_service.security.JwtService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuthApiTests {

    private static final String ALI = """
            {"name": "Ali Yılmaz", "email": "ali@ogrenci.edu.tr", "password": "123456"}""";

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired JwtService jwt;
    @Autowired ObjectMapper json;

    @BeforeEach
    void clean() {
        users.deleteAll();
    }

    private ResultActions postJson(String path, String body) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private JsonNode login(String email, String password) throws Exception {
        String body = json.writeValueAsString(java.util.Map.of("email", email, "password", password));
        return json.readTree(postJson("/auth/login", body).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    @Test
    void registerMatchesContractAndHashesPassword() throws Exception {
        postJson("/auth/register", ALI)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.email").value("ali@ogrenci.edu.tr"))
                .andExpect(jsonPath("$.password").doesNotExist());
        assertNotEquals("123456", users.findByEmail("ali@ogrenci.edu.tr").orElseThrow().getPassword());
    }

    @Test
    void roleInRegisterRequestIsIgnored() throws Exception {
        postJson("/auth/register", """
                {"name": "X", "email": "x@x.com", "password": "123456", "role": "SYSTEM_ADMIN"}""")
                .andExpect(status().isCreated());
        assertEquals(Role.STUDENT, users.findByEmail("x@x.com").orElseThrow().getRole());
    }

    @Test
    void duplicateEmailReturns409() throws Exception {
        postJson("/auth/register", ALI).andExpect(status().isCreated());
        postJson("/auth/register", ALI).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("USER_ALREADY_EXISTS"));
    }

    @Test
    void invalidInputReturns400InCommonFormat() throws Exception {
        for (String body : new String[]{
                "{\"name\": \"A\", \"email\": \"a@a.com\", \"password\": \"12345\"}",
                "{\"name\": \"A\", \"email\": \"gecersiz\", \"password\": \"123456\"}",
                "{bozuk"}) {
            postJson("/auth/register", body).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("BAD_REQUEST"))
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }
    }

    @Test
    void loginReturnsTokenAndUserId() throws Exception {
        postJson("/auth/register", ALI).andExpect(status().isCreated());
        JsonNode response = login("ali@ogrenci.edu.tr", "123456");
        long id = users.findByEmail("ali@ogrenci.edu.tr").orElseThrow().getId();
        assertEquals(id, response.get("userId").asLong());
        assertEquals(id, ((Number) jwt.parse(response.get("token").asText()).get("userId")).longValue());
    }

    @Test
    void wrongPasswordAndUnknownUserGetTheSameAnswer() throws Exception {
        postJson("/auth/register", ALI).andExpect(status().isCreated());
        for (String email : new String[]{"ali@ogrenci.edu.tr", "yok@ogrenci.edu.tr"}) {
            postJson("/auth/login", "{\"email\": \"" + email + "\", \"password\": \"yanlis\"}")
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error").value("INVALID_CREDENTIALS"));
        }
    }

    @Test
    void tooManyWrongPasswordsBlockTheAccountTemporarily() throws Exception {
        String register = ALI.replace("ali@", "deneme@");
        String right = "{\"email\": \"deneme@ogrenci.edu.tr\", \"password\": \"123456\"}";
        String wrong = right.replace("123456", "yanlis");
        postJson("/auth/register", register).andExpect(status().isCreated());

        for (int i = 0; i < 4; i++) postJson("/auth/login", wrong).andExpect(status().isUnauthorized());
        postJson("/auth/login", right).andExpect(status().isOk()); // başarılı giriş sayacı sıfırlar

        for (int i = 0; i < 5; i++) postJson("/auth/login", wrong).andExpect(status().isUnauthorized());
        postJson("/auth/login", right).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error").value("TOO_MANY_ATTEMPTS"));
        // Başka hesaplar etkilenmez
        postJson("/auth/login", wrong.replace("deneme@", "baska@")).andExpect(status().isUnauthorized());
    }

    @Test
    void userInfoIsOnlyForTheUserOrAdmin() throws Exception {
        User ali = users.save(new User("Ali", "ali@a.com", "x", Role.STUDENT));
        User veli = users.save(new User("Veli", "veli@a.com", "x", Role.STUDENT));
        User admin = users.save(new User("Admin", "admin@a.com", "x", Role.SYSTEM_ADMIN));
        String path = "/users/" + ali.getId();

        mvc.perform(get(path)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
        mvc.perform(get(path).header("Authorization", "Bearer bozuk")).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header("Authorization", "Bearer " + jwt.generateToken(veli)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value("FORBIDDEN"));
        mvc.perform(get(path).header("Authorization", "Bearer " + jwt.generateToken(ali)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Ali"));
        mvc.perform(get(path).header("Authorization", "Bearer " + jwt.generateToken(admin)))
                .andExpect(status().isOk());
        mvc.perform(get("/users/999999").header("Authorization", "Bearer " + jwt.generateToken(admin)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("USER_NOT_FOUND"));
    }

    @Test
    void emailIsCaseInsensitive() throws Exception {
        postJson("/auth/register", ALI).andExpect(status().isCreated());
        postJson("/auth/register", ALI.replace("ali@", "ALI@")).andExpect(status().isConflict());
        login("Ali@Ogrenci.edu.tr", "123456");
    }

    @Test
    void validateChecksToken() throws Exception {
        User ali = users.save(new User("Ali", "ali@a.com", "x", Role.STUDENT));
        mvc.perform(get("/auth/validate")).andExpect(status().isUnauthorized());
        mvc.perform(get("/auth/validate").header("Authorization", "Bearer " + jwt.generateToken(ali)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.userId").value(ali.getId()))
                .andExpect(jsonPath("$.role").value("STUDENT"));
    }

    @Test
    void healthIsPublic() throws Exception {
        mvc.perform(get("/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
    }
}
